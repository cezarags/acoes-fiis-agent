package br.com.acoesfiis.ativo;

/**
 * Tipos de provento. A diferença importa para impostos e para cálculos de renda:
 * dividendos de ações são isentos de IR para pessoa física (regra vigente em 2026),
 * JCP tem IR retido na fonte, e amortização de FII devolve capital, não é renda.
 */
public enum TipoProvento {
    DIVIDENDO,
    JCP,
    RENDIMENTO,
    AMORTIZACAO
}
