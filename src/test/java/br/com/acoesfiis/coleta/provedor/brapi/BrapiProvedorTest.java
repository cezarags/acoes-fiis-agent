package br.com.acoesfiis.coleta.provedor.brapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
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
import br.com.acoesfiis.coleta.provedor.CotacaoDeCambio;
import br.com.acoesfiis.coleta.provedor.CotacaoInstantanea;
import br.com.acoesfiis.coleta.provedor.DemonstrativoColetado;
import br.com.acoesfiis.coleta.provedor.FalhaNoProvedorException;
import br.com.acoesfiis.coleta.provedor.IndicadoresColetados;
import br.com.acoesfiis.coleta.provedor.IndicadoresDeFiiColetados;
import br.com.acoesfiis.coleta.provedor.ProventoColetado;
import br.com.acoesfiis.coleta.provedor.ValorMacroeconomico;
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
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

/**
 * Testa o adaptador contra uma brapi <b>simulada</b>: o {@link MockRestServiceServer}
 * intercepta as requisições do {@link RestClient} antes de irem para a rede.
 *
 * <p>Por que não chamar a API de verdade? Porque o teste ficaria lento, dependeria de
 * internet e de cota, e quebraria quando o preço da PETR4 mudasse. Os JSONs abaixo são
 * <b>respostas reais</b> da brapi (sandbox, PETR4/VALE3/MXRF11/HGLG11, 28/11/2026),
 * reduzidas. Câmbio e macro exigem token: esses seguem o schema do openapi.json.
 *
 * <p>Sem contexto Spring: é um teste de unidade, roda em milissegundos.
 */
class BrapiProvedorTest {

    private static final Instant AGORA = Instant.parse("2026-11-27T15:00:00Z");
    private static final Ticker PETR4 = new Ticker("PETR4");
    private static final Ticker VALE3 = new Ticker("VALE3");
    private static final Ticker MXRF11 = new Ticker("MXRF11");
    private static final Ticker HGLG11 = new Ticker("HGLG11");

    private MockRestServiceServer servidor;
    private BrapiProvedor provedor;
    private final List<Duration> esperas = new ArrayList<>();

    @BeforeEach
    void montar() {
        provedor = montar("token-secreto", 20);
    }

    private BrapiProvedor montar(String token, int ativosPorRequisicao) {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        BrapiProperties propriedades = new BrapiProperties("https://brapi.test", token, Duration.ofSeconds(1),
            Duration.ofSeconds(1), 600, 3, Duration.ofSeconds(1), Duration.ofSeconds(30), ativosPorRequisicao);
        Clock relogio = Clock.fixed(AGORA, ZoneId.of("America/Sao_Paulo"));
        // Espera falsa: só anota. O teste de retentativa não dorme de verdade.
        Retentativa retentativa = new Retentativa(3, Duration.ofSeconds(1), Duration.ofSeconds(30),
            esperas::add, () -> 0.0);
        LimitadorDeTaxa limitador = new LimitadorDeTaxa(600, relogio, d -> { });
        return new BrapiProvedor(BrapiProvedor.criarRestClient(builder, propriedades), retentativa, limitador,
            relogio, ativosPorRequisicao);
    }

    // ------------------------------------------------------------ cotação e lotes

