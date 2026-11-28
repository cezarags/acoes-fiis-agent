package br.com.acoesfiis.coleta.provedor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * Cotação de um par de moedas (PTAX do Banco Central, quando o par é coberto).
 *
 * @param par    {@code ORIGEM-DESTINO}, como {@code USD-BRL}
 * @param compra preço de compra (bid)
 * @param venda  preço de venda (ask)
 */
public record CotacaoDeCambio(String par, BigDecimal compra, BigDecimal venda, Instant momento) {

    public CotacaoDeCambio {
        Objects.requireNonNull(par, "par");
        Objects.requireNonNull(compra, "compra");
        Objects.requireNonNull(venda, "venda");
        Objects.requireNonNull(momento, "momento");
        if (compra.signum() <= 0 || venda.signum() <= 0) {
            throw new IllegalArgumentException("Cotação de câmbio deve ser positiva: " + par);
        }
    }
}
