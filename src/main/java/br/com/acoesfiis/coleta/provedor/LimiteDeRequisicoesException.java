package br.com.acoesfiis.coleta.provedor;

import java.time.Duration;
import java.util.Optional;

/** HTTP 429: a fonte pediu para irmos mais devagar. É temporária por natureza. */
public class LimiteDeRequisicoesException extends FalhaNoProvedorException {

    private final Duration aguardar;

    public LimiteDeRequisicoesException(String mensagem, Duration aguardar) {
        super(mensagem, true);
        this.aguardar = aguardar;
    }

    /** Quanto a fonte pediu para esperar (cabeçalho {@code Retry-After}), se informou. */
    public Optional<Duration> aguardar() {
        return Optional.ofNullable(aguardar);
    }
}
