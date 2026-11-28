package br.com.acoesfiis.precoteto;

/**
 * O que uma execução das rotinas fez, para o log e para a resposta da API.
 *
 * @param aprovados quantos ativos passaram no filtro de qualidade (os únicos processados)
 * @param sucessos  quantos foram processados sem erro
 * @param falhas    quantos deram erro (o log tem o detalhe); os outros seguiram
 */
record ResumoDaRotina(String rotina, int aprovados, int sucessos, int falhas) {
}
