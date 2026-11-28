package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;

/**
 * Um critério do filtro de qualidade. Cada critério é uma classe (padrão
 * <b>Strategy</b>), registrada como bean do Spring.
 *
 * <p>Para criar um critério novo basta escrever uma classe nova com {@code @Component}:
 * o {@link AvaliadorDeQualidade} recebe a lista de todos os critérios por injeção e não
 * precisa mudar. É o princípio Aberto/Fechado (o "O" do SOLID): aberto para extensão,
 * fechado para modificação.
 *
 * <p>Regra de ouro para implementações: <b>nunca</b> devolver {@link Situacao#APROVADO}
 * quando faltar um dado. Use {@link #insuficiente(String)}.
 */
interface CriterioDeQualidade {

    /** Identificador estável, em MAIÚSCULAS (ex.: {@code ROE_CONSISTENTE}). */
    String codigo();

    /** O que o critério verifica, em uma frase. */
    String descricao();

    /** Se o critério vale para este tipo de ativo. Os que não valem nem aparecem no resultado. */
    boolean aplicaA(TipoAtivo tipo);

    ResultadoDoCriterio avaliar(DadosDoAtivo dados);

    default ResultadoDoCriterio aprovado(String motivo) {
        return new ResultadoDoCriterio(codigo(), descricao(), Situacao.APROVADO, motivo);
    }

    default ResultadoDoCriterio reprovado(String motivo) {
        return new ResultadoDoCriterio(codigo(), descricao(), Situacao.REPROVADO, motivo);
    }

    default ResultadoDoCriterio insuficiente(String motivo) {
        return new ResultadoDoCriterio(codigo(), descricao(), Situacao.DADOS_INSUFICIENTES, motivo);
    }

    default ResultadoDoCriterio naoAplicavel(String motivo) {
        return new ResultadoDoCriterio(codigo(), descricao(), Situacao.NAO_APLICAVEL, motivo);
    }

    default ResultadoDoCriterio alerta(String motivo) {
        return new ResultadoDoCriterio(codigo(), descricao(), Situacao.ALERTA, motivo);
    }
}
