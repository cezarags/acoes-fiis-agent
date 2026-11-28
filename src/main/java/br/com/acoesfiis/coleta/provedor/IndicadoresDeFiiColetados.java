package br.com.acoesfiis.coleta.provedor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Indicadores de um FII numa data de referência (a do informe mensal à CVM).
 *
 * <p>O valor patrimonial por cota é obrigatório: é ele que alimenta o critério de P/VP
 * do filtro de qualidade e o preço-teto por P/VP. P/VP e DY vêm como a fonte calculou
 * (fração: {@code 0.13} é 13%) e servem para conferência; o sistema recalcula o P/VP com
 * a cotação mais recente.
 */
public record IndicadoresDeFiiColetados(LocalDate dataReferencia, BigDecimal valorPatrimonialPorCota,
                                        BigDecimal precoSobreValorPatrimonial, BigDecimal dividendYield12Meses) {

    public IndicadoresDeFiiColetados {
        Objects.requireNonNull(dataReferencia, "dataReferencia");
        Objects.requireNonNull(valorPatrimonialPorCota, "valorPatrimonialPorCota");
        if (valorPatrimonialPorCota.signum() <= 0) {
            throw new IllegalArgumentException("VP por cota deve ser positivo: " + valorPatrimonialPorCota);
        }
    }
}
