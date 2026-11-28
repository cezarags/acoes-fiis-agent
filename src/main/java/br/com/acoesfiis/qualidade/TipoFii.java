package br.com.acoesfiis.qualidade;

/**
 * Natureza da carteira de um FII. Define quais critérios fazem sentido: vacância, por
 * exemplo, só existe para quem tem imóveis.
 */
public enum TipoFii {
    /** Imóveis físicos (galpões, lajes, shoppings). */
    TIJOLO,
    /** Títulos de dívida imobiliária (CRI, LCI). */
    PAPEL,
    /** Mistura de imóveis e papéis. */
    HIBRIDO,
    /** Fundo que compra cotas de outros FIIs. */
    FUNDO_DE_FUNDOS;

    boolean temImoveisFisicos() {
        return this == TIJOLO || this == HIBRIDO;
    }
}
