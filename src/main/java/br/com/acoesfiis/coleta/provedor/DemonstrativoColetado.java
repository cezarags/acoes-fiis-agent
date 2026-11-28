package br.com.acoesfiis.coleta.provedor;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Números anuais de uma empresa (DRE + balanço) que o filtro de qualidade usa.
 *
 * <p>Lucro e patrimônio são obrigatórios: sem eles não há ROE, e um demonstrativo sem
 * ROE não serve para o filtro. O adaptador descarta o ano em vez de inventar um valor.
 * Os demais podem ser nulos ("a fonte não informou").
 *
 * @param dividaLiquida dívida financeira menos caixa; negativa quando sobra caixa
 */
public record DemonstrativoColetado(int ano, BigDecimal receitaLiquida, BigDecimal lucroLiquido,
                                    BigDecimal patrimonioLiquido, BigDecimal ebitda, BigDecimal dividaLiquida) {

    public DemonstrativoColetado {
        Objects.requireNonNull(lucroLiquido, "lucroLiquido");
        Objects.requireNonNull(patrimonioLiquido, "patrimonioLiquido");
    }
}
