package br.com.acoesfiis.qualidade;

import java.util.Objects;

/**
 * O veredito de um critério, com o motivo em linguagem humana.
 *
 * <p>O {@code motivo} é o que torna o filtro <b>explicável</b>: em vez de "reprovado",
 * o usuário lê "ROE abaixo de 12% em 2 de 5 anos (2022: 8,10%; 2023: 9,40%)".
 *
 * @param codigo    identificador estável do critério (ex.: {@code ROE_CONSISTENTE}),
 *                  bom para o frontend e para testes; não muda se o texto mudar
 * @param descricao o que o critério verifica, em uma frase
 * @param situacao  o veredito
 * @param motivo    por que chegou a esse veredito, com os números usados
 */
public record ResultadoDoCriterio(String codigo, String descricao, Situacao situacao, String motivo) {

    public ResultadoDoCriterio {
        Objects.requireNonNull(codigo, "codigo");
        Objects.requireNonNull(descricao, "descricao");
        Objects.requireNonNull(situacao, "situacao");
        Objects.requireNonNull(motivo, "motivo");
    }
}
