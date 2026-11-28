package br.com.acoesfiis.coleta;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CalendarioDoPregaoTest {

    private final CalendarioDoPregao calendario = new CalendarioDoPregao(Set.of(LocalDate.of(2026, 12, 25)));

    /** 27/11/2026 é sexta, 28/11 sábado, 25/12 sexta (Natal, cadastrado como feriado). */
    @ParameterizedTest(name = "{0} em Brasília -> pregão? {1}")
    @CsvSource({
        "2026-11-27T09:59, false",
        "2026-11-27T10:00, true",
        "2026-11-27T14:30, true",
        "2026-11-27T18:00, true",
        "2026-11-27T18:01, false",
        "2026-11-28T12:00, false",
        "2026-12-25T12:00, false",
    })
    void respeitaHorarioDiasUteisEFeriados(String horaLocal, boolean esperado) {
        ZonedDateTime momento = java.time.LocalDateTime.parse(horaLocal).atZone(ZoneId.of("America/Sao_Paulo"));

        assertThat(calendario.emPregao(momento)).isEqualTo(esperado);
    }

    @ParameterizedTest
    @CsvSource({
        // 13:00 UTC = 10:00 em Brasília (UTC-3, sem horário de verão desde 2019).
        "2026-11-27T13:00:00Z, true",
        "2026-11-27T12:59:00Z, false",
        // 22:00 UTC de sexta = 19:00 em Brasília: já fechou.
        "2026-11-27T22:00:00Z, false",
    })
    void convertePrimeiroParaOFusoDaB3(String instanteUtc, boolean esperado) {
        ZonedDateTime emUtc = ZonedDateTime.parse(instanteUtc);

        assertThat(calendario.emPregao(emUtc)).isEqualTo(esperado);
    }
}
