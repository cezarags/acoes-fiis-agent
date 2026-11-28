package br.com.acoesfiis.qualidade;

import java.util.Objects;

/**
 * "Passaporte" de um ativo que passou no filtro de qualidade.
 *
 * <p>É a peça que garante a regra mais importante do projeto: <b>ativo reprovado nunca
 * gera alerta de compra</b>. O construtor é package-private, então só o
 * {@link FiltroDeQualidade} consegue criar um {@code AtivoAprovado}, e ele só cria
 * depois de avaliar e aprovar. O futuro módulo de preço-teto/alertas vai exigir um
 * {@code AtivoAprovado} como parâmetro, e não um ticker solto:
 *
 * <pre>{@code
 *   void avaliarOportunidade(AtivoAprovado ativo, Cotacao cotacao) { ... }
 * }</pre>
 *
 * Com isso, a regra deixa de depender de alguém "lembrar" de chamar o filtro: sem
 * passar pelo filtro, o código <b>nem compila</b>. A técnica é conhecida como
 * "tornar estados ilegais irrepresentáveis" (ou "parse, don't validate").
 *
 * <p>Por que classe e não record? Porque o construtor canônico de um record público é
 * obrigatoriamente público, e aí qualquer módulo poderia fabricar um passaporte.
 */
public final class AtivoAprovado {

    private final ResultadoDaAvaliacao avaliacao;

    AtivoAprovado(ResultadoDaAvaliacao avaliacao) {
        Objects.requireNonNull(avaliacao, "avaliacao");
        if (!avaliacao.aprovado()) {
            // Defesa em profundidade: mesmo dentro do pacote, não dá para errar.
            throw new IllegalArgumentException("O ativo %s não foi aprovado.".formatted(avaliacao.ticker()));
        }
        this.avaliacao = avaliacao;
    }

    public Long ativoId() {
        return avaliacao.ativoId();
    }

    public String ticker() {
        return avaliacao.ticker();
    }

    /** A avaliação completa, inclusive os alertas (ex.: estatal) que devem acompanhar a oportunidade. */
    public ResultadoDaAvaliacao avaliacao() {
        return avaliacao;
    }

    @Override
    public String toString() {
        return "AtivoAprovado[" + ticker() + " em " + avaliacao.dataDaAvaliacao() + "]";
    }
}
