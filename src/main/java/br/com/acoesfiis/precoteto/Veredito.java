package br.com.acoesfiis.precoteto;

/** Resultado da comparação entre cotação e preço-teto. Só o primeiro gera sinal de compra. */
public enum Veredito {
    /** Preço abaixo do teto com pelo menos a margem mínima. */
    OPORTUNIDADE,
    /** Abaixo do teto, mas com folga menor que a margem mínima. */
    MARGEM_INSUFICIENTE,
    /** Preço igual ou acima do teto. */
    ACIMA_DO_TETO,
    /** Não há teto calculado recente (fail-closed: sem teto, sem sinal). */
    SEM_PRECO_TETO,
    /** Não há cotação recente (fail-closed: sem preço, sem sinal). */
    SEM_COTACAO
}
