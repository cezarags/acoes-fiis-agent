package br.com.acoesfiis.coleta.provedor.brapi;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.List;

/**
 * Formato do JSON da brapi (API v2), só com os campos que usamos.
 *
 * <p>Estes records são a <b>camada anticorrupção</b>: os nomes em inglês e as
 * esquisitices da fonte ficam presos aqui dentro. Nada fora do pacote {@code brapi}
 * conhece estes tipos; o adaptador os traduz para os records da porta.
 *
 * <p>{@code ignoreUnknown}: a brapi devolve dezenas de campos e pode acrescentar outros
 * amanhã. Um campo novo não deve derrubar nossa coleta.
 *
 * <p>Números em {@link BigDecimal}, nunca {@code double}: o Jackson converte o texto
 * "41.18" direto para BigDecimal sem passar por ponto flutuante binário.
 */
final class RespostasBrapi {

    private RespostasBrapi() {
    }

    // --------------------------------------------------- /api/v2/stocks/quote
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Cotacao(List<Resultado<DadosCotacao>> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DadosCotacao(BigDecimal regularMarketPrice, String regularMarketTime) {
    }

    // ---------------------------------------------- /api/v2/stocks/historical
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Historico(List<Resultado<DadosHistorico>> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DadosHistorico(List<Candle> historicalDataPrice) {
    }

    /** {@code date} em segundos desde 1970 (epoch), em UTC. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Candle(Long date, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close, Long volume) {
    }

    // ----------------------------------------------- /api/v2/stocks/dividends
    @JsonIgnoreProperties(ignoreUnknown = true)
    record DividendosAcao(List<Resultado<DadosDividendosAcao>> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DadosDividendosAcao(List<Dividendo> cashDividends) {
    }

    // -------------------------------------------------- /api/v2/fii/dividends
    @JsonIgnoreProperties(ignoreUnknown = true)
    record DividendosFii(List<Dividendo> dividends) {
    }

    /**
     * Um provento. {@code lastDatePrior} é a data-com (último dia para comprar com direito).
     * {@code rawRate} é o valor efetivamente pago; {@code rate} é ajustado por eventos
     * posteriores (desdobramentos), útil para calcular yield histórico.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Dividendo(String label, BigDecimal rate, BigDecimal rawRate, String lastDatePrior, String paymentDate) {
    }

    // ---------------------------------------------- /api/v2/stocks/statistics
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Estatisticas(List<Resultado<DadosEstatisticas>> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DadosEstatisticas(BigDecimal trailingPE, BigDecimal priceToBook, BigDecimal bookValue,
                             BigDecimal earningsPerShare, BigDecimal dividendYield, BigDecimal profitMargins,
                             BigDecimal enterpriseToEbitda, BigDecimal marketCap) {
    }

    // ------------------------------------------------------------ comum
    /** Envelope de cada ativo pedido: {@code {"symbol": "PETR4", "data": {...}}}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Resultado<T>(String symbol, T data) {
    }
}
