package br.com.acoesfiis.precoteto;

/** Os métodos de preço-teto implementados. Gravado pelo nome no banco. */
public enum MetodoDeValuation {
    /** Décio Bazin: dividendo médio / yield mínimo. Para ações pagadoras de dividendos. */
    BAZIN,
    /** Benjamin Graham: raiz de (22,5 x LPA x VPA). Preço justo para empresas lucrativas. */
    GRAHAM,
    /** FIIs: valor patrimonial por cota x P/VP máximo aceito. */
    PRECO_SOBRE_VALOR_PATRIMONIAL
}
