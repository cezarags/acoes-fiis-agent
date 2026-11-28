package br.com.acoesfiis.qualidade;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Formata números para as mensagens explicativas, no padrão brasileiro (12,50%). */
final class Formato {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private Formato() {
    }

    static String percentual(BigDecimal valor) {
        return numero(valor) + "%";
    }

    static String numero(BigDecimal valor) {
        // DecimalFormat não é thread-safe; criar um por chamada é barato e evita bugs
        // de concorrência quando duas avaliações rodam ao mesmo tempo.
        DecimalFormat formato = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(PT_BR));
        return formato.format(valor.setScale(2, RoundingMode.HALF_EVEN));
    }
}
