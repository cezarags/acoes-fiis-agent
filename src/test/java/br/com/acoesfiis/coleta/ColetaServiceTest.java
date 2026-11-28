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
import br.com.acoesfiis.coleta.provedor.CotacaoDeCambio;
import br.com.acoesfiis.coleta.provedor.DemonstrativoColetado;
import br.com.acoesfiis.coleta.provedor.IndicadoresDeFiiColetados;
import br.com.acoesfiis.coleta.provedor.LimiteDeRequisicoesException;
import br.com.acoesfiis.coleta.provedor.ValorMacroeconomico;
import br.com.acoesfiis.qualidade.IndicadoresDeFii;
import br.com.acoesfiis.support.LimpezaDoBanco;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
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
        assertThat(fonte.chamadas()).isEmpty();
    }

    @Test
    void falhaEmUmAtivoNaoImpedeOsOutros() {
        fonte.falhas.put("PETR4", ProvedorFalso.foraDoAr());
        fonte.cotacoes.put("WEGE3", new CotacaoInstantanea(new BigDecimal("50.10"), SEXTA_14H));
        fonte.cotacoes.put("HGLG11", new CotacaoInstantanea(new BigDecimal("160.00"), SEXTA_14H));

        ResumoDaColeta resumo = coleta.coletarCotacoesIntradiarias();

        assertThat(resumo.falhas()).isEqualTo(1);
        assertThat(resumo.gravados()).isEqualTo(2);
        assertThat(fonte.chamadas()).containsExactly("HGLG11", "PETR4", "WEGE3");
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
        // Ações primeiro, em ordem de ticker: PETR4 é o primeiro.
        fonte.falhas.put("PETR4", new AcessoRecusadoException("plano sem proventos"));

        ResumoDaColeta resumo = coleta.coletarProventos();

        // Nem WEGE3 nem o FII são consultados: o "não" vale para a conta inteira.
        assertThat(resumo.interrompido()).isTrue();
        assertThat(resumo.motivoDaInterrupcao()).contains("plano sem proventos");
        assertThat(fonte.chamadas()).containsExactly("PETR4");
    }

    @Test
    void cotaEsgotadaTambemInterrompeOJob() {
        fonte.falhas.put("HGLG11", new LimiteDeRequisicoesException("429", Duration.ofHours(1)));

        ResumoDaColeta resumo = coleta.coletarCotacoesIntradiarias();

        assertThat(resumo.interrompido()).isTrue();
        assertThat(fonte.chamadas()).containsExactly("HGLG11");
    }

    // ------------------------------------------------------------ lotes

    @Test
    void emLotesGastaUmaChamadaPorLote() {
        fonte.ativosPorRequisicao = 2;
        fonte.cotacoes.put("PETR4", new CotacaoInstantanea(new BigDecimal("31.42"), SEXTA_14H));
        fonte.cotacoes.put("WEGE3", new CotacaoInstantanea(new BigDecimal("50.10"), SEXTA_14H));

        ResumoDaColeta resumo = coleta.coletarCotacoesIntradiarias();

        // 3 ativos com 2 por chamada: 2 requisições em vez de 3. HGLG11 sem dado não é erro.
        assertThat(fonte.lotes).containsExactly(List.of("HGLG11", "PETR4"), List.of("WEGE3"));
        assertThat(resumo.gravados()).isEqualTo(2);
        assertThat(resumo.falhas()).isZero();
    }

    @Test
    void falhaEmUmLoteNaoImpedeOProximo() {
        fonte.ativosPorRequisicao = 2;
        fonte.falhas.put("PETR4", ProvedorFalso.foraDoAr());
        fonte.cotacoes.put("WEGE3", new CotacaoInstantanea(new BigDecimal("50.10"), SEXTA_14H));

        ResumoDaColeta resumo = coleta.coletarCotacoesIntradiarias();

        // O lote [HGLG11, PETR4] inteiro falhou (2 ativos); o lote [WEGE3] seguiu.
        assertThat(resumo.falhas()).isEqualTo(2);
        assertThat(resumo.gravados()).isEqualTo(1);
    }

    @Test
    void proventosDeFiisSaoColetadosDepoisDosDeAcoes() {
        fonte.proventos.put("PETR4", List.of(new ProventoColetado(TipoProvento.JCP, new BigDecimal("0.47"),
            LocalDate.of(2026, 11, 3), null)));
        fonte.proventos.put("HGLG11", List.of(new ProventoColetado(TipoProvento.RENDIMENTO, new BigDecimal("1.10"),
            LocalDate.of(2026, 10, 30), LocalDate.of(2026, 11, 14))));

        ResumoDaColeta resumo = coleta.coletarProventos();

        assertThat(fonte.chamadas()).containsExactly("PETR4", "WEGE3", "HGLG11");
        assertThat(resumo.ativos()).isEqualTo(3);
        assertThat(resumo.gravados()).isEqualTo(2);
    }

    // ---------------------------------------------- demonstrativos e FIIs

    @Test
    void demonstrativosAlimentamOFiltroDeQualidadeEIgnoramAnoCorrente() {
        fonte.demonstrativos.put("PETR4", List.of(
            demonstrativo(2026, "100", "10"), // exercício ainda aberto: ignorado
            demonstrativo(2025, "110605000000", "417587000000"),
            demonstrativo(2024, "37009000000", "367514000000")));

        ResumoDaColeta primeira = coleta.coletarDemonstrativos();
        ResumoDaColeta segunda = coleta.coletarDemonstrativos();

        assertThat(primeira.gravados()).isEqualTo(2);
        assertThat(segunda.gravados()).isZero();
        assertThat(jdbc.queryForList("SELECT ano FROM demonstrativo_anual WHERE fonte = 'fonte-falsa' ORDER BY ano",
            Integer.class)).containsExactly(2024, 2025);
    }

    @Test
    void indicadoresDeFiiViramVpPorCotaParaOFiltroEOPrecoTeto(@Autowired IndicadoresDeFii leitura) {
        fonte.indicadoresDeFii.put("HGLG11", new IndicadoresDeFiiColetados(LocalDate.of(2026, 10, 1),
            new BigDecimal("165.02474631029"), new BigDecimal("0.8865337"), new BigDecimal("0.09213944")));

        assertThat(coleta.coletarIndicadoresDeFii().gravados()).isEqualTo(1);
        assertThat(coleta.coletarIndicadoresDeFii().repetidos()).isEqualTo(1);

        // Só FII é consultado, e a concentração fica nula: a fonte não informa.
        assertThat(fonte.chamadas()).containsExactly("HGLG11", "HGLG11");
        assertThat(jdbc.queryForMap("SELECT maior_exposicao_percentual, vacancia_fisica_percentual FROM indicador_fii"))
            .containsEntry("maior_exposicao_percentual", null)
            .containsEntry("vacancia_fisica_percentual", null);
        Long hglg = ativos.buscarPorTicker("HGLG11").id();
        assertThat(leitura.valorPatrimonialMaisRecente(hglg)).hasValueSatisfying(vp -> {
            assertThat(vp.valor()).isEqualByComparingTo("165.024746");
            assertThat(vp.fonte()).isEqualTo("fonte-falsa");
        });
    }

    // ---------------------------------------------------- câmbio e macro

    @Test
    void gravaCambioEMacroDeFormaIdempotente(@Autowired LeituraDeMercado leitura) {
        fonte.cambio.add(new CotacaoDeCambio("USD-BRL", new BigDecimal("5.3412"), new BigDecimal("5.3418"),
            Instant.parse("2026-11-27T16:05:00Z")));
        fonte.macro.add(new ValorMacroeconomico("selic", LocalDate.of(2026, 11, 26), new BigDecimal("15.0"),
            "percentPerYear"));
        fonte.macro.add(new ValorMacroeconomico("ipca", LocalDate.of(2026, 10, 1), new BigDecimal("-0.11"),
            "percentPerMonth"));

        assertThat(coleta.coletarCambio().gravados()).isEqualTo(1);
        assertThat(coleta.coletarCambio().repetidos()).isEqualTo(1);
        assertThat(coleta.coletarIndicadoresMacro().gravados()).isEqualTo(2);
        assertThat(coleta.coletarIndicadoresMacro().repetidos()).isEqualTo(2);

        assertThat(leitura.ultimoCambio("USD-BRL")).hasValueSatisfying(c ->
            assertThat(c.venda()).isEqualByComparingTo("5.3418"));
        // Deflação: valor negativo é dado legítimo, não erro.
        assertThat(leitura.ultimoIndicadorMacro("ipca")).hasValueSatisfying(m -> {
            assertThat(m.valor()).isEqualByComparingTo("-0.11");
            assertThat(m.unidade()).isEqualTo("percentPerMonth");
        });
    }

    @Test
    void planoSemCambioInterrompeSemDerrubarNada() {
        fonte.falhaGeral = new AcessoRecusadoException("brapi respondeu 403: o plano atual não inclui este dado");

        ResumoDaColeta resumo = coleta.coletarCambio();

        assertThat(resumo.interrompido()).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cotacao_cambio", Integer.class)).isZero();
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
        assertThat(fonte.chamadas()).containsExactly("PETR4", "WEGE3", "PETR4");
        assertThat(primeira.gravados()).isEqualTo(1);
        assertThat(segunda.repetidos()).isEqualTo(1);
        assertThat(jdbc.queryForMap("SELECT preco_lucro, dividend_yield, data_referencia FROM indicador_fundamentalista"))
            .containsEntry("dividend_yield", null)
            .containsEntry("data_referencia", java.sql.Date.valueOf(LocalDate.of(2026, 11, 27)));
    }

    private static DemonstrativoColetado demonstrativo(int ano, String lucro, String patrimonio) {
        return new DemonstrativoColetado(ano, new BigDecimal("497549000000"), new BigDecimal(lucro),
            new BigDecimal(patrimonio), new BigDecimal("230016000000"), new BigDecimal("333417000000"));
    }

    private static CandleDiario candle(LocalDate dia, String abertura, String maxima, String minima, String fechamento) {
        return new CandleDiario(dia, new BigDecimal(abertura), new BigDecimal(maxima), new BigDecimal(minima),
            new BigDecimal(fechamento), 1_000_000);
    }
}
