package br.com.acoesfiis.coleta;

import org.springframework.scheduling.annotation.Scheduled;

/**
 * Os horários dos jobs. Esta classe só diz <b>quando</b>; o <b>quê</b> está no
 * {@link ColetaService}. Separar os dois permite testar a coleta chamando o serviço
 * direto, sem esperar o relógio.
 *
 * <p>Cron do Spring tem 6 campos: segundo, minuto, hora, dia do mês, mês, dia da semana.
 * O {@code zone} é essencial: servidores em nuvem rodam em UTC, e "10h" sem fuso seria
 * 7h em Brasília.
 *
 * <p>O agendador do Spring usa <b>uma única thread</b> por padrão: dois jobs nunca rodam
 * ao mesmo tempo. Aqui isso é desejável, porque a brapi gratuita aceita uma requisição
 * por vez. O custo é que um job lento atrasa o seguinte. Por isso os jobs de sábado têm
 * horários espaçados.
 *
 * <p>Atenção para o futuro: se a aplicação rodar em duas instâncias, os dois agendadores
 * disparam. Aí será preciso um lock distribuído (ex.: ShedLock, usando o próprio Postgres).
 */
class ColetaAgendada {

    private static final String FUSO = "America/Sao_Paulo";

    private final ColetaService coleta;

    ColetaAgendada(ColetaService coleta) {
        this.coleta = coleta;
    }

    /** A cada 15 min entre 10h00 e 18h00 de dias úteis (o calendário descarta feriados e 18h15+). */
    @Scheduled(cron = "${coleta.cron.cotacoes:0 0/15 10-18 * * MON-FRI}", zone = FUSO)
    void cotacoesIntradiarias() {
        coleta.coletarCotacoesIntradiarias();
    }

    /** 19h: o pregão fecha às 18h e o plano gratuito tem ~30 min de atraso. */
    @Scheduled(cron = "${coleta.cron.fechamento:0 0 19 * * MON-FRI}", zone = FUSO)
    void fechamentos() {
        coleta.coletarFechamentos();
    }

    /** 7h, antes do pregão: proventos anunciados no dia anterior já aparecem. */
    @Scheduled(cron = "${coleta.cron.proventos:0 0 7 * * *}", zone = FUSO)
    void proventos() {
        coleta.coletarProventos();
    }

    /** Sábado 8h: balanços saem trimestralmente, uma vez por semana é suficiente. */
    @Scheduled(cron = "${coleta.cron.indicadores:0 0 8 * * SAT}", zone = FUSO)
    void indicadores() {
        coleta.coletarIndicadores();
    }

    /** Sábado 8h30: o informe mensal dos FIIs sai uma vez por mês; semanal basta. */
    @Scheduled(cron = "${coleta.cron.indicadores-fii:0 30 8 * * SAT}", zone = FUSO)
    void indicadoresDeFii() {
        coleta.coletarIndicadoresDeFii();
    }

    /** Sábado 9h: DRE e balanço anuais. Mudam uma vez por ano, mas a data de divulgação varia. */
    @Scheduled(cron = "${coleta.cron.demonstrativos:0 0 9 * * SAT}", zone = FUSO)
    void demonstrativos() {
        coleta.coletarDemonstrativos();
    }

    /** 13h30 dos dias úteis: a PTAX do dia é fechada pelo Banco Central por volta das 13h. */
    @Scheduled(cron = "${coleta.cron.cambio:0 30 13 * * MON-FRI}", zone = FUSO)
    void cambio() {
        coleta.coletarCambio();
    }

    /** 7h30 todo dia: Selic e CDI são diários; IPCA sai uma vez por mês. */
    @Scheduled(cron = "${coleta.cron.macro:0 30 7 * * *}", zone = FUSO)
    void indicadoresMacro() {
        coleta.coletarIndicadoresMacro();
    }
}
