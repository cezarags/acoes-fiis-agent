package br.com.acoesfiis.coleta.provedor;

/**
 * Falha ao falar com um provedor de dados.
 *
 * <p>A pergunta mais importante sobre um erro de rede é: <b>tentar de novo adianta?</b>
 * <ul>
 *   <li>Temporária (timeout, HTTP 5xx, 429): sim, depois de esperar um pouco.</li>
 *   <li>Permanente (token inválido, recurso fora do plano, requisição malformada): não.
 *       Repetir só gasta cota e atrasa o resto da coleta.</li>
 * </ul>
 * Por isso a classe carrega essa informação, e a política de retentativa decide com base
 * nela, sem precisar conhecer cada código HTTP.
 */
public class FalhaNoProvedorException extends RuntimeException {

    private final boolean temporaria;

    public FalhaNoProvedorException(String mensagem, boolean temporaria, Throwable causa) {
        super(mensagem, causa);
        this.temporaria = temporaria;
    }

    public FalhaNoProvedorException(String mensagem, boolean temporaria) {
        this(mensagem, temporaria, null);
    }

    public boolean temporaria() {
        return temporaria;
    }
}
