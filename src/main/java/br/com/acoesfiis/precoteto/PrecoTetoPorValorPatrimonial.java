package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.qualidade.ValorPatrimonialPorCota;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/**
 * Preço-teto de FII pelo P/VP.
 *
 * <pre>
 *   teto = valor patrimonial por cota x P/VP máximo
 * </pre>
 *
 * <p>Um FII de tijolo é, no fundo, uma cesta de imóveis avaliados (o VP). Com P/VP
 * máximo 1,00, aceitamos pagar no máximo o valor dos imóveis: cota a R$ 95 com VP de
 * R$ 100 é comprar R$ 100 de imóveis por R$ 95.
 *
 * <p>Limitação que você precisa conhecer: o VP vem de laudos de avaliação, que podem
 * estar otimistas ou velhos. Por isso exigimos um relatório recente e, antes disso, o
 * filtro de qualidade já barrou P/VP fora da faixa (sinal de laudo estranho ou de
 * problema no fundo).
 */
@Component
class PrecoTetoPorValorPatrimonial implements MetodoDePrecoTeto {

    private final RegrasDePrecoTeto.Fiis regras;

    PrecoTetoPorValorPatrimonial(RegrasDePrecoTeto regras) {
        this.regras = regras.fiis();
    }

    @Override
    public MetodoDeValuation metodo() {
        return MetodoDeValuation.PRECO_SOBRE_VALOR_PATRIMONIAL;
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.FII;
    }

    @Override
    public Estimativa estimar(InsumosDoAtivo insumos) {
        if (insumos.valorPatrimonial().isEmpty()) {
            return new Estimativa.NaoCalculada(metodo(), "Valor patrimonial por cota não cadastrado.");
        }
        ValorPatrimonialPorCota vp = insumos.valorPatrimonial().get();
        long idade = ChronoUnit.DAYS.between(vp.dataReferencia(), insumos.hoje());
        if (idade > regras.idadeMaximaDoValorPatrimonialEmDias()) {
            return new Estimativa.NaoCalculada(metodo(), "O valor patrimonial é de %s (%d dias atrás; máximo %d)."
                .formatted(vp.dataReferencia(), idade, regras.idadeMaximaDoValorPatrimonialEmDias()));
        }
        BigDecimal teto = vp.valor().multiply(regras.precoSobreValorPatrimonialMaximo()).setScale(2, RoundingMode.DOWN);
        if (teto.signum() <= 0) {
            return new Estimativa.NaoCalculada(metodo(), "Teto menor que um centavo.");
        }
        return new Estimativa.Calculada(metodo(), teto, "VP por cota %s (de %s) x P/VP máximo %s = %s.".formatted(
            Formato.reais(vp.valor()), vp.dataReferencia(), Formato.numero(regras.precoSobreValorPatrimonialMaximo()),
            Formato.reais(teto)));
    }
}
