package br.com.acoesfiis.coleta.resiliencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LimitadorDeTaxaTest {

    /** Relógio que só anda quando mandamos, e espera que "anda" o relógio em vez de dormir. */
    private Instant agora = Instant.parse("2026-11-27T13:00:00Z");
    private final List<Duration> esperas = new ArrayList<>();

    private final Clock relogio = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    };

    private final Espera espera = duracao -> {
        esperas.add(duracao);
        agora = agora.plus(duracao);
    };

    @Test
    void primeiraRequisicaoPassaDireto() {
        new LimitadorDeTaxa(20, relogio, espera).aguardarVez();

        assertThat(esperas).isEmpty();
    }

    @Test
    void requisicoesSeguidasSaoEspacadas() {
        LimitadorDeTaxa limitador = new LimitadorDeTaxa(20, relogio, espera); // 1 a cada 3s

        limitador.aguardarVez();
        limitador.aguardarVez();
        limitador.aguardarVez();

        assertThat(esperas).containsExactly(Duration.ofSeconds(3), Duration.ofSeconds(3));
    }

    @Test
    void seOIntervaloJaPassouNaoEspera() {
        LimitadorDeTaxa limitador = new LimitadorDeTaxa(20, relogio, espera);

        limitador.aguardarVez();
        agora = agora.plusSeconds(10);
        limitador.aguardarVez();

        assertThat(esperas).isEmpty();
    }

    @Test
    void esperaSoOQueFalta() {
        LimitadorDeTaxa limitador = new LimitadorDeTaxa(20, relogio, espera);

        limitador.aguardarVez();
        agora = agora.plusSeconds(2);
        limitador.aguardarVez();

        assertThat(esperas).containsExactly(Duration.ofSeconds(1));
    }
}
