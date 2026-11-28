package br.com.acoesfiis.shared.exception;

/**
 * Um valor não respeita o formato exigido, por exemplo um ticker "PETR" sem número
 * (vira HTTP 400).
 *
 * <p>Usamos uma exceção própria em vez de {@link IllegalArgumentException} porque o
 * próprio Spring e outras bibliotecas lançam {@code IllegalArgumentException} por
 * erros internos. Se a mapeássemos para 400, um bug nosso apareceria para o cliente
 * como "requisição inválida", escondendo o problema real.
 */
public class DadoInvalidoException extends RuntimeException {

    public DadoInvalidoException(String mensagem) {
        super(mensagem);
    }
}
