package br.com.acoesfiis.coleta.provedor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * Preço de um ativo em um instante do pregão.
 *
 * @param momento quando a fonte diz que o preço foi negociado (não quando nós o lemos).
 *     A diferença importa: no plano gratuito da brapi o dado chega com cerca de 30 min de
 *     atraso, e um alerta de compra precisa saber de quando é o preço.
 */
public record CotacaoInstantanea(BigDecimal preco, Instant momento) {

    public CotacaoInstantanea {
        Objects.requireNonNull(preco, "preco");
        Objects.requireNonNull(momento, "momento");
        if (preco.signum() <= 0) {
            throw new IllegalArgumentException("Preço deve ser positivo: " + preco);
        }
    }
}
