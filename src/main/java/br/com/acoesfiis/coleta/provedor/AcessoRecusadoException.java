package br.com.acoesfiis.coleta.provedor;

/**
 * A fonte recusou nosso acesso: token inválido (HTTP 401) ou plano que não inclui o dado
 * (HTTP 403; na brapi, o plano gratuito não inclui proventos, balanços, câmbio nem macro).
 *
 * <p>É permanente e vale para <b>todos</b> os ativos: se o plano não tem proventos para
 * PETR4, também não tem para VALE3. Por isso a coleta interrompe o job inteiro ao
 * recebê-la, em vez de gastar uma requisição por ativo só para ouvir o mesmo "não".
 */
public class AcessoRecusadoException extends FalhaNoProvedorException {

    public AcessoRecusadoException(String mensagem) {
        super(mensagem, false);
    }
}
