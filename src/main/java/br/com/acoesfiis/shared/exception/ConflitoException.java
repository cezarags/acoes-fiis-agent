package br.com.acoesfiis.shared.exception;

/** A operação colide com o estado atual, por exemplo um ticker já cadastrado (vira HTTP 409). */
public class ConflitoException extends RuntimeException {

    public ConflitoException(String mensagem) {
        super(mensagem);
    }
}
