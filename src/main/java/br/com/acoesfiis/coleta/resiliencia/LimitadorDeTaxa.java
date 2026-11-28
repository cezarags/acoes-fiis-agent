package br.com.acoesfiis.coleta.resiliencia;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Garante um intervalo mínimo entre requisições a uma fonte (<i>rate limiting</i> do
 * lado do cliente).
 *
 * <p>Por que limitar do nosso lado se a fonte já devolve 429? Porque o 429 é a fonte
 * reclamando <b>depois</b> que passamos do limite: a requisição foi gasta, e abusar
 * pode bloquear o token. Respeitar o limite antes é mais barato e mais educado.
 *
 * <p>Usamos a forma mais simples: espaçamento fixo ({@code 60s / requisicoesPorMinuto}).
 * Um <i>token bucket</i> permitiria rajadas curtas, mas a brapi gratuita aceita uma
 * requisição por vez, então rajadas não ajudam aqui.
 *
 * <p>{@code synchronized}: se dois jobs rodarem ao mesmo tempo, eles entram em fila
 * em vez de dispararem juntos. A espera acontece dentro do lock de propósito.
 */
public class LimitadorDeTaxa {

    private final Duration intervaloMinimo;
    private final Clock relogio;
    private final Espera espera;
    private Instant proximaLiberada = Instant.MIN;

    public LimitadorDeTaxa(int requisicoesPorMinuto, Clock relogio, Espera espera) {
        if (requisicoesPorMinuto < 1) {
            throw new IllegalArgumentException("requisicoesPorMinuto deve ser ao menos 1.");
        }
        this.intervaloMinimo = Duration.ofMinutes(1).dividedBy(requisicoesPorMinuto);
        this.relogio = Objects.requireNonNull(relogio);
        this.espera = Objects.requireNonNull(espera);
    }

    /** Bloqueia até ser permitido fazer a próxima requisição. */
    public synchronized void aguardarVez() {
        Instant agora = relogio.instant();
        if (agora.isBefore(proximaLiberada)) {
            espera.esperar(Duration.between(agora, proximaLiberada));
            agora = proximaLiberada;
        }
        proximaLiberada = agora.plus(intervaloMinimo);
    }
}
