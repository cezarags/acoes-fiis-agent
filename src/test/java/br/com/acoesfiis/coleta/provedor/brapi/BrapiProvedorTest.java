package br.com.acoesfiis.coleta.provedor.brapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestToUriTemplate;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withTooManyRequests;

import br.com.acoesfiis.ativo.Ticker;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.ativo.TipoProvento;
import br.com.acoesfiis.coleta.provedor.AcessoRecusadoException;
import br.com.acoesfiis.coleta.provedor.CandleDiario;
import br.com.acoesfiis.coleta.provedor.CotacaoInstantanea;
import br.com.acoesfiis.coleta.provedor.FalhaNoProvedorException;
import br.com.acoesfiis.coleta.provedor.IndicadoresColetados;
import br.com.acoesfiis.coleta.provedor.ProventoColetado;
import br.com.acoesfiis.coleta.resiliencia.LimitadorDeTaxa;
import br.com.acoesfiis.coleta.resiliencia.Retentativa;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Testa o adaptador contra uma brapi <b>simulada</b>: o {@link MockRestServiceServer}
 * intercepta as requisições do {@link RestClient} antes de irem para a rede.
 *
 * <p>Por que não chamar a API de verdade? Porque o teste ficaria lento, dependeria de
 * internet e de cota, e quebraria quando o preço da PETR4 mudasse. Os JSONs abaixo são
 * copiados dos exemplos da documentação oficial da brapi (v2), reduzidos.
 *
 * <p>Sem contexto Spring: é um teste de unidade, roda em milissegundos.
 */
class BrapiProvedorTest {

    private static final Instant AGORA = Instant.parse("2026-11-27T15:00:00Z");
    private static final BrapiProperties PROPRIEDADES = new BrapiProperties(
        "https://brapi.test", "token-secreto", Duration.ofSeconds(1), Duration.ofSeconds(1), 600, 3,
        Duration.ofSeconds(1), Duration.ofSeconds(30));

    private MockRestServiceServer servidor;
    private BrapiProvedor provedor;
    private final List<Duration> esperas = new ArrayList<>();

