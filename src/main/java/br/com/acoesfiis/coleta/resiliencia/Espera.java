package br.com.acoesfiis.coleta.resiliencia;

import java.time.Duration;

/**
 * Abstração de "esperar um tempo".
 *
 * <p>Parece exagero envolver um {@code Thread.sleep} numa interface, mas é o que torna
 * retentativa e limitador testáveis: no teste injetamos uma espera falsa que só anota
 * quanto foi pedido. Sem isso, um teste de backoff levaria segundos de verdade.
 */
@FunctionalInterface
public interface Espera {

    void esperar(Duration duracao);

    /** Implementação real. Restaura a flag de interrupção, como manda o contrato do Java. */
    static Espera real() {
        return duracao -> {
            try {
                Thread.sleep(duracao);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Espera interrompida", e);
            }
        };
    }
}
