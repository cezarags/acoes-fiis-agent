package br.com.acoesfiis.coleta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.support.CronExpression;

/**
 * Testa só a configuração, com um contexto Spring mínimo ({@link ApplicationContextRunner}):
 * sobe em milissegundos, sem banco e sem a aplicação inteira.
 */
class ColetaConfigTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
        .withUserConfiguration(ColetaConfig.class)
        .withBean(ColetaService.class, () -> mock(ColetaService.class));

    @Test
    void agendamentoDesligadoPorPadrao() {
        contexto.run(ctx -> assertThat(ctx).doesNotHaveBean(ColetaAgendada.class));
    }

    @Test
    void agendamentoLigadoPorPropriedade() {
        contexto.withPropertyValues("coleta.agendamento-habilitado=true")
            .run(ctx -> assertThat(ctx).hasSingleBean(ColetaAgendada.class));
    }

    @Test
    void feriadosSaoLidosDaConfiguracao() {
        contexto.withPropertyValues("coleta.feriados=2026-12-24, 2026-12-25")
            .run(ctx -> {
                CalendarioDoPregao calendario = ctx.getBean(CalendarioDoPregao.class);
                assertThat(calendario.diaDePregao(LocalDate.of(2026, 12, 24))).isFalse();
                assertThat(calendario.diaDePregao(LocalDate.of(2026, 12, 23))).isTrue();
            });
    }

    @Test
    void feriadoVazioNaoQuebraASubida() {
        contexto.withPropertyValues("coleta.feriados=")
            .run(ctx -> assertThat(ctx).hasNotFailed());
    }

    @Test
    void cronDasCotacoesCobreDas10As18hDeDiasUteis() {
        CronExpression cron = CronExpression.parse("0 0/15 10-18 * * MON-FRI");
        ZoneId sp = ZoneId.of("America/Sao_Paulo");

        // Sexta 27/11/2026, 17h50 -> próxima execução 18h00 do mesmo dia.
        ZonedDateTime sexta = LocalDateTime.of(2026, 11, 27, 17, 50).atZone(sp);
        assertThat(cron.next(sexta)).isEqualTo(LocalDateTime.of(2026, 11, 27, 18, 0).atZone(sp));

        // Depois das 18h45 de sexta, só segunda às 10h00.
        ZonedDateTime fimDeSexta = LocalDateTime.of(2026, 11, 27, 18, 50).atZone(sp);
        assertThat(cron.next(fimDeSexta)).isEqualTo(LocalDateTime.of(2026, 11, 30, 10, 0).atZone(sp));
    }
}
