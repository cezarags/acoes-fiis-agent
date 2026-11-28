package br.com.acoesfiis.coleta;

/**
 * O que aconteceu numa execução de um job. Vai para o log e é o que os testes verificam.
 *
 * @param gravados registros novos no banco
 * @param repetidos dados que já estavam salvos (normal: a coleta é idempotente)
 * @param rejeitados dados que a fonte mandou mas que violam regras (ex.: candle incoerente)
 * @param falhas ativos em que a chamada à fonte falhou mesmo após as retentativas
 * @param motivoDaInterrupcao preenchido se o job parou antes do fim (ex.: plano sem proventos)
 */
record ResumoDaColeta(String job, int ativos, int gravados, int repetidos, int rejeitados, int falhas,
                      String motivoDaInterrupcao) {

    static ResumoDaColeta pulado(String job, String motivo) {
        return new ResumoDaColeta(job, 0, 0, 0, 0, 0, motivo);
    }

    boolean interrompido() {
        return motivoDaInterrupcao != null;
    }

    /** Junta dois resumos (ex.: proventos de ações + proventos de FIIs) num só. */
    ResumoDaColeta somar(String nome, ResumoDaColeta outro) {
        return new ResumoDaColeta(nome, ativos + outro.ativos, gravados + outro.gravados,
            repetidos + outro.repetidos, rejeitados + outro.rejeitados, falhas + outro.falhas,
            motivoDaInterrupcao != null ? motivoDaInterrupcao : outro.motivoDaInterrupcao);
    }

    ResumoDaColeta comRepetidos(int extras) {
        return new ResumoDaColeta(job, ativos + extras, gravados, repetidos + extras, rejeitados, falhas,
            motivoDaInterrupcao);
    }
}
