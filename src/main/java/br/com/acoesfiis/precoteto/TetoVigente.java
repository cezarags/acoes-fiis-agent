package br.com.acoesfiis.precoteto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** O último preço-teto gravado pelo job diário, que a verificação de oportunidades usa. */
record TetoVigente(BigDecimal valor, MetodoDeValuation metodo, LocalDate dataCalculo) {

    TetoVigente {
        Objects.requireNonNull(valor, "valor");
        Objects.requireNonNull(metodo, "metodo");
        Objects.requireNonNull(dataCalculo, "dataCalculo");
    }
}
