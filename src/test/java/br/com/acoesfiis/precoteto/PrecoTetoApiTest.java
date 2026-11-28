package br.com.acoesfiis.precoteto;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.acoesfiis.TestcontainersConfiguration;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.support.LimpezaDoBanco;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;

/**
 * O fluxo completo contra um PostgreSQL real: filtro de qualidade -> preço-teto ->
 * oportunidade, pela API.
 *
 * <p>Cenário da ação WEGE3, com números fáceis de conferir:
 * <ul>
 *   <li>dividendo de R$ 1,10 em cada um dos últimos 6 anos: Bazin = 1,10 / 6% = R$ 18,33;</li>
 *   <li>LPA 2 e VPA 10: Graham = raiz(22,5 x 2 x 10) = R$ 21,21;</li>
 *   <li>teto adotado = o menor = R$ 18,33 (Bazin);</li>
 *   <li>fechamento de ontem R$ 15,00: margem (18,33 - 15) / 18,33 = 18,16%.</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@WithMockUser
@RecordApplicationEvents
class PrecoTetoApiTest {

    @Autowired
    private ApplicationEvents eventosPublicados;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Clock relogio;

    private LocalDate hoje;

    @BeforeEach
    void preparar() {
        LimpezaDoBanco.limpar(jdbc);
        hoje = LocalDate.now(relogio);
    }

    @Test
    void acaoAprovadaEBarataViraOportunidade() throws Exception {
        cadastrarAcaoAprovada("WEGE3", "PRIVADO");
        registrarLpaVpa("WEGE3", "2.00", "10.00");
        registrarCotacao("WEGE3", hoje.minusDays(1), "15.00");

        mockMvc.perform(get("/api/ativos/WEGE3/preco-teto"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.precoTeto").value(18.33))
            .andExpect(jsonPath("$.metodo").value("BAZIN"))
            .andExpect(jsonPath("$.estimativas[?(@.metodo == 'GRAHAM')].valor").value(21.21));

        mockMvc.perform(post("/api/precos-teto/recalculo"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aprovados").value(1))
            .andExpect(jsonPath("$.sucessos").value(1));

        mockMvc.perform(get("/api/precos-teto"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].precoTeto").value(18.33))
            .andExpect(jsonPath("$[0].tetoGraham").value(21.21))
            .andExpect(jsonPath("$[0].memoria", containsString("GRAHAM:")));

        mockMvc.perform(post("/api/oportunidades/verificacao"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].ticker").value("WEGE3"))
            .andExpect(jsonPath("$[0].veredito").value("OPORTUNIDADE"))
            .andExpect(jsonPath("$[0].margemPercentual").value(18.16));

        // Rodar a verificação de novo no mesmo pregão não duplica.
        mockMvc.perform(post("/api/oportunidades/verificacao")).andExpect(status().isOk());

        mockMvc.perform(get("/api/oportunidades"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].ticker").value("WEGE3"))
            .andExpect(jsonPath("$[0].preco").value(15.0))
            .andExpect(jsonPath("$[0].precoTeto").value(18.33));
    }

    @Test
    void ativoReprovadoNuncaGeraSinalMesmoMuitoBarato() throws Exception {
        // Ativo sem demonstrativos: reprovado no filtro. Cotação de R$ 0,50 com dividendos altos.
        cadastrarAtivo("PETR4", "ACAO", "CONTROLE_ESTATAL");
        registrarProvento("PETR4", "DIVIDENDO", LocalDate.of(hoje.getYear() - 1, 4, 10));
        registrarCotacao("PETR4", hoje.minusDays(1), "0.50");

        mockMvc.perform(get("/api/ativos/PETR4/preco-teto"))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.detail", containsString("reprovado no filtro de qualidade")));
        mockMvc.perform(get("/api/ativos/PETR4/oportunidade")).andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post("/api/precos-teto/recalculo"))
            .andExpect(jsonPath("$.aprovados").value(0));
        mockMvc.perform(post("/api/oportunidades/verificacao"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(0)));

        Assertions.assertThat(jdbc.queryForObject("SELECT count(*) FROM oportunidade", Long.class)).isZero();
        Assertions.assertThat(jdbc.queryForObject("SELECT count(*) FROM preco_teto", Long.class)).isZero();
    }

    @Test
    void estatalAprovadaViraOportunidadeComAlerta() throws Exception {
        cadastrarAcaoAprovada("BBAS3", "INFLUENCIA_ESTATAL");
        registrarCotacao("BBAS3", hoje.minusDays(1), "15.00");

        mockMvc.perform(post("/api/precos-teto/recalculo")).andExpect(status().isOk());
        mockMvc.perform(post("/api/oportunidades/verificacao"))
            .andExpect(jsonPath("$[0].veredito").value("OPORTUNIDADE"))
            .andExpect(jsonPath("$[0].alertas", hasSize(1)));

        mockMvc.perform(get("/api/oportunidades"))
            .andExpect(jsonPath("$[0].alertas", hasSize(1)));

        // O evento leva para os alertas o tipo, o alerta estatal e o resumo do filtro.
        Assertions.assertThat(eventosPublicados.stream(OportunidadeDetectada.class)).singleElement()
            .satisfies(evento -> {
                Assertions.assertThat(evento.ticker()).isEqualTo("BBAS3");
                Assertions.assertThat(evento.tipo()).isEqualTo(TipoAtivo.ACAO);
                Assertions.assertThat(evento.alertas()).singleElement().asString().contains("governo");
                Assertions.assertThat(evento.criteriosAprovados()).isNotEmpty();
            });
    }

    @Test
    void semPrecoTetoGravadoNaoHaSinal() throws Exception {
        cadastrarAcaoAprovada("WEGE3", "PRIVADO");
        registrarCotacao("WEGE3", hoje.minusDays(1), "1.00");

        // Sem rodar o recálculo: fail-closed.
        mockMvc.perform(get("/api/ativos/WEGE3/oportunidade"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.veredito").value("SEM_PRECO_TETO"));
    }

    @Test
    void precoIntradiarioDeHojeTemPrioridadeSobreOFechamentoDeOntem() throws Exception {
        cadastrarAcaoAprovada("WEGE3", "PRIVADO");
        registrarCotacao("WEGE3", hoje.minusDays(1), "15.00");
        registrarPrecoIntradiario("WEGE3", "17.50", relogio.instant());

        mockMvc.perform(post("/api/precos-teto/recalculo")).andExpect(status().isOk());

        // (18,33 - 17,50) / 18,33 = 4,52%: abaixo do teto, mas sem a margem de 10%.
        mockMvc.perform(get("/api/ativos/WEGE3/oportunidade"))
            .andExpect(jsonPath("$.veredito").value("MARGEM_INSUFICIENTE"))
            .andExpect(jsonPath("$.preco").value(17.5))
            .andExpect(jsonPath("$.margemPercentual").value(4.52))
            .andExpect(jsonPath("$.origemDaCotacao", startsWith("intradiário")));
    }

    @Test
    void fiiUsaPvp() throws Exception {
        cadastrarAtivo("HGLG11", "FII", "PRIVADO");
        mockMvc.perform(put("/api/ativos/HGLG11/perfil-de-analise").contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"tipoFii": "TIJOLO"}""")).andExpect(status().isOk());
        mockMvc.perform(post("/api/ativos/HGLG11/indicadores-fii").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dataReferencia": "%s", "valorPatrimonialPorCota": 160, "vacanciaFisicaPercentual": 4.5,
                     "maiorExposicaoPercentual": 18, "fonte": "relatorio-gerencial"}
                    """.formatted(hoje.minusDays(20))))
            .andExpect(status().isCreated());
        for (int mes = 1; mes <= 12; mes++) {
            registrarProvento("HGLG11", "RENDIMENTO", hoje.withDayOfMonth(1).minusMonths(mes));
        }
        // P/VP 150 / 160 = 0,94 (dentro da faixa do filtro); teto 160 x 1,00 = 160.
        registrarCotacao("HGLG11", hoje.minusDays(1), "150");

        mockMvc.perform(post("/api/precos-teto/recalculo")).andExpect(jsonPath("$.aprovados").value(1));

        // (160 - 150) / 160 = 6,25% >= 5% (margem de FII).
        mockMvc.perform(post("/api/oportunidades/verificacao"))
            .andExpect(jsonPath("$[0].metodo").value("PRECO_SOBRE_VALOR_PATRIMONIAL"))
            .andExpect(jsonPath("$[0].precoTeto").value(160.0))
            .andExpect(jsonPath("$[0].margemPercentual").value(6.25))
            .andExpect(jsonPath("$[0].veredito").value("OPORTUNIDADE"));
        mockMvc.perform(get("/api/oportunidades"))
            .andExpect(jsonPath("$[*].ticker", hasItem("HGLG11")));
    }

    // ---------------------------------------------------------------- apoio

    /** Perfil, 6 anos de demonstrativos saudáveis e dividendo de 1,10 por ano (como no QualidadeApiTest). */
    private void cadastrarAcaoAprovada(String ticker, String controle) throws Exception {
        cadastrarAtivo(ticker, "ACAO", controle);
        mockMvc.perform(put("/api/ativos/{ticker}/perfil-de-analise", ticker).contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"setor": "EMPRESA_NAO_FINANCEIRA", "segmentoDeListagem": "NOVO_MERCADO"}"""))
            .andExpect(status().isOk());
        for (int ano = hoje.getYear() - 6; ano <= hoje.getYear() - 1; ano++) {
            mockMvc.perform(post("/api/ativos/{ticker}/demonstrativos", ticker).contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"ano": %d, "receitaLiquida": 1000, "lucroLiquido": 150, "patrimonioLiquido": 1000,
                         "ebitda": 300, "dividaLiquida": 300, "fonte": "CVM-DFP"}
                        """.formatted(ano)))
                .andExpect(status().isCreated());
            registrarProvento(ticker, "DIVIDENDO", LocalDate.of(ano, 4, 10));
        }
        mockMvc.perform(get("/api/ativos/{ticker}/qualidade", ticker))
            .andExpect(jsonPath("$.aprovado").value(true));
    }

    private void cadastrarAtivo(String ticker, String tipo, String controle) throws Exception {
        mockMvc.perform(post("/api/ativos").contentType(MediaType.APPLICATION_JSON).content("""
                {"ticker": "%s", "nome": "Ativo %s", "tipo": "%s", "controleEstatal": "%s"}
                """.formatted(ticker, ticker, tipo, controle)))
            .andExpect(status().isCreated());
    }

    private void registrarProvento(String ticker, String tipo, LocalDate dataCom) throws Exception {
        mockMvc.perform(post("/api/ativos/{ticker}/proventos", ticker).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"tipo": "%s", "valorPorCota": 1.10, "dataCom": "%s", "fonte": "manual"}
                    """.formatted(tipo, dataCom)))
            .andExpect(status().isCreated());
    }

    private void registrarCotacao(String ticker, LocalDate data, String fechamento) throws Exception {
        mockMvc.perform(post("/api/ativos/{ticker}/cotacoes", ticker).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dataPregao": "%s", "abertura": %s, "maxima": %s, "minima": %s,
                     "fechamento": %s, "volume": 1000, "fonte": "manual"}
                    """.formatted(data, fechamento, fechamento, fechamento, fechamento)))
            .andExpect(status().isCreated());
    }

    /** A coleta não tem API de escrita (os dados vêm da fonte), então inserimos direto. */
    private void registrarLpaVpa(String ticker, String lpa, String vpa) {
        jdbc.update("""
            INSERT INTO indicador_fundamentalista (ativo_id, data_referencia, lucro_por_acao,
                                                   valor_patrimonial_por_acao, fonte)
            SELECT id, ?, ?::numeric, ?::numeric, 'teste' FROM ativo WHERE ticker = ?""",
            hoje, lpa, vpa, ticker);
    }

    private void registrarPrecoIntradiario(String ticker, String preco, Instant momento) {
        jdbc.update("""
            INSERT INTO cotacao_intradiaria (ativo_id, preco, momento_cotacao, coletada_em, fonte)
            SELECT id, ?::numeric, ?, ?, 'teste' FROM ativo WHERE ticker = ?""",
            preco, Timestamp.from(momento), Timestamp.from(momento), ticker);
    }
}
