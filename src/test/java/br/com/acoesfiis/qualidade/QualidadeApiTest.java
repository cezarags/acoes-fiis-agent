package br.com.acoesfiis.qualidade;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.acoesfiis.TestcontainersConfiguration;
import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import br.com.acoesfiis.support.LimpezaDoBanco;
import java.time.Clock;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Teste de integração do filtro: API → serviços → JPA → PostgreSQL real, incluindo a
 * migração V3 e a leitura das regras do application.yml.
 *
 * <p>As datas são calculadas a partir do {@link Clock} da aplicação, para o teste
 * continuar válido em qualquer dia em que rodar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@WithMockUser
class QualidadeApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Clock relogio;

    @Autowired
    private FiltroDeQualidade filtro;

    private LocalDate hoje;

    @BeforeEach
    void preparar() {
        LimpezaDoBanco.limpar(jdbc);
        hoje = LocalDate.now(relogio);
    }

    @Test
    void acaoComDadosBonsEhAprovadaEGanhaPassaporte() throws Exception {
        cadastrarAtivo("WEGE3", "ACAO", "PRIVADO");
        definirPerfil("WEGE3", """
            {"setor": "EMPRESA_NAO_FINANCEIRA", "segmentoDeListagem": "NOVO_MERCADO"}""")
            .andExpect(status().isOk());
        registrarHistoricoSaudavel("WEGE3");

        mockMvc.perform(get("/api/ativos/WEGE3/qualidade"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ticker").value("WEGE3"))
            .andExpect(jsonPath("$.aprovado").value(true))
            .andExpect(jsonPath("$.bloqueios", hasSize(0)))
            .andExpect(jsonPath("$.criterios[?(@.codigo == 'ROE_CONSISTENTE')].situacao").value("APROVADO"))
            .andExpect(jsonPath("$.criterios[?(@.codigo == 'INDICE_DE_BASILEIA')].situacao").value("NAO_APLICAVEL"));

        Assertions.assertThat(filtro.exigirAprovacao("WEGE3").ticker()).isEqualTo("WEGE3");
        Assertions.assertThat(filtro.aprovados()).extracting(AtivoAprovado::ticker).containsExactly("WEGE3");
    }

    @Test
    void ativoSemDadosEhReprovadoEExplicaOMotivo() throws Exception {
        cadastrarAtivo("PETR4", "ACAO", "CONTROLE_ESTATAL");

        mockMvc.perform(get("/api/ativos/PETR4/qualidade"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aprovado").value(false))
            .andExpect(jsonPath("$.criterios[?(@.codigo == 'LUCRO_CONSISTENTE')].situacao")
                .value("DADOS_INSUFICIENTES"))
            // O alerta estatal aparece mesmo quando o ativo é reprovado por outro motivo.
            .andExpect(jsonPath("$.alertas", hasItem(containsString("controlado pelo governo"))));

        Assertions.assertThatThrownBy(() -> filtro.exigirAprovacao("PETR4"))
            .isInstanceOf(RegraDeNegocioException.class)
            .hasMessageContaining("reprovado no filtro de qualidade");
        Assertions.assertThat(filtro.aprovados()).isEmpty();
    }

    @Test
    void fiiComDadosBonsEhAprovado() throws Exception {
        cadastrarAtivo("HGLG11", "FII", "PRIVADO");
        definirPerfil("HGLG11", """
            {"tipoFii": "TIJOLO"}""").andExpect(status().isOk());
        mockMvc.perform(post("/api/ativos/HGLG11/indicadores-fii").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"dataReferencia": "%s", "valorPatrimonialPorCota": 160, "vacanciaFisicaPercentual": 4.5,
                     "maiorExposicaoPercentual": 18, "fonte": "relatorio-gerencial"}
                    """.formatted(hoje.minusDays(20))))
            .andExpect(status().isCreated());
        registrarCotacao("HGLG11", ultimoDiaUtil(), "158");
        for (int mes = 1; mes <= 12; mes++) {
            registrarProvento("HGLG11", "RENDIMENTO", hoje.withDayOfMonth(1).minusMonths(mes));
        }

        mockMvc.perform(get("/api/ativos/HGLG11/qualidade"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aprovado").value(true))
            .andExpect(jsonPath("$.criterios", hasSize(5)));
    }

    @Test
    void listaAAvaliacaoDeTodosOsAtivos() throws Exception {
        cadastrarAtivo("WEGE3", "ACAO", "PRIVADO");
        cadastrarAtivo("HGLG11", "FII", "PRIVADO");

        mockMvc.perform(get("/api/qualidade"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].ticker").value("HGLG11"));
    }

    // ---------------------------------------------------------------- validações do cadastro

    @Test
    void perfilDeAcaoExigeSetorESegmento() throws Exception {
        cadastrarAtivo("WEGE3", "ACAO", "PRIVADO");

        definirPerfil("WEGE3", """
            {"tipoFii": "TIJOLO"}""").andExpect(status().isUnprocessableEntity());
        definirPerfil("WEGE3", """
            {"setor": "BANCO"}""").andExpect(status().isUnprocessableEntity());
    }

    @Test
    void perfilPodeSerSubstituido() throws Exception {
        cadastrarAtivo("ITUB4", "ACAO", "PRIVADO");
        definirPerfil("ITUB4", """
            {"setor": "BANCO", "segmentoDeListagem": "TRADICIONAL"}""").andExpect(status().isOk());

        definirPerfil("ITUB4", """
            {"setor": "BANCO", "segmentoDeListagem": "NIVEL_1"}""")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.segmentoDeListagem").value("NIVEL_1"));
    }

    @Test
    void demonstrativoCalculaIndicadoresERecusaDuplicado() throws Exception {
        cadastrarAtivo("WEGE3", "ACAO", "PRIVADO");
        int ano = hoje.getYear() - 1;

        registrarDemonstrativo("WEGE3", ano)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.roePercentual").value(15.0))
            .andExpect(jsonPath("$.margemLiquidaPercentual").value(15.0));
        registrarDemonstrativo("WEGE3", ano).andExpect(status().isConflict());
    }

    @Test
    void naoAceitaDemonstrativoDeAnoQueNaoTerminou() throws Exception {
        cadastrarAtivo("WEGE3", "ACAO", "PRIVADO");

        registrarDemonstrativo("WEGE3", hoje.getYear()).andExpect(status().isBadRequest());
    }

    @Test
    void naoAceitaDemonstrativoParaFii() throws Exception {
        cadastrarAtivo("HGLG11", "FII", "PRIVADO");

        registrarDemonstrativo("HGLG11", hoje.getYear() - 1).andExpect(status().isUnprocessableEntity());
    }

    // ---------------------------------------------------------------- apoio

    private void registrarHistoricoSaudavel(String ticker) throws Exception {
        for (int ano = hoje.getYear() - 6; ano <= hoje.getYear() - 1; ano++) {
            registrarDemonstrativo(ticker, ano).andExpect(status().isCreated());
            registrarProvento(ticker, "DIVIDENDO", LocalDate.of(ano, 4, 10));
        }
    }

    private void cadastrarAtivo(String ticker, String tipo, String controle) throws Exception {
        mockMvc.perform(post("/api/ativos").contentType(MediaType.APPLICATION_JSON).content("""
                {"ticker": "%s", "nome": "Ativo %s", "tipo": "%s", "controleEstatal": "%s"}
                """.formatted(ticker, ticker, tipo, controle)))
            .andExpect(status().isCreated());
    }

    private ResultActions definirPerfil(String ticker, String json) throws Exception {
        return mockMvc.perform(put("/api/ativos/{ticker}/perfil-de-analise", ticker)
            .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Receita 1000, lucro 150, PL 1000, EBITDA 300, dívida líquida 300. */
    private ResultActions registrarDemonstrativo(String ticker, int ano) throws Exception {
        return mockMvc.perform(post("/api/ativos/{ticker}/demonstrativos", ticker)
            .contentType(MediaType.APPLICATION_JSON).content("""
                {"ano": %d, "receitaLiquida": 1000, "lucroLiquido": 150, "patrimonioLiquido": 1000,
                 "ebitda": 300, "dividaLiquida": 300, "fonte": "CVM-DFP"}
                """.formatted(ano)));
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

    private LocalDate ultimoDiaUtil() {
        return hoje.minusDays(1);
    }
}
