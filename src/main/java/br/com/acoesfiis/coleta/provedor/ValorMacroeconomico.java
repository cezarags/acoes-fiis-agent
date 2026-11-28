package br.com.acoesfiis.coleta.provedor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Último valor de uma série macroeconômica.
 *
 * <p>A unidade vai junto porque cada série tem a sua: a Selic vem em % ao ano
 * ({@code 15.0} = 15%), o IPCA em % ao mês, o CDI em % ao dia. Somar ou comparar
 * séries sem olhar a unidade é um erro clássico.
 *
 * @param valor pode ser negativo (deflação, por exemplo)
 */
public record ValorMacroeconomico(String serie, LocalDate data, BigDecimal valor, String unidade) {

    public ValorMacroeconomico {
        Objects.requireNonNull(serie, "serie");
        Objects.requireNonNull(data, "data");
        Objects.requireNonNull(valor, "valor");
    }
}
