package br.com.acoesfiis.qualidade;

/**
 * Resultado de um critério isolado.
 *
 * <p>A decisão de projeto mais importante do módulo está aqui: {@link #DADOS_INSUFICIENTES}
 * <b>bloqueia</b>, igual a {@link #REPROVADO}. É o princípio <i>fail-closed</i> (falhar
 * fechado): na dúvida, a porta fica trancada. Um ativo sem histórico suficiente não é
 * "aprovado por falta de provas"; ele é reprovado até termos dados para avaliá-lo.
 */
public enum Situacao {

    APROVADO(false),
    REPROVADO(true),
    /** Faltam dados para avaliar (ou estão desatualizados). Bloqueia, como REPROVADO. */
    DADOS_INSUFICIENTES(true),
    /** O critério não se aplica a este ativo (ex.: dívida/EBITDA para um banco). */
    NAO_APLICAVEL(false),
    /** Risco que o usuário precisa ver, mas que não bloqueia sozinho (ex.: estatal). */
    ALERTA(false);

    private final boolean bloqueia;

    Situacao(boolean bloqueia) {
        this.bloqueia = bloqueia;
    }

    public boolean bloqueia() {
        return bloqueia;
    }
}
