package br.com.acoesfiis.alerta;

import java.time.Duration;
import java.util.Optional;

/**
 * Falha ao entregar um alerta, já classificada pelo adaptador.
 *
 * <ul>
 *   <li><b>Temporária</b>: rede fora, timeout, HTTP 5xx, HTTP 429 (limite do Telegram).
 *       Tentar de novo daqui a pouco pode funcionar.</li>
 *   <li><b>Permanente</b>: token inválido, chat inexistente, senha do SMTP errada.
 *       Tentar de novo só gasta tempo e pode até bloquear a conta.</li>
 * </ul>
 *
 * <p>A mensagem desta exceção vai para o log e para a tabela {@code alerta_enviado}, por
 * isso os adaptadores nunca colocam nela a URL completa (no Telegram, o token faz parte
 * da URL) nem a senha.
 */
public class FalhaNoEnvioException extends RuntimeException {

    private final boolean temporaria;
    private final transient Duration aguardar;

    private FalhaNoEnvioException(String mensagem, boolean temporaria, Duration aguardar, Throwable causa) {
        super(mensagem, causa);
        this.temporaria = temporaria;
        this.aguardar = aguardar;
    }

    public static FalhaNoEnvioException temporaria(String mensagem) {
        return new FalhaNoEnvioException(mensagem, true, null, null);
    }

    public static FalhaNoEnvioException temporaria(String mensagem, Throwable causa) {
        return new FalhaNoEnvioException(mensagem, true, null, causa);
    }

    /** Temporária, e o serviço disse quanto esperar (ex.: {@code retry_after} do Telegram). */
    public static FalhaNoEnvioException temporariaComEspera(String mensagem, Duration aguardar) {
        return new FalhaNoEnvioException(mensagem, true, aguardar, null);
    }

    public static FalhaNoEnvioException permanente(String mensagem) {
        return new FalhaNoEnvioException(mensagem, false, null, null);
    }

    public static FalhaNoEnvioException permanente(String mensagem, Throwable causa) {
        return new FalhaNoEnvioException(mensagem, false, null, causa);
    }

    public boolean temporaria() {
        return temporaria;
    }

    public Optional<Duration> aguardar() {
        return Optional.ofNullable(aguardar);
    }
}
