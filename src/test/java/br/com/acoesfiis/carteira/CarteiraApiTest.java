package br.com.acoesfiis.carteira;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.acoesfiis.TestcontainersConfiguration;
import br.com.acoesfiis.ativo.AtivoService;
import br.com.acoesfiis.ativo.ControleEstatal;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.support.LimpezaDoBanco;
import com.jayway.jsonpath.JsonPath;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@WithMockUser
class CarteiraApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    // O "arrange" usa o serviço direto: é mais curto e o cadastro de ativos já tem
    // seus próprios testes de API em AtivoApiTest.
    @Autowired
    private AtivoService ativoService;

    private long carteiraId;

    @BeforeEach
    void prepararCenario() throws Exception {
        LimpezaDoBanco.limpar(jdbc);
        ativoService.cadastrar("HGLG11", "CSHG Logística", TipoAtivo.FII, null, ControleEstatal.PRIVADO);
        ativoService.cadastrar("BBAS3", "Banco do Brasil ON", TipoAtivo.ACAO, null, ControleEstatal.CONTROLE_ESTATAL);
        carteiraId = criarCarteira("Renda passiva");
    }

    @Test
    void criaCarteiraVazia() throws Exception {
        mockMvc.perform(post("/api/carteiras").contentType(MediaType.APPLICATION_JSON).content("""
                {"nome": "Longo prazo"}
                """))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", containsString("/api/carteiras/")))
            .andExpect(jsonPath("$.nome").value("Longo prazo"))
            .andExpect(jsonPath("$.custoTotal").value(0))
            .andExpect(jsonPath("$.posicoes", hasSize(0)));
    }

    @Test
    void recusaNomeDeCarteiraDuplicado() throws Exception {
        mockMvc.perform(post("/api/carteiras").contentType(MediaType.APPLICATION_JSON).content("""
                {"nome": "Renda passiva"}
                """))
            .andExpect(status().isConflict());
    }

    @Test
    void duasComprasCalculamPrecoMedioECustoTotal() throws Exception {
        comprar("HGLG11", 10, "160.00").andExpect(status().isOk());

        comprar("hglg11", 30, "168.00")
            .andExpect(status().isOk())
            // (10 * 160 + 30 * 168) / 40 = 6640 / 40 = 166
            .andExpect(jsonPath("$.posicoes", hasSize(1)))
            .andExpect(jsonPath("$.posicoes[0].quantidade").value(40))
            .andExpect(jsonPath("$.posicoes[0].precoMedio").value(166.0))
            .andExpect(jsonPath("$.custoTotal").value(6640.0));
    }

    @Test
    void posicaoEmAtivoEstatalMostraAlerta() throws Exception {
        comprar("HGLG11", 10, "160").andExpect(status().isOk());
        comprar("BBAS3", 100, "28.50").andExpect(status().isOk());

        mockMvc.perform(get("/api/carteiras/{id}", carteiraId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.posicoes", hasSize(2)))
            // ordenado por ticker: BBAS3 antes de HGLG11
            .andExpect(jsonPath("$.posicoes[0].ticker").value("BBAS3"))
            .andExpect(jsonPath("$.posicoes[0].controleEstatal").value("CONTROLE_ESTATAL"))
            .andExpect(jsonPath("$.posicoes[0].alertas", hasSize(1)))
            .andExpect(jsonPath("$.posicoes[1].alertas", hasSize(0)));
    }

    @Test
    void vendaParcialMantemPrecoMedioEVendaTotalRemovePosicao() throws Exception {
        comprar("HGLG11", 40, "166").andExpect(status().isOk());

        vender("HGLG11", 15)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.posicoes[0].quantidade").value(25))
            .andExpect(jsonPath("$.posicoes[0].precoMedio").value(166.0));

        vender("HGLG11", 25)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.posicoes", hasSize(0)));

        // A linha sumiu mesmo do banco (orphanRemoval), não ficou com quantidade zero.
        Integer linhas = jdbc.queryForObject("SELECT count(*) FROM posicao", Integer.class);
        org.assertj.core.api.Assertions.assertThat(linhas).isZero();
    }

    @Test
    void naoVendeMaisDoQueTem() throws Exception {
        comprar("HGLG11", 10, "160").andExpect(status().isOk());

        vender("HGLG11", 11)
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.detail").value(containsString("posição tem 10")));
    }

    @Test
    void naoVendeAtivoQueNaoEstaNaCarteira() throws Exception {
        vender("BBAS3", 1).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void naoCompraAtivoNaoCadastrado() throws Exception {
        comprar("XPTO3", 1, "10").andExpect(status().isNotFound());
    }

    @Test
    void validaCorpoDaCompra() throws Exception {
        mockMvc.perform(post("/api/carteiras/{id}/compras", carteiraId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"ticker": "HGLG11", "quantidade": -5, "preco": 0}
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campos.quantidade").exists())
            .andExpect(jsonPath("$.campos.preco").exists());
    }

    @Test
    void carteiraInexistenteRetorna404() throws Exception {
        mockMvc.perform(get("/api/carteiras/{id}", 999_999))
            .andExpect(status().isNotFound());
    }

    private long criarCarteira(String nome) throws Exception {
        String corpo = mockMvc.perform(post("/api/carteiras").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\": \"%s\"}".formatted(nome)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corpo, "$.id")).longValue();
    }

    private ResultActions comprar(String ticker, long quantidade, String preco) throws Exception {
        return mockMvc.perform(post("/api/carteiras/{id}/compras", carteiraId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ticker": "%s", "quantidade": %d, "preco": %s}
                """.formatted(ticker, quantidade, preco)));
    }

    private ResultActions vender(String ticker, long quantidade) throws Exception {
        return mockMvc.perform(post("/api/carteiras/{id}/vendas", carteiraId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ticker": "%s", "quantidade": %d}
                """.formatted(ticker, quantidade)));
    }
}