    @Test
    void cotacaoDeVariosAtivosNumaUnicaChamadaComTokenNoCabecalho() {
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andExpect(method(HttpMethod.GET))
            .andExpect(queryParam("symbols", "PETR4,VALE3"))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-secreto"))
            .andRespond(json("""
                {"results":[{"requestedSymbol":"PETR4","symbol":"PETR4","changed":false,"data":{
                   "shortName":"PETR4","currency":"BRL","regularMarketPrice":42.14,"regularMarketDayHigh":44.87,
                   "regularMarketTime":"2026-11-28T01:31:31.000Z","marketCap":594732520082,
                   "campoQueAindaNaoExiste":123}},
                 {"requestedSymbol":"VALE3","symbol":"VALE3","changed":false,"data":{
                   "regularMarketPrice":57.19,"regularMarketTime":"2026-11-28T01:31:31.000Z"}}],
                 "requestedAt":"2026-11-28T03:57:45.522Z","took":0}
                """));

        Map<Ticker, CotacaoInstantanea> cotacoes = provedor.cotacoesAtuais(List.of(PETR4, VALE3));

        assertThat(cotacoes).containsOnly(
            Map.entry(PETR4, new CotacaoInstantanea(new BigDecimal("42.14"), Instant.parse("2026-11-28T01:31:31Z"))),
            Map.entry(VALE3, new CotacaoInstantanea(new BigDecimal("57.19"), Instant.parse("2026-11-28T01:31:31Z"))));
        servidor.verify();
    }

    @Test
    void planoGratuitoFazUmaChamadaPorAtivo() {
        BrapiProvedor gratuito = montar("token-secreto", 1);
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andExpect(queryParam("symbols", "PETR4"))
            .andRespond(json(cotacaoUnica("PETR4", "42.14")));
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andExpect(queryParam("symbols", "VALE3"))
            .andRespond(json(cotacaoUnica("VALE3", "57.19")));

        assertThat(gratuito.cotacoesAtuais(List.of(PETR4, VALE3))).containsOnlyKeys(PETR4, VALE3);
        servidor.verify();
    }

