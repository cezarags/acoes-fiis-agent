package br.com.acoesfiis.precoteto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Números no padrão brasileiro para as memórias de cálculo (R$ 18,33 e 6,00%). */
final class Formato {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private Formato() {
    }

    static String reais(BigDecimal valor) {
        return "R$ " + numero(valor);
    }

    static String percentual(BigDecimal valor) {
        return numero(valor) + "%";
    }

    static String numero(BigDecimal valor) {
        // DecimalFormat não é thread-safe: um por chamada.
        DecimalFormat formato = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(PT_BR));
        return formato.format(valor.setScale(2, RoundingMode.HALF_EVEN));
    }
}
