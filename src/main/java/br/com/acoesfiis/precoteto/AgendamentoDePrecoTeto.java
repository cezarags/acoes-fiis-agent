package br.com.acoesfiis.precoteto;

import org.springframework.scheduling.annotation.Scheduled;

/**
 * Os horários das rotinas (fuso da B3). Só existe como bean quando
 * {@code preco-teto.agendamento.habilitado=true} (ver {@link PrecoTetoConfig}).
 *
 * <ul>
 *   <li><b>Recálculo, 20h de segunda a sexta:</b> depois do pregão (até 18h) e da coleta
 *       dos fechamentos (19h). Fora do pregão, o teto fica estável durante o dia.</li>
 *   <li><b>Verificação, a cada 15 min das 10h05 às 18h50:</b> cinco minutos depois de cada
 *       coleta intradiária (que roda em 0, 15, 30 e 45), para pegar o preço recém-chegado.</li>
 * </ul>
 *
 * <p>Atenção para quando houver mais de uma instância da aplicação: cada uma rodaria o
 * job. Aqui isso é inofensivo (as gravações são idempotentes), mas o caminho padrão é um
 * lock distribuído como o ShedLock.
 */
class AgendamentoDePrecoTeto {

    private static final String FUSO = "America/Sao_Paulo";

    private final RotinasDePrecoTeto rotinas;

    AgendamentoDePrecoTeto(RotinasDePrecoTeto rotinas) {
        this.rotinas = rotinas;
    }

    @Scheduled(cron = "${preco-teto.agendamento.recalculo-cron}", zone = FUSO)
    void recalcularPrecosTeto() {
        rotinas.recalcularPrecosTeto();
    }

    @Scheduled(cron = "${preco-teto.agendamento.verificacao-cron}", zone = FUSO)
    void verificarOportunidades() {
        rotinas.verificarOportunidades();
    }
}
