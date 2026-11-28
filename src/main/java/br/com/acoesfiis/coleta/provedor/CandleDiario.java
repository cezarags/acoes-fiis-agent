package br.com.acoesfiis.coleta.provedor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Abertura, máxima, mínima, fechamento e volume de um pregão, como veio da fonte. */
public record CandleDiario(LocalDate dataPregao, BigDecimal abertura, BigDecimal maxima,
                           BigDecimal minima, BigDecimal fechamento, long volume) {

    public CandleDiario {
        Objects.requireNonNull(dataPregao, "dataPregao");
        Objects.requireNonNull(abertura, "abertura");
        Objects.requireNonNull(maxima, "maxima");
        Objects.requireNonNull(minima, "minima");
        Objects.requireNonNull(fechamento, "fechamento");
    }
}
