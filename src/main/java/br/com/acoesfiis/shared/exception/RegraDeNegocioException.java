package br.com.acoesfiis.shared.exception;

/**
 * Os dados estão bem formados, mas violam uma regra do domínio, por exemplo vender
 * mais cotas do que se tem (vira HTTP 422).
 */
public class RegraDeNegocioException extends RuntimeException {

    public RegraDeNegocioException(String mensagem) {
        super(mensagem);
    }
}