    @Test
    void semTokenNaoEnviaCabecalhoAuthorization() {
        BrapiProvedor anonimo = montar(" ", 20);
        servidor.expect(requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andExpect(request -> assertThat(request.getHeaders().containsKey(HttpHeaders.AUTHORIZATION)).isFalse())
            .andRespond(json("{\"results\": []}"));

        assertThat(anonimo.cotacoesAtuais(List.of(VALE3))).isEmpty();
        servidor.verify();
    }

    @Test
    void tickerRenomeadoEhIndexadoPeloQuePedimos() {
        servidor.expect(requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andRespond(json("""
                {"results":[{"requestedSymbol":"ELET3","symbol":"AXIA3","changed":true,"data":{
                   "regularMarketPrice":50.00,"regularMarketTime":"2026-11-27T20:00:00.000Z"}}]}
                """));

        // No nosso banco o ativo continua cadastrado como ELET3.
        assertThat(provedor.cotacoesAtuais(List.of(new Ticker("ELET3")))).containsOnlyKeys(new Ticker("ELET3"));
    }

    @Test
    void campoNuloOuPrecoAusenteNaoViraCotacao() {
        servidor.expect(requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andRespond(json("""
                {"results":[{"requestedSymbol":"PETR4","symbol":"PETR4","data":{
                   "regularMarketPrice":null,"regularMarketTime":"2026-11-28T01:31:31.000Z"}},
                 {"requestedSymbol":"VALE3","symbol":"VALE3","data":null}]}
                """));

        assertThat(provedor.cotacoesAtuais(List.of(PETR4, VALE3))).isEmpty();
    }

    @Test
    void loteCom404ERepetidoUmAUmParaNaoPerderOsOutros() {
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andExpect(queryParam("symbols", "PETR4,XPTO3"))
            .andRespond(naoEncontrado());
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andExpect(queryParam("symbols", "PETR4"))
            .andRespond(json(cotacaoUnica("PETR4", "42.14")));
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andExpect(queryParam("symbols", "XPTO3"))
            .andRespond(naoEncontrado());

        assertThat(provedor.cotacoesAtuais(List.of(PETR4, new Ticker("XPTO3")))).containsOnlyKeys(PETR4);
        servidor.verify();
        assertThat(esperas).isEmpty(); // 404 é permanente: nada de retentativa
    }

    // ----------------------------------------------------------- histórico

    @Test
    void historicoEmLoteConvertendoEpochParaDataDoPregao() {
        servidor.expect(requestTo(startsWith("https://brapi.test/api/v2/stocks/historical")))
            .andExpect(queryParam("symbols", "PETR4,VALE3"))
            .andExpect(queryParam("interval", "1d"))
            .andExpect(queryParam("startDate", "2026-11-20"))
            .andExpect(queryParam("endDate", "2026-11-27"))
            .andRespond(json("""
                {"results":[{"requestedSymbol":"PETR4","symbol":"PETR4","changed":false,"data":{
                   "usedInterval":"1d","historicalDataPrice":[
                   {"date":1795489200,"open":40.89,"high":42.25,"low":40.41,"close":40.55,"volume":89295300},
                   {"date":1795402800,"open":42.23,"high":42.35,"low":41.27,"close":41.3,"volume":46632900},
                   {"date":1795575600,"open":null,"high":41.51,"low":40.41,"close":41.36,"volume":1}]}},
                 {"requestedSymbol":"VALE3","symbol":"VALE3","changed":false,"data":{"historicalDataPrice":[
                   {"date":1795402800,"open":58.2,"high":59.2,"low":57.67,"close":58.41,"volume":null}]}}]}
                """));

        Map<Ticker, List<CandleDiario>> candles = provedor.historicoRecente(List.of(PETR4, VALE3), 7);

        // 1795402800 = 2026-11-23T03:00:00Z = meia-noite de 23/11 em Brasília.
        // O candle sem abertura foi descartado, e a lista volta em ordem cronológica.
        assertThat(candles.get(PETR4)).extracting(CandleDiario::dataPregao)
            .containsExactly(LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 24));
        assertThat(candles.get(PETR4).get(1).fechamento()).isEqualByComparingTo("40.55");
        assertThat(candles.get(VALE3).getFirst().volume()).isZero(); // volume nulo vira 0, preço nunca
    }

    // ----------------------------------------------------------- proventos

    @Test
    void proventosDeAcaoEmLoteIgnorandoRotulosQueNaoSaoDinheiro() {
        servidor.expect(requestTo(startsWith("https://brapi.test/api/v2/stocks/dividends")))
            .andExpect(queryParam("symbols", "PETR4,VALE3"))
            .andExpect(queryParam("startDate", "2025-12-01"))
            .andRespond(json("""
                {"results":[{"requestedSymbol":"PETR4","symbol":"PETR4","changed":false,"data":{"cashDividends":[
                   {"assetIssued":"BRPETRACNPR6","paymentDate":"2026-03-20T03:00:00.000Z","rate":0.17518233,
                    "label":"JCP","lastDatePrior":"2025-12-22T03:00:00.000Z","exDate":"2025-12-23T03:00:00.000Z"},
                   {"paymentDate":null,"rate":0.29642144,"label":"DIVIDENDO","lastDatePrior":"2025-12-22T03:00:00.000Z"},
                   {"paymentDate":"2026-05-02T03:00:00.000Z","rate":0.1,"label":"BONIFICACAO",
                    "lastDatePrior":"2026-04-01T03:00:00.000Z"},
                   {"paymentDate":"2025-11-20T03:00:00.000Z","rate":0.5,"label":"DIVIDENDO",
                    "lastDatePrior":"2025-11-03T03:00:00.000Z"}],"stockDividends":[],"subscriptions":[]}},
                 {"requestedSymbol":"VALE3","symbol":"VALE3","changed":false,"data":{"cashDividends":[]}}]}
                """));

        Map<Ticker, List<ProventoColetado>> proventos = provedor.proventos(List.of(PETR4, VALE3), TipoAtivo.ACAO,
            LocalDate.of(2025, 12, 1));

        // A data-com de 03/11/2025 é anterior a "desde" e fica de fora; VALE3 sem proventos nem aparece.
        assertThat(proventos).containsOnlyKeys(PETR4);
        assertThat(proventos.get(PETR4)).containsExactly(
            new ProventoColetado(TipoProvento.JCP, new BigDecimal("0.17518233"), LocalDate.of(2025, 12, 22),
                LocalDate.of(2026, 3, 20)),
            new ProventoColetado(TipoProvento.DIVIDENDO, new BigDecimal("0.29642144"), LocalDate.of(2025, 12, 22),
                null));
    }

    @Test
    void proventosDeFiisVemNumaListaPlanaEAgrupamosPorTicker() {
        servidor.expect(requestTo(startsWith("https://brapi.test/api/v2/fii/dividends")))
            .andExpect(queryParam("symbols", "MXRF11,HGLG11"))
            .andRespond(json("""
                {"dividends":[
                  {"symbol":"HGLG11","approvedOn":null,"label":"RENDIMENTO","lastDatePrior":"2026-08-31T03:00:00.000Z",
                   "exDate":null,"paymentDate":"2026-09-15T03:00:00.000Z","rate":1.17,"rawRate":1.17},
                  {"symbol":"MXRF11","label":"RENDIMENTO","lastDatePrior":"2026-08-31T03:00:00.000Z",
                   "paymentDate":"2026-09-15T03:00:00.000Z","rate":0.0994,"rawRate":0.1},
                  {"symbol":"MXRF11","label":"AMORTIZAÇÃO","lastDatePrior":"2026-07-01 00:00:00+00",
                   "paymentDate":"2026-07-14 00:00:00+00","rate":0.05}],
                 "requestedAt":"2026-11-28T03:58:29.513Z","took":8}
                """));

        Map<Ticker, List<ProventoColetado>> proventos = provedor.proventos(List.of(MXRF11, HGLG11), TipoAtivo.FII,
            LocalDate.of(2026, 1, 1));

        // rawRate (valor pago) tem prioridade sobre rate. E o formato antigo de data
        // ("00:00:00+00", meia-noite em UTC) dá 01/07, e não 30/06.
        assertThat(proventos.get(MXRF11)).containsExactly(
            new ProventoColetado(TipoProvento.RENDIMENTO, new BigDecimal("0.1"), LocalDate.of(2026, 8, 31),
                LocalDate.of(2026, 9, 15)),
            new ProventoColetado(TipoProvento.AMORTIZACAO, new BigDecimal("0.05"), LocalDate.of(2026, 7, 1),
                LocalDate.of(2026, 7, 14)));
        assertThat(proventos.get(HGLG11)).hasSize(1);
    }

    @Test
    void planoSemProventosViraAcessoRecusadoSemRetentativaEComOCodigoDaFonte() {
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/dividends")))
            .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\": true, \"message\": \"Disponível a partir do plano Startup\", "
                    + "\"code\": \"FEATURE_NOT_AVAILABLE\"}"));

        assertThatThrownBy(() -> provedor.proventos(List.of(PETR4), TipoAtivo.ACAO, LocalDate.of(2026, 1, 1)))
            .isInstanceOf(AcessoRecusadoException.class)
            .hasMessageContaining("FEATURE_NOT_AVAILABLE")
            .hasMessageContaining("plano Startup");
        servidor.verify(); // exatamente 1 chamada: 403 não é repetido
        assertThat(esperas).isEmpty();
    }

