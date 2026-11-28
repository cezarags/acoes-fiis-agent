package br.com.acoesfiis.coleta;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.acoesfiis.TestcontainersConfiguration;
import br.com.acoesfiis.ativo.AtivoService;
import br.com.acoesfiis.ativo.ControleEstatal;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.ativo.TipoProvento;
import br.com.acoesfiis.coleta.provedor.AcessoRecusadoException;
import br.com.acoesfiis.coleta.provedor.CandleDiario;
import br.com.acoesfiis.coleta.provedor.CotacaoInstantanea;
import br.com.acoesfiis.coleta.provedor.IndicadoresColetados;
import br.com.acoesfiis.coleta.provedor.ProvedorDeDadosDeMercado;
import br.com.acoesfiis.coleta.provedor.ProventoColetado;
import br.com.acoesfiis.support.LimpezaDoBanco;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Teste de integração da coleta: serviço → módulo ativo → JPA → PostgreSQL real.
 * A fonte de dados é o {@link ProvedorFalso}: nenhuma chamada sai para a internet.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, ColetaServiceTest.Falsos.class})
class ColetaServiceTest {

    /** 14h de sexta, 27/11/2026, em Brasília (17h UTC). */
    private static final Instant SEXTA_14H = Instant.parse("2026-11-27T17:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class Falsos {

        @Bean
        @Primary
        ProvedorFalso provedorFalso() {
            return new ProvedorFalso();
        }

        @Bean
        @Primary
        RelogioAjustavel relogioAjustavel() {
            return new RelogioAjustavel();
        }
    }

    @Autowired
    private ColetaService coleta;

    @Autowired
    private ProvedorFalso fonte;

    @Autowired
    private RelogioAjustavel relogio;

    @Autowired
    private AtivoService ativos;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void preparar() {
        LimpezaDoBanco.limpar(jdbc);
        fonte.limpar();
        relogio.ajustar(SEXTA_14H);
        ativos.cadastrar("PETR4", "Petrobras PN", TipoAtivo.ACAO, null, ControleEstatal.CONTROLE_ESTATAL);
        ativos.cadastrar("WEGE3", "WEG ON", TipoAtivo.ACAO, null, ControleEstatal.PRIVADO);
        ativos.cadastrar("HGLG11", "CSHG Logística", TipoAtivo.FII, null, ControleEstatal.PRIVADO);
    }

    @Test
    void oProvedorEmUsoEhOFalso(@Autowired ProvedorDeDadosDeMercado provedor, @Autowired Clock relogioDoSistema) {
        // Garantia de que o teste não chama a brapi de verdade.
        assertThat(provedor).isSameAs(fonte);
        assertThat(relogioDoSistema).isSameAs(relogio);
    }

    // ------------------------------------------------- cotações intradiárias

    @Test
    void gravaCotacaoIntradiariaComFonteEIgnoraLeituraRepetida() {
        Instant momento = Instant.parse("2026-11-27T16:30:00Z");
        fonte.cotacoes.put("PETR4", new CotacaoInstantanea(new BigDecimal("31.42"), momento));

        ResumoDaColeta primeira = coleta.coletarCotacoesIntradiarias();
        ResumoDaColeta segunda = coleta.coletarCotacoesIntradiarias(); // fonte ainda não atualizou

        assertThat(primeira.gravados()).isEqualTo(1);
        assertThat(segunda.gravados()).isZero();
        assertThat(segunda.repetidos()).isEqualTo(1);
        assertThat(jdbc.queryForMap("SELECT preco, fonte FROM cotacao_intradiaria"))
            .containsEntry("fonte", "fonte-falsa")
            .satisfies(linha -> assertThat((BigDecimal) linha.get("preco")).isEqualByComparingTo("31.42"));
    }

    @Test
    void foraDoPregaoNemChamaAFonte() {
        relogio.ajustar(Instant.parse("2026-11-28T15:00:00Z")); // sábado

        ResumoDaColeta resumo = coleta.coletarCotacoesIntradiarias();

        assertThat(resumo.interrompido()).isTrue();
        assertThat(fonte.chamadas).isEmpty();
    }

