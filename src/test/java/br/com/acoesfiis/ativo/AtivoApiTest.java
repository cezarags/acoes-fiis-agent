package br.com.acoesfiis.ativo;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.acoesfiis.TestcontainersConfiguration;
import br.com.acoesfiis.support.LimpezaDoBanco;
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
 * Teste de integração da API de ativos: HTTP (MockMvc) → controller → serviço →
 * JPA → PostgreSQL real (Testcontainers), incluindo as constraints da migração.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@WithMockUser
class AtivoApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void limparBanco() {
        LimpezaDoBanco.limpar(jdbc);
    }

    // ---------------------------------------------------------------- cadastro

    @Test
    void cadastraAtivoPrivadoSemAlertas() throws Exception {
        cadastrar("""
            {"ticker": " hglg11", "nome": "CSHG Logística", "tipo": "FII", "controleEstatal": "PRIVADO"}
            """)
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", endsWith("/api/ativos/HGLG11")))
            .andExpect(jsonPath("$.ticker").value("HGLG11"))
            .andExpect(jsonPath("$.tipo").value("FII"))
            .andExpect(jsonPath("$.alertas", hasSize(0)));
    }

    @Test
    void ativoControladoPeloGovernoTrazAlerta() throws Exception {
        cadastrar("""
            {"ticker": "PETR4", "nome": "Petrobras PN", "tipo": "ACAO", "controleEstatal": "CONTROLE_ESTATAL"}
            """)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.alertas", hasSize(1)))
            .andExpect(jsonPath("$.alertas[0]").value(org.hamcrest.Matchers.containsString("controlado pelo governo")));

        mockMvc.perform(get("/api/ativos/petr4"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.controleEstatal").value("CONTROLE_ESTATAL"))
            .andExpect(jsonPath("$.alertas", hasSize(1)));
    }

    @Test
    void controleEstatalEhObrigatorio() throws Exception {
        cadastrar("""
            {"ticker": "VALE3", "nome": "Vale ON", "tipo": "ACAO"}
            """)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos.controleEstatal").exists());
    }

    @Test
    void recusaTickerDuplicado() throws Exception {
        String itub = """
            {"ticker": "ITUB4", "nome": "Itaú PN", "tipo": "ACAO", "controleEstatal": "PRIVADO"}
            """;
        cadastrar(itub).andExpect(status().isCreated());

        cadastrar(itub)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value("O ativo ITUB4 já está cadastrado."));
    }

    @Test
    void recusaTickerForaDoFormato() throws Exception {
        cadastrar("""
            {"ticker": "PETR", "nome": "Sem número", "tipo": "ACAO", "controleEstatal": "PRIVADO"}
            """)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.title").value("Dado inválido"));
    }

    @Test
    void listaFiltrandoPorTipo() throws Exception {
        cadastrarPadrao("PETR4", "ACAO");
        cadastrarPadrao("HGLG11", "FII");
        cadastrarPadrao("KNRI11", "FII");

        mockMvc.perform(get("/api/ativos").param("tipo", "FII"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].ticker").value("HGLG11"))
            .andExpect(jsonPath("$[1].ticker").value("KNRI11"));
    }

    @Test
    void ativoInexistenteRetorna404() throws Exception {
        mockMvc.perform(get("/api/ativos/XPTO3"))
            .andExpect(status().isNotFound());
    }

    // ---------------------------------------------------------------- cotações

    @Test
    void registraEListaCotacoesPorPeriodo() throws Exception {
        cadastrarPadrao("PETR4", "ACAO");
        registrarCotacao("PETR4", "2026-11-25", "38.10").andExpect(status().isCreated());
        registrarCotacao("PETR4", "2026-11-26", "38.40").andExpect(status().isCreated());
        registrarCotacao("PETR4", "2026-11-27", "38.90").andExpect(status().isCreated());

        mockMvc.perform(get("/api/ativos/PETR4/cotacoes").param("de", "2026-11-26").param("ate", "2026-11-27"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].dataPregao").value("2026-11-26"))
            .andExpect(jsonPath("$[1].fechamento").value(38.90))
            .andExpect(jsonPath("$[1].fonte").value("manual"));
    }

    @Test
    void recusaCotacaoDuplicadaNoMesmoPregao() throws Exception {
        cadastrarPadrao("PETR4", "ACAO");
        registrarCotacao("PETR4", "2026-11-27", "38.90").andExpect(status().isCreated());

        registrarCotacao("PETR4", "2026-11-27", "39.00").andExpect(status().isConflict());
    }

    @Test
    void recusaCotacaoIncoerente() throws Exception {
        cadastrarPadrao("PETR4", "ACAO");

        mockMvc.perform(post("/api/ativos/PETR4/cotacoes").contentType(MediaType.APPLICATION_JSON).content("""
                {"dataPregao": "2026-11-27", "abertura": 38, "maxima": 37, "minima": 39,
                 "fechamento": 38, "volume": 1000, "fonte": "manual"}
                """))
            .andExpect(status().isUnprocessableEntity());
    }

    // ---------------------------------------------------------------- proventos

    @Test
    void registraEListaProventosDoMaisRecenteParaOMaisAntigo() throws Exception {
        cadastrarPadrao("HGLG11", "FII");
        registrarProvento("HGLG11", "2026-09-30", "1.10").andExpect(status().isCreated());
        registrarProvento("HGLG11", "2026-10-31", "1.10").andExpect(status().isCreated());

        mockMvc.perform(get("/api/ativos/HGLG11/proventos"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].dataCom").value("2026-10-31"))
            .andExpect(jsonPath("$[0].tipo").value("RENDIMENTO"));
    }

    @Test
    void recusaPagamentoAntesDaDataCom() throws Exception {
        cadastrarPadrao("HGLG11", "FII");

        mockMvc.perform(post("/api/ativos/HGLG11/proventos").contentType(MediaType.APPLICATION_JSON).content("""
                {"tipo": "RENDIMENTO", "valorPorCota": 1.10, "dataCom": "2026-10-31",
                 "dataPagamento": "2026-10-01", "fonte": "manual"}
                """))
            .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- helpers

    private ResultActions cadastrar(String json) throws Exception {
        return mockMvc.perform(post("/api/ativos").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void cadastrarPadrao(String ticker, String tipo) throws Exception {
        cadastrar("""
            {"ticker": "%s", "nome": "Ativo %s", "tipo": "%s", "controleEstatal": "PRIVADO"}
            """.formatted(ticker, ticker, tipo))
            .andExpect(status().isCreated());
    }

    private ResultActions registrarCotacao(String ticker, String data, String fechamento) throws Exception {
        return mockMvc.perform(post("/api/ativos/{ticker}/cotacoes", ticker)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"dataPregao": "%s", "abertura": %s, "maxima": %s, "minima": %s,
                 "fechamento": %s, "volume": 1000, "fonte": "manual"}
                """.formatted(data, fechamento, fechamento, fechamento, fechamento)));
    }

    private ResultActions registrarProvento(String ticker, String dataCom, String valor) throws Exception {
        return mockMvc.perform(post("/api/ativos/{ticker}/proventos", ticker)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"tipo": "RENDIMENTO", "valorPorCota": %s, "dataCom": "%s", "fonte": "manual"}
                """.formatted(valor, dataCom)));
    }
}
