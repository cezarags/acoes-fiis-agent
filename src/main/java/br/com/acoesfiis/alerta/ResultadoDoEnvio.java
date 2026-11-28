package br.com.acoesfiis.alerta;

/**
 * Como terminou a entrega por um canal, depois de todas as tentativas.
 *
 * @param erro motivo da última falha; nulo quando {@code sucesso}
 */
record ResultadoDoEnvio(boolean sucesso, int tentativas, String erro) {

    static ResultadoDoEnvio sucesso(int tentativas) {
        return new ResultadoDoEnvio(true, tentativas, null);
    }

    static ResultadoDoEnvio falha(int tentativas, String erro) {
        return new ResultadoDoEnvio(false, tentativas, erro);
    }
}