    @Test
    void falhaEmUmAtivoNaoImpedeOsOutros() {
        fonte.falhas.put("PETR4", ProvedorFalso.foraDoAr());
        fonte.cotacoes.put("WEGE3", new CotacaoInstantanea(new BigDecimal("50.10"), SEXTA_14H));
        fonte.cotacoes.put("HGLG11", new CotacaoInstantanea(new BigDecimal("160.00"), SEXTA_14H));

        ResumoDaColeta resumo = coleta.coletarCotacoesIntradiarias();

        assertThat(resumo.falhas()).isEqualTo(1);
        assertThat(resumo.gravados()).isEqualTo(2);
        assertThat(fonte.chamadas).containsExactly("HGLG11", "PETR4", "WEGE3");
    }

    // ------------------------------------------------------ fechamentos

    @Test
    void gravaFechamentosDeFormaIdempotenteERejeitaCandleIncoerente() {
        fonte.candles.put("PETR4", List.of(
            candle(LocalDate.of(2026, 11, 26), "30.00", "31.20", "29.90", "31.00"),
            candle(LocalDate.of(2026, 11, 27), "31.10", "31.80", "30.95", "31.50"),
            // mínima acima da máxima: erro da fonte, não pode entrar no banco
            candle(LocalDate.of(2026, 11, 25), "30.00", "29.00", "31.00", "30.00")));

        ResumoDaColeta primeira = coleta.coletarFechamentos();
        ResumoDaColeta segunda = coleta.coletarFechamentos();

        assertThat(primeira.gravados()).isEqualTo(2);
        assertThat(primeira.rejeitados()).isEqualTo(1);
        assertThat(segunda.gravados()).isZero();
        assertThat(segunda.repetidos()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cotacao WHERE fonte = 'fonte-falsa'", Integer.class))
            .isEqualTo(2);
    }

    // -------------------------------------------------------- proventos

    @Test
    void gravaProventosComFonte() {
        fonte.proventos.put("HGLG11", List.of(new ProventoColetado(TipoProvento.RENDIMENTO, new BigDecimal("1.10"),
            LocalDate.of(2026, 11, 28), LocalDate.of(2026, 12, 12))));

        assertThat(coleta.coletarProventos().gravados()).isEqualTo(1);
        assertThat(coleta.coletarProventos().repetidos()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT fonte FROM provento", String.class)).isEqualTo("fonte-falsa");
    }

    @Test
    void acessoRecusadoInterrompeOJobSemInsistirNosOutrosAtivos() {
        // Lista em ordem de ticker: HGLG11 é o primeiro.
        fonte.falhas.put("HGLG11", new AcessoRecusadoException("plano sem proventos"));

        ResumoDaColeta resumo = coleta.coletarProventos();

        assertThat(resumo.interrompido()).isTrue();
        assertThat(resumo.motivoDaInterrupcao()).contains("plano sem proventos");
        assertThat(fonte.chamadas).containsExactly("HGLG11");
    }

    // ------------------------------------------------------ indicadores

    @Test
    void indicadoresSoDeAcoesUmaVezPorDia() {
        fonte.indicadores.put("WEGE3", new IndicadoresColetados(new BigDecimal("28.44"), new BigDecimal("10.07"),
            null, null, null, null, null, null));

        ResumoDaColeta primeira = coleta.coletarIndicadores();
        ResumoDaColeta segunda = coleta.coletarIndicadores();

        // FII não é consultado. Na segunda rodada, WEGE3 já tem registro do dia e nem é
        // consultado de novo (economiza cota); PETR4, que veio vazio, é tentado outra vez.
        assertThat(fonte.chamadas).containsExactly("PETR4", "WEGE3", "PETR4");
        assertThat(primeira.gravados()).isEqualTo(1);
        assertThat(segunda.repetidos()).isEqualTo(1);
        assertThat(jdbc.queryForMap("SELECT preco_lucro, dividend_yield, data_referencia FROM indicador_fundamentalista"))
            .containsEntry("dividend_yield", null)
            .containsEntry("data_referencia", java.sql.Date.valueOf(LocalDate.of(2026, 11, 27)));
    }

    private static CandleDiario candle(LocalDate dia, String abertura, String maxima, String minima, String fechamento) {
        return new CandleDiario(dia, new BigDecimal(abertura), new BigDecimal(maxima), new BigDecimal(minima),
            new BigDecimal(fechamento), 1_000_000);
    }
}