    // ---------------------------------------------------------- indicadores

    @Test
    void indicadoresMantendoNuloComoNulo() {
        servidor.expect(requestTo(startsWith("https://brapi.test/api/v2/stocks/statistics")))
            .andExpect(queryParam("symbols", "PETR4,VALE3"))
            .andRespond(json("""
                {"results":[{"requestedSymbol":"PETR4","symbol":"PETR4","changed":false,"data":{
                   "priceHint":null,"enterpriseValue":843000198548.54,"forwardPE":null,"profitMargins":0.23848528,
                   "bookValue":39.15807778458756,"priceToBook":1.0761509,"enterpriseToEbitda":2.9087427,
                   "marketCap":543131198548.54,"trailingPE":3.8678772,"earningsPerShare":10.894864732155805,
                   "dividendYield":0.0867}},
                 {"requestedSymbol":"VALE3","symbol":"VALE3","changed":false,"data":{
                   "trailingPE":null,"priceToBook":null,"bookValue":null,"earningsPerShare":null,"dividendYield":null,
                   "profitMargins":null,"enterpriseToEbitda":null,"marketCap":null}}]}
                """));

        Map<Ticker, IndicadoresColetados> indicadores = provedor.indicadores(List.of(PETR4, VALE3));

        IndicadoresColetados petr4 = indicadores.get(PETR4);
        assertThat(petr4.precoLucro()).isEqualByComparingTo("3.8678772");
        assertThat(petr4.valorPatrimonialPorAcao()).isEqualByComparingTo("39.15807778458756");
        assertThat(petr4.dividendYield()).isEqualByComparingTo("0.0867"); // fração: 8,67%
        // Tudo nulo não vale um registro: VALE3 fica de fora, e não com zeros.
        assertThat(indicadores).doesNotContainKey(VALE3);
    }