    @BeforeEach
    void montar() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        Clock relogio = Clock.fixed(AGORA, ZoneId.of("America/Sao_Paulo"));
        // Espera falsa: só anota. O teste de retentativa não dorme de verdade.
        Retentativa retentativa = new Retentativa(3, Duration.ofSeconds(1), Duration.ofSeconds(30),
            esperas::add, () -> 0.0);
        LimitadorDeTaxa limitador = new LimitadorDeTaxa(600, relogio, d -> { });
        provedor = new BrapiProvedor(BrapiProvedor.criarRestClient(builder, PROPRIEDADES), retentativa,
            limitador, relogio);
    }

    // ------------------------------------------------------------ cotação

    @Test
    void traduzCotacaoEEnviaTokenNoCabecalho() {
        servidor.expect(once(), requestTo("https://brapi.test/api/v2/stocks/quote?symbols=PETR4"))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-secreto"))
            .andRespond(json("""
                {"results": [{"requestedSymbol": "PETR4", "symbol": "PETR4", "changed": false,
                  "data": {"shortName": "PETROBRAS PN EX N2", "currency": "BRL",
                           "regularMarketPrice": 41.18, "regularMarketDayHigh": 41.53,
                           "regularMarketTime": "2026-06-14T05:15:42.000Z", "marketCap": null,
                           "campoQueAindaNaoExiste": 123}}],
                 "requestedAt": "2026-06-14T05:03:16.000Z", "took": 286}
                """));

        Optional<CotacaoInstantanea> cotacao = provedor.cotacaoAtual(new Ticker("PETR4"));

        assertThat(cotacao).contains(
            new CotacaoInstantanea(new BigDecimal("41.18"), Instant.parse("2026-06-14T05:15:42Z")));
        servidor.verify();
    }

    @Test
    void semTokenNaoEnviaCabecalhoAuthorization() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer semToken = MockRestServiceServer.bindTo(builder).build();
        BrapiProperties propriedades = new BrapiProperties("https://brapi.test", " ", Duration.ofSeconds(1),
            Duration.ofSeconds(1), 600, 1, Duration.ofSeconds(1), Duration.ofSeconds(1));
        Clock relogio = Clock.fixed(AGORA, ZoneId.of("UTC"));
        BrapiProvedor anonimo = new BrapiProvedor(BrapiProvedor.criarRestClient(builder, propriedades),
            new Retentativa(1, Duration.ZERO, Duration.ZERO, d -> { }, () -> 0),
            new LimitadorDeTaxa(600, relogio, d -> { }), relogio);

        semToken.expect(requestTo("https://brapi.test/api/v2/stocks/quote?symbols=VALE3"))
            .andExpect(request -> assertThat(request.getHeaders().containsKey(HttpHeaders.AUTHORIZATION)).isFalse())
            .andRespond(json("{\"results\": []}"));

        assertThat(anonimo.cotacaoAtual(new Ticker("VALE3"))).isEmpty();
        semToken.verify();
    }

    @Test
    void ativoInexistenteNaFonteViraVazioENaoErro() {
        servidor.expect(requestTo("https://brapi.test/api/v2/stocks/quote?symbols=XPTO3"))
            .andRespond(withResourceNotFound().contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\": true, \"message\": \"Não encontrado\", \"code\": \"NOT_FOUND\"}"));

        assertThat(provedor.cotacaoAtual(new Ticker("XPTO3"))).isEmpty();
    }

    // ----------------------------------------------------------- histórico

    @Test
    void traduzHistoricoConvertendoEpochParaDataDoPregao() {
        servidor.expect(requestToUriTemplate(
                "https://brapi.test/api/v2/stocks/historical?symbols=PETR4&interval=1d"
                    + "&startDate=2026-11-20&endDate=2026-11-27&sortOrder=asc"))
            .andRespond(json("""
                {"results": [{"symbol": "PETR4", "data": {"usedInterval": "1d", "historicalDataPrice": [
                  {"date": 1795748400, "open": 31.10, "high": 31.80, "low": 30.95, "close": 31.50,
                   "volume": 34081000, "adjustedClose": 31.50},
                  {"date": 1795662000, "open": 30.00, "high": 31.20, "low": 29.90, "close": 31.00,
                   "volume": 28000000, "adjustedClose": 31.00},
                  {"date": 1795575600, "open": null, "high": 30.10, "low": 29.50, "close": 29.90, "volume": 1}
                ]}}]}
                """));

        List<CandleDiario> candles = provedor.historicoRecente(new Ticker("PETR4"), 7);

        // 1795662000 = 2026-11-26T03:00:00Z = meia-noite de 26/11 em Brasília.
        // O candle sem abertura foi descartado, e a lista volta em ordem cronológica.
        assertThat(candles).extracting(CandleDiario::dataPregao)
            .containsExactly(LocalDate.of(2026, 11, 26), LocalDate.of(2026, 11, 27));
        assertThat(candles.get(1).fechamento()).isEqualByComparingTo("31.50");
        assertThat(candles.get(1).volume()).isEqualTo(34_081_000L);
    }

    // ----------------------------------------------------------- proventos

    @Test
    void traduzProventosDeAcaoIgnorandoRotulosQueNaoSaoDinheiro() {
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith("https://brapi.test/api/v2/stocks/dividends")))
            .andExpect(queryParam("symbols", "ITUB4"))
            .andExpect(queryParam("startDate", "2026-01-01"))
            .andRespond(json("""
                {"results": [{"symbol": "ITUB4", "data": {"cashDividends": [
                  {"assetIssued": "BRITUBACNPR1", "paymentDate": "2026-12-01T03:00:00.000Z", "rate": 0.0182,
                   "relatedTo": "", "approvedOn": null, "label": "JCP",
                   "lastDatePrior": "2026-10-31T03:00:00.000Z", "exDate": "2026-11-03T03:00:00.000Z"},
                  {"paymentDate": null, "rate": 1.25, "label": "DIVIDENDO",
                   "lastDatePrior": "2026-11-20T03:00:00.000Z"},
                  {"paymentDate": "2026-05-02T03:00:00.000Z", "rate": 0.1, "label": "BONIFICACAO",
                   "lastDatePrior": "2026-04-01T03:00:00.000Z"}
                ], "stockDividends": []}}]}
                """));

        List<ProventoColetado> proventos = provedor.proventos(new Ticker("ITUB4"), TipoAtivo.ACAO,
            LocalDate.of(2026, 1, 1));

        assertThat(proventos).containsExactly(
            new ProventoColetado(TipoProvento.JCP, new BigDecimal("0.0182"), LocalDate.of(2026, 10, 31),
                LocalDate.of(2026, 12, 1)),
            new ProventoColetado(TipoProvento.DIVIDENDO, new BigDecimal("1.25"), LocalDate.of(2026, 11, 20), null));
    }

    @Test
    void fiiUsaRotaPropriaEFormatoDeDataDiferente() {
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith("https://brapi.test/api/v2/fii/dividends")))
            .andExpect(queryParam("symbols", "MXRF11"))
            .andRespond(json("""
                {"dividends": [
                  {"symbol": "MXRF11", "approvedOn": null, "label": "RENDIMENTO",
                   "lastDatePrior": "2025-12-01 00:00:00+00", "exDate": "2025-12-01 00:00:00+00",
                   "paymentDate": "2025-12-15 00:00:00+00", "rate": 0.08941643, "rawRate": 0.09},
                  {"symbol": "MXRF11", "label": "AMORTIZAÇÃO",
                   "lastDatePrior": "2025-11-03 00:00:00+00", "paymentDate": "2025-11-14 00:00:00+00",
                   "rate": 0.05}
                ], "requestedAt": "2026-02-08T16:25:19.026Z", "took": 23}
                """));

        List<ProventoColetado> proventos = provedor.proventos(new Ticker("MXRF11"), TipoAtivo.FII,
            LocalDate.of(2025, 1, 1));

        // "00:00:00+00" é meia-noite em UTC: a data certa é 01/12, não 30/11 (como daria
        // convertendo para Brasília). E rawRate (valor pago) tem prioridade sobre rate.
        assertThat(proventos).containsExactly(
            new ProventoColetado(TipoProvento.RENDIMENTO, new BigDecimal("0.09"), LocalDate.of(2025, 12, 1),
                LocalDate.of(2025, 12, 15)),
            new ProventoColetado(TipoProvento.AMORTIZACAO, new BigDecimal("0.05"), LocalDate.of(2025, 11, 3),
                LocalDate.of(2025, 11, 14)));
    }

    @Test
    void planoSemProventosViraAcessoRecusadoSemRetentativa() {
        servidor.expect(once(), requestTo(org.hamcrest.Matchers.startsWith("https://brapi.test/api/v2/stocks/dividends")))
            .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\": true, \"message\": \"Recurso não disponível\", \"code\": \"FEATURE_NOT_AVAILABLE\"}"));

        assertThatThrownBy(() -> provedor.proventos(new Ticker("PETR4"), TipoAtivo.ACAO, LocalDate.of(2026, 1, 1)))
            .isInstanceOf(AcessoRecusadoException.class);
        servidor.verify(); // exatamente 1 chamada: 403 não é repetido
        assertThat(esperas).isEmpty();
    }

    // ---------------------------------------------------------- indicadores

    @Test
    void traduzIndicadoresMantendoNuloComoNulo() {
        servidor.expect(requestTo("https://brapi.test/api/v2/stocks/statistics?symbols=WEGE3"))
            .andRespond(json("""
                {"results": [{"symbol": "WEGE3", "data": {"enterpriseValue": 181192740000, "forwardPE": null,
                  "profitMargins": 0.16715191, "bookValue": 4.227962, "priceToBook": 10.078141,
                  "enterpriseToEbitda": 20.290693, "marketCap": 178847730000, "trailingPE": 28.445553,
                  "earningsPerShare": 1.4979494, "dividendYield": null}}]}
                """));

        IndicadoresColetados indicadores = provedor.indicadores(new Ticker("WEGE3")).orElseThrow();

        assertThat(indicadores.precoLucro()).isEqualByComparingTo("28.445553");
        assertThat(indicadores.precoValorPatrimonial()).isEqualByComparingTo("10.078141");
        assertThat(indicadores.valorDeMercado()).isEqualByComparingTo("178847730000");
        assertThat(indicadores.dividendYield()).isNull();
    }

    // --------------------------------------------------- erros e retentativa

    @Test
    void erro5xxEhRepetidoComBackoffAteDarCerto() {
        servidor.expect(times(2), requestTo("https://brapi.test/api/v2/stocks/quote?symbols=PETR4"))
            .andRespond(withServerError());
        servidor.expect(once(), requestTo("https://brapi.test/api/v2/stocks/quote?symbols=PETR4"))
            .andRespond(json("""
                {"results": [{"symbol": "PETR4", "data": {"regularMarketPrice": 41.18,
                  "regularMarketTime": "2026-06-14T05:15:42.000Z"}}]}
                """));

        assertThat(provedor.cotacaoAtual(new Ticker("PETR4"))).isPresent();
        assertThat(esperas).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    @Test
    void erro5xxPersistenteEsgotaAsTentativas() {
        servidor.expect(times(3), requestTo("https://brapi.test/api/v2/stocks/quote?symbols=PETR4"))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> provedor.cotacaoAtual(new Ticker("PETR4")))
            .isInstanceOf(FalhaNoProvedorException.class)
            .hasMessageContaining("503")
            .satisfies(e -> assertThat(((FalhaNoProvedorException) e).temporaria()).isTrue());
        servidor.verify();
    }

    @Test
    void erro429RespeitaRetryAfter() {
        servidor.expect(once(), requestTo("https://brapi.test/api/v2/stocks/quote?symbols=PETR4"))
            .andRespond(withTooManyRequests(7));
        servidor.expect(once(), requestTo("https://brapi.test/api/v2/stocks/quote?symbols=PETR4"))
            .andRespond(json("""
                {"results": [{"symbol": "PETR4", "data": {"regularMarketPrice": 41.18,
                  "regularMarketTime": "2026-06-14T05:15:42.000Z"}}]}
                """));

        assertThat(provedor.cotacaoAtual(new Ticker("PETR4"))).isPresent();
        assertThat(esperas).containsExactly(Duration.ofSeconds(7));
    }

    @Test
    void tokenInvalidoNaoEhRepetido() {
        servidor.expect(once(), requestTo("https://brapi.test/api/v2/stocks/quote?symbols=PETR4"))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\": true, \"message\": \"Token inválido\", \"code\": \"INVALID_TOKEN\"}"));

        assertThatThrownBy(() -> provedor.cotacaoAtual(new Ticker("PETR4")))
            .isInstanceOf(AcessoRecusadoException.class)
            .hasMessageContaining("BRAPI_TOKEN");
        servidor.verify();
    }

    @Test
    void jsonEmFormatoInesperadoEhFalhaPermanente() {
        servidor.expect(once(), requestTo("https://brapi.test/api/v2/stocks/quote?symbols=PETR4"))
            .andRespond(json("{\"results\": \"isto deveria ser uma lista\"}"));

        assertThatThrownBy(() -> provedor.cotacaoAtual(new Ticker("PETR4")))
            .isInstanceOf(FalhaNoProvedorException.class)
            .satisfies(e -> assertThat(((FalhaNoProvedorException) e).temporaria()).isFalse());
    }

    private static org.springframework.test.web.client.ResponseCreator json(String corpo) {
        return withSuccess(corpo, MediaType.APPLICATION_JSON);
    }
}
