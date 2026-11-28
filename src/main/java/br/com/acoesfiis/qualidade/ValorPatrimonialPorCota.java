package br.com.acoesfiis.qualidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Visão pública do valor patrimonial (VP) por cota de um FII numa data. É o que outros
 * módulos (o preço-teto por P/VP) recebem; a entidade {@link IndicadorFii} continua
 * escondida dentro do pacote.
 */
public record ValorPatrimonialPorCota(LocalDate dataReferencia, BigDecimal valor, String fonte) {

    public ValorPatrimonialPorCota {
        Objects.requireNonNull(dataReferencia, "dataReferencia");
        Objects.requireNonNull(valor, "valor");
        Objects.requireNonNull(fonte, "fonte");
    }
}