    // ------------------------------------------------------- demonstrativos

    @Test
    void demonstrativosJuntamDreEBalancoPorAno() {
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/income-statement")))
            .andExpect(queryParam("symbols", "PETR4"))
            .andExpect(queryParam("period", "annual"))
            .andRespond(json("""
                {"results":[{"requestedSymbol":"PETR4","symbol":"PETR4","changed":false,"data":[
                   {"type":"yearly","endDate":"2025-12-31","totalRevenue":497549000000,"netIncome":110605000000,
                    "cleanEbitda":230016000000},
                   {"type":"yearly","endDate":"2024-12-31","totalRevenue":490829000000,"netIncome":37009000000,
                    "cleanEbitda":204234000000},
                   {"type":"yearly","endDate":"2023-12-31","totalRevenue":511994000000,"netIncome":null}]}]}
                """));
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/balance-sheet")))
            .andExpect(queryParam("symbols", "PETR4"))
            .andRespond(json("""
                {"results":[{"requestedSymbol":"PETR4","symbol":"PETR4","changed":false,"data":[
                   {"type":"yearly","endDate":"2025-12-31","cash":35608000000,"shortTermInvestments":15000001000,
                    "totalStockholderEquity":null,"shareholdersEquity":417587000000,"loansAndFinancing":67253000000,
                    "longTermLoansAndFinancing":316772000000,"debentures":0,"longTermDebentures":0,
                    "leaseFinancing":55226000000},
                   {"type":"yearly","endDate":"2024-12-31","cash":null,"shortTermInvestments":null,
                    "shareholdersEquity":367514000000,"loansAndFinancing":68783000000}]}]}
                """));

        List<DemonstrativoColetado> anos = provedor.demonstrativosAnuais(List.of(PETR4)).get(PETR4);

        // 2023 sem lucro é descartado. Dívida líquida 2025 = (67.253 + 316.772) - (35.608 + 15.000) bi;
        // o arrendamento (leaseFinancing) fica de fora. Em 2024 sem caixa informado, dívida líquida nula.
        assertThat(anos).extracting(DemonstrativoColetado::ano).containsExactly(2025, 2024);
        DemonstrativoColetado ano2025 = anos.getFirst();
        assertThat(ano2025.lucroLiquido()).isEqualByComparingTo("110605000000");
        assertThat(ano2025.patrimonioLiquido()).isEqualByComparingTo("417587000000");
        assertThat(ano2025.dividaLiquida()).isEqualByComparingTo("333416999000");
        assertThat(anos.get(1).dividaLiquida()).isNull();
    }

