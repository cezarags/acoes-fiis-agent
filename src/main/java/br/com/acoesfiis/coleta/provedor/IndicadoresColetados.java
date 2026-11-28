package br.com.acoesfiis.coleta.provedor;

import java.math.BigDecimal;

/**
 * Indicadores fundamentalistas de um ativo, como a fonte os publica.
 *
 * <p>Todos os campos podem ser nulos: a fonte nem sempre tem todos (um banco não tem
 * EV/EBITDA, uma empresa com prejuízo não tem P/L com sentido). Nulo significa
 * "a fonte não informou", nunca zero. Trocar nulo por zero seria inventar dado: um P/L
 * zero faria a ação parecer baratíssima.
 *
 * <p>Percentuais vêm como fração, igual à fonte: {@code 0.03} é 3%.
 */
public record IndicadoresColetados(
    BigDecimal precoLucro,
    BigDecimal precoValorPatrimonial,
    BigDecimal valorPatrimonialPorAcao,
    BigDecimal lucroPorAcao,
    BigDecimal dividendYield,
    BigDecimal margemLiquida,
    BigDecimal evEbitda,
    BigDecimal valorDeMercado) {

    /** Uma resposta sem nenhum indicador não vale um registro no banco. */
    public boolean vazio() {
        return precoLucro == null && precoValorPatrimonial == null && valorPatrimonialPorAcao == null
            && lucroPorAcao == null && dividendYield == null && margemLiquida == null
            && evEbitda == null && valorDeMercado == null;
    }
}
