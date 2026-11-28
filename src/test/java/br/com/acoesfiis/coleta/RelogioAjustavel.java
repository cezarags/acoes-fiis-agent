package br.com.acoesfiis.coleta;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/** Relógio que o teste acerta para o instante que quiser ("são 14h de uma sexta"). */
class RelogioAjustavel extends Clock {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private volatile Instant agora = Instant.parse("2026-11-27T17:00:00Z");

    void ajustar(Instant instante) {
        this.agora = instante;
    }

    @Override
    public ZoneId getZone() {
        return FUSO;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(agora, zone);
    }

    @Override
    public Instant instant() {
        return agora;
    }
}
