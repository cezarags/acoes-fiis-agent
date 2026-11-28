package br.com.acoesfiis.coleta;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;

/**
 * Sabe se a B3 está em pregão num dado instante.
 *
 * <p>Regra: dias úteis, das 10h às 18h de Brasília, exceto feriados. A lista de feriados
 * vem da configuração ({@code coleta.feriados}), porque o calendário da B3 muda todo ano
 * (e às vezes no meio do ano), e não queremos inventar datas. Feriado não cadastrado não é
 * desastre: a fonte devolve o último preço, que tem o mesmo horário da coleta anterior, e
 * a gravação o ignora como repetido.
 */
class CalendarioDoPregao {

    static final ZoneId FUSO_B3 = ZoneId.of("America/Sao_Paulo");
    private static final LocalTime ABERTURA = LocalTime.of(10, 0);
    private static final LocalTime FECHAMENTO = LocalTime.of(18, 0);

    private final Set<LocalDate> feriados;

    CalendarioDoPregao(Set<LocalDate> feriados) {
        this.feriados = Set.copyOf(feriados);
    }

    boolean diaDePregao(LocalDate dia) {
        DayOfWeek diaDaSemana = dia.getDayOfWeek();
        return diaDaSemana != DayOfWeek.SATURDAY && diaDaSemana != DayOfWeek.SUNDAY && !feriados.contains(dia);
    }

    /** Fechado nas pontas: 10h00 e 18h00 contam como pregão. */
    boolean emPregao(ZonedDateTime momento) {
        ZonedDateTime noFuso = momento.withZoneSameInstant(FUSO_B3);
        LocalTime hora = noFuso.toLocalTime();
        return diaDePregao(noFuso.toLocalDate()) && !hora.isBefore(ABERTURA) && !hora.isAfter(FECHAMENTO);
    }
}