    @Test
    void semAcessoADreNemConsultaOBalanco() {
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/income-statement")))
            .andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> provedor.demonstrativosAnuais(List.of(PETR4)))
            .isInstanceOf(AcessoRecusadoException.class);
        servidor.verify(); // nenhuma chamada a balance-sheet
    }

    // ------------------------------------------------------------- FIIs

    @Test
    void indicadoresDeFiiComDataDoInformeSemErroDeFuso() {
        servidor.expect(requestTo(startsWith("https://brapi.test/api/v2/fii/indicators")))
            .andExpect(queryParam("symbols", "MXRF11,HGLG11"))
            .andRespond(json("""
                {"fiis":[{"symbol":"MXRF11","asOfDate":"2026-10-01 00:00:00+00","price":8.96,"navPerShare":9.163862,
                  "priceToNav":0.9777537,"dividendYield12m":0.1328125,"segmentType":"papel","mandate":null},
                 {"symbol":"HGLG11","asOfDate":"2026-10-01 00:00:00+00","navPerShare":null,"priceToNav":null}],
                 "requestedAt":"2026-11-28T03:58:29.319Z","took":5}
                """));

        Map<Ticker, IndicadoresDeFiiColetados> fiis = provedor.indicadoresDeFii(List.of(MXRF11, HGLG11));

        // HGLG11 sem VP por cota não serve para P/VP: fica de fora.
        assertThat(fiis).containsOnlyKeys(MXRF11);
        assertThat(fiis.get(MXRF11)).isEqualTo(new IndicadoresDeFiiColetados(LocalDate.of(2026, 10, 1),
            new BigDecimal("9.163862"), new BigDecimal("0.9777537"), new BigDecimal("0.1328125")));
    }

    // -------------------------------------------------------- câmbio e macro

    @Test
    void cambioConverteNumerosQueVemComoTexto() {
        servidor.expect(requestTo(startsWith("https://brapi.test/api/v2/currency")))
            .andExpect(queryParam("currency", "USD-BRL,EUR-BRL"))
            .andRespond(json("""
                {"currency":[
                  {"fromCurrency":"USD","toCurrency":"BRL","name":"Dólar Americano/Real Brasileiro","high":"5.36",
                   "low":"5.31","bidVariation":"0.01","percentageChange":"0.2","bidPrice":"5.3412","askPrice":"5.3418",
                   "updatedAtTimestamp":"1795791900","updatedAtDate":"2026-11-27 13:05:00"},
                  {"fromCurrency":"EUR","toCurrency":"BRL","bidPrice":"N/A","askPrice":"6.10",
                   "updatedAtTimestamp":"1795791900"}],
                 "requestedAt":"2026-11-27T16:10:00.000Z","took":3}
                """));

        List<CotacaoDeCambio> cotacoes = provedor.cambio(List.of("USD-BRL", "EUR-BRL"));

        // "N/A" não vira zero nem derruba a coleta: o par é ignorado.
        assertThat(cotacoes).containsExactly(new CotacaoDeCambio("USD-BRL", new BigDecimal("5.3412"),
            new BigDecimal("5.3418"), Instant.ofEpochSecond(1795791900L)));
    }

    @Test
    void macroIgnoraSerieSemDadoESerieDesconhecida() {
        servidor.expect(requestTo(startsWith("https://brapi.test/api/v2/macro/latest")))
            .andExpect(queryParam("symbols", "selic,ipca,inexistente"))
            .andRespond(json("""
                {"results":[
                  {"series":{"slug":"selic","name":"Taxa Selic","unit":"percentPerYear","frequency":"daily"},
                   "latest":{"date":"2026-11-26","value":15.0}},
                  {"series":{"slug":"ipca","unit":"percentPerMonth"},"latest":null}],
                 "errors":[{"slug":"inexistente","code":"UNKNOWN_SERIES","message":"Série desconhecida"}],
                 "requestedAt":"2026-11-27T10:30:00.000Z","took":4}
                """));

        List<ValorMacroeconomico> valores = provedor.indicadoresMacro(List.of("selic", "ipca", "inexistente"));

        assertThat(valores).containsExactly(new ValorMacroeconomico("selic", LocalDate.of(2026, 11, 26),
            new BigDecimal("15.0"), "percentPerYear"));
    }

    // --------------------------------------------------- erros e retentativa

    @Test
    void erro5xxEhRepetidoComBackoffAteDarCerto() {
        servidor.expect(times(2), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andRespond(withServerError());
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andRespond(json(cotacaoUnica("PETR4", "42.14")));

        assertThat(provedor.cotacoesAtuais(List.of(PETR4))).containsOnlyKeys(PETR4);
        assertThat(esperas).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    @Test
    void erro5xxPersistenteEsgotaAsTentativas() {
        servidor.expect(times(3), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> provedor.cotacoesAtuais(List.of(PETR4)))
            .isInstanceOf(FalhaNoProvedorException.class)
            .hasMessageContaining("503")
            .satisfies(e -> assertThat(((FalhaNoProvedorException) e).temporaria()).isTrue());
        servidor.verify();
    }

    @Test
    void erro429RespeitaRetryAfter() {
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andRespond(withTooManyRequests(7));
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andRespond(json(cotacaoUnica("PETR4", "42.14")));

        assertThat(provedor.cotacoesAtuais(List.of(PETR4))).isNotEmpty();
        assertThat(esperas).containsExactly(Duration.ofSeconds(7));
    }

    @Test
    void tokenAusenteNaoEhRepetidoEExplicaOQueFazer() {
        // Corpo real da brapi para uma rota protegida chamada sem token.
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/currency")))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":true,\"message\":\"Token de autenticação não fornecido\",\"code\":\"MISSING_TOKEN\"}"));

        assertThatThrownBy(() -> provedor.cambio(List.of("USD-BRL")))
            .isInstanceOf(AcessoRecusadoException.class)
            .hasMessageContaining("BRAPI_TOKEN")
            .hasMessageContaining("MISSING_TOKEN");
        servidor.verify();
    }

    @Test
    void erro400SugereRevisarAtivosPorRequisicao() {
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> provedor.cotacoesAtuais(List.of(PETR4, VALE3)))
            .isInstanceOf(FalhaNoProvedorException.class)
            .hasMessageContaining("BRAPI_ATIVOS_POR_REQUISICAO")
            .satisfies(e -> assertThat(((FalhaNoProvedorException) e).temporaria()).isFalse());
    }

    @Test
    void jsonEmFormatoInesperadoEhFalhaPermanente() {
        servidor.expect(once(), requestTo(startsWith("https://brapi.test/api/v2/stocks/quote")))
            .andRespond(json("{\"results\": \"isto deveria ser uma lista\"}"));

        assertThatThrownBy(() -> provedor.cotacoesAtuais(List.of(PETR4)))
            .isInstanceOf(FalhaNoProvedorException.class)
            .satisfies(e -> assertThat(((FalhaNoProvedorException) e).temporaria()).isFalse());
    }

    @Test
    void recusaAtivosPorRequisicaoForaDoQueAApiAceita() {
        assertThatThrownBy(() -> montar("t", 21)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> montar("t", 0)).isInstanceOf(IllegalArgumentException.class);
    }

    // ------------------------------------------------------------ apoio

    private static String cotacaoUnica(String ticker, String preco) {
        return """
            {"results":[{"requestedSymbol":"%s","symbol":"%s","changed":false,"data":{
               "regularMarketPrice":%s,"regularMarketTime":"2026-11-28T01:31:31.000Z"}}]}
            """.formatted(ticker, ticker, preco);
    }

    private static ResponseCreator naoEncontrado() {
        return withResourceNotFound().contentType(MediaType.APPLICATION_JSON)
            .body("{\"error\": true, \"message\": \"Não encontrado\", \"code\": \"NOT_FOUND\"}");
    }

    private static ResponseCreator json(String corpo) {
        return withSuccess(corpo, MediaType.APPLICATION_JSON);
    }
}
