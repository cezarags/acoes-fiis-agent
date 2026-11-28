package br.com.acoesfiis.coleta.provedor.brapi;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.List;

/**
 * Formato do JSON da brapi (API v2), só com os campos que usamos. Conferido contra
 * {@code https://brapi.dev/openapi.json} e contra respostas reais (sandbox, 28/11/2026).
 *
 * <p>Estes records são a <b>camada anticorrupção</b>: os nomes em inglês e as
 * esquisitices da fonte ficam presos aqui dentro. Nada fora do pacote {@code brapi}
 * conhece estes tipos; o adaptador os traduz para os records da porta.
 *
 * <p>{@code ignoreUnknown}: a brapi devolve dezenas de campos e pode acrescentar outros
 * amanhã. Um campo novo não deve derrubar nossa coleta.
 *
 * <p>Números em {@link BigDecimal}, nunca {@code double}: o Jackson converte o texto
 * "41.18" direto para BigDecimal sem passar por ponto flutuante binário. Todo campo pode
 * vir {@code null}, e por isso usamos tipos-objeto ({@code Long}, não {@code long}).
 *
 * <p>Repare que a brapi tem <b>dois formatos de envelope</b>:
 * <ul>
 *   <li>rotas de ações: {@code {"results": [{"requestedSymbol", "symbol", "data": {...}}]}};</li>
 *   <li>rotas de FII: {@code {"fiis": [...]}} ou {@code {"dividends": [...]}}, uma lista
 *       plana em que cada item traz o próprio {@code symbol}.</li>
 * </ul>
 */
final class RespostasBrapi {

    private RespostasBrapi() {
    }

    // ------------------------------------------------------------ comum

    /** Envelope das rotas de ações. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope<T>(List<Resultado<T>> results) {
    }

    /**
     * Um ativo pedido. {@code requestedSymbol} é o que pedimos; {@code symbol} é o ticker
     * atual. Se a empresa trocou de ticker, a brapi resolve e marca {@code changed}.
     * Indexamos pelo que pedimos, porque é esse o ticker cadastrado no nosso banco.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Resultado<T>(String requestedSymbol, String symbol, Boolean changed, T data) {

        String tickerPedido() {
            return requestedSymbol != null ? requestedSymbol : symbol;
        }
    }

    /** Corpo de erro: {@code {"error": true, "message": "...", "code": "MISSING_TOKEN"}}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Erro(Boolean error, String message, String code) {
    }

    // --------------------------------------------------- /api/v2/stocks/quote
    @JsonIgnoreProperties(ignoreUnknown = true)
    record DadosCotacao(BigDecimal regularMarketPrice, String regularMarketTime) {
    }

    // ---------------------------------------------- /api/v2/stocks/historical
    @JsonIgnoreProperties(ignoreUnknown = true)
    record DadosHistorico(List<Candle> historicalDataPrice) {
    }

    /** {@code date} em segundos desde 1970 (epoch), em UTC. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Candle(Long date, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close, Long volume) {
    }

    // ----------------------------------------------- /api/v2/stocks/dividends
    @JsonIgnoreProperties(ignoreUnknown = true)
    record DadosDividendosAcao(List<Dividendo> cashDividends) {
    }

    // -------------------------------------------------- /api/v2/fii/dividends
    @JsonIgnoreProperties(ignoreUnknown = true)
    record DividendosFii(List<Dividendo> dividends) {
    }

    /**
     * Um provento. {@code lastDatePrior} é a data-com (último dia para comprar com direito).
     * {@code rawRate} é o valor efetivamente pago (só nos FIIs); {@code rate} é ajustado por
     * eventos posteriores (desdobramentos). {@code symbol} só vem na rota de FIIs.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Dividendo(String symbol, String label, BigDecimal rate, BigDecimal rawRate, String lastDatePrior,
                     String paymentDate) {
    }

    // ---------------------------------------------- /api/v2/stocks/statistics
    @JsonIgnoreProperties(ignoreUnknown = true)
    record DadosEstatisticas(BigDecimal trailingPE, BigDecimal priceToBook, BigDecimal bookValue,
                             BigDecimal earningsPerShare, BigDecimal dividendYield, BigDecimal profitMargins,
                             BigDecimal enterpriseToEbitda, BigDecimal marketCap) {
    }

    // ------------------------------------------ /api/v2/stocks/income-statement
    /** Um exercício da DRE. Em {@code data} vem uma lista, um item por ano. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Dre(String type, String endDate, BigDecimal totalRevenue, BigDecimal netIncome, BigDecimal cleanEbitda) {
    }

    // --------------------------------------------- /api/v2/stocks/balance-sheet
    /**
     * Um exercício do balanço. Os nomes antigos ({@code totalStockholderEquity},
     * {@code longTermDebt}) existem no JSON, mas vêm nulos para empresas brasileiras; os
     * campos preenchidos são os do padrão da CVM, como {@code shareholdersEquity}.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Balanco(String type, String endDate, BigDecimal shareholdersEquity, BigDecimal cash,
                   BigDecimal shortTermInvestments, BigDecimal loansAndFinancing,
                   BigDecimal longTermLoansAndFinancing, BigDecimal debentures, BigDecimal longTermDebentures) {
    }

    // ------------------------------------------------- /api/v2/fii/indicators
    @JsonIgnoreProperties(ignoreUnknown = true)
    record IndicadoresFii(List<DadosFii> fiis) {
    }

    /** {@code asOfDate} no formato {@code "2026-10-01 00:00:00+00"} (data do informe à CVM). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record DadosFii(String symbol, String asOfDate, BigDecimal navPerShare, BigDecimal priceToNav,
                    BigDecimal dividendYield12m) {
    }

    // ------------------------------------------------------ /api/v2/currency
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Cambio(List<DadosCambio> currency) {
    }

    /** Atenção: aqui os números vêm como <b>texto</b> ({@code "5.3412"}), e o horário em epoch. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record DadosCambio(String fromCurrency, String toCurrency, String bidPrice, String askPrice,
                       String updatedAtTimestamp) {
    }

    // -------------------------------------------------- /api/v2/macro/latest
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Macro(List<SerieMacro> results, List<ErroMacro> errors) {
    }

    /** {@code latest} é nulo quando a série ainda não tem dados. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record SerieMacro(Serie series, Observacao latest) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Serie(String slug, String unit) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Observacao(String date, BigDecimal value) {
    }

    /** Código de série desconhecido: vem aqui, sem derrubar as outras séries. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ErroMacro(String slug, String code, String message) {
    }
}
