package br.com.acoesfiis.qualidade;

/**
 * Setor da empresa, do ponto de vista da análise de qualidade.
 *
 * <p>Só existem dois valores porque, por enquanto, só uma diferença muda os critérios:
 * banco não tem EBITDA nem "dívida líquida" no sentido usual (dinheiro emprestado é a
 * matéria-prima do negócio). Para bancos, medimos a solidez pelo Índice de Basileia.
 * Se seguradoras ou holdings precisarem de regras próprias, entram aqui.
 */
public enum Setor {
    EMPRESA_NAO_FINANCEIRA,
    BANCO
}
