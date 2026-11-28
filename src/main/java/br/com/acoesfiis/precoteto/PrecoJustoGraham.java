package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.coleta.LeituraDeMercado.IndicadoresPorAcao;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/**
 * Preço justo de Benjamin Graham.
 *
 * <pre>
 *   preço justo = raiz quadrada de (22,5 x LPA x VPA)
 * </pre>
 *
 * <p>De onde vem o 22,5? Graham aceitava pagar no máximo 15 vezes o lucro (P/L 15) e
 * 1,5 vez o patrimônio (P/VP 1,5). Como 15 x 1,5 = 22,5, a fórmula acha o preço que
 * respeita os dois limites "em média": se P/L x P/VP ≤ 22,5, então P² ≤ 22,5 x LPA x VPA.
 *
 * <p>Não se aplica (e dizemos por quê) quando:
 * <ul>
 *   <li>LPA ≤ 0: com prejuízo, a raiz seria de um número negativo, e "valor justo de uma
 *       empresa que dá prejuízo" não é o que a fórmula mede;</li>
 *   <li>VPA ≤ 0: patrimônio negativo;</li>
 *   <li>os indicadores estão velhos (fail-closed, como no filtro de qualidade).</li>
 * </ul>
 */
@Component
class PrecoJustoGraham implements MetodoDePrecoTeto {

    /** 10 dígitos significativos bastam: arredondamos para centavos no fim. */
    private static final MathContext PRECISAO = new MathContext(10, RoundingMode.HALF_EVEN);

    private final RegrasDePrecoTeto.Acoes regras;

    PrecoJustoGraham(RegrasDePrecoTeto regras) {
        this.regras = regras.acoes();
    }

    @Override
    public MetodoDeValuation metodo() {
        return MetodoDeValuation.GRAHAM;
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.ACAO;
    }

    @Override
    public Estimativa estimar(InsumosDoAtivo insumos) {
        if (insumos.fundamentos().isEmpty()) {
            return new Estimativa.NaoCalculada(metodo(), "LPA e VPA não disponíveis (indicadores não coletados).");
        }
        IndicadoresPorAcao f = insumos.fundamentos().get();
        if (f.lucroPorAcao() == null || f.valorPatrimonialPorAcao() == null) {
            return new Estimativa.NaoCalculada(metodo(),
                "A fonte %s não informou LPA e VPA em %s.".formatted(f.fonte(), f.dataReferencia()));
        }
        long idade = ChronoUnit.DAYS.between(f.dataReferencia(), insumos.hoje());
        if (idade > regras.idadeMaximaDosIndicadoresEmDias()) {
            return new Estimativa.NaoCalculada(metodo(), "LPA e VPA são de %s (%d dias atrás; máximo %d)."
                .formatted(f.dataReferencia(), idade, regras.idadeMaximaDosIndicadoresEmDias()));
        }
        if (f.lucroPorAcao().signum() <= 0) {
            return new Estimativa.NaoCalculada(metodo(),
                "LPA de %s: sem lucro, a fórmula de Graham não se aplica.".formatted(Formato.reais(f.lucroPorAcao())));
        }
        if (f.valorPatrimonialPorAcao().signum() <= 0) {
            return new Estimativa.NaoCalculada(metodo(), "VPA de %s: patrimônio negativo, Graham não se aplica."
                .formatted(Formato.reais(f.valorPatrimonialPorAcao())));
        }

        BigDecimal produto = regras.multiplicadorDeGraham().multiply(f.lucroPorAcao()).multiply(f.valorPatrimonialPorAcao());
        BigDecimal precoJusto = produto.sqrt(PRECISAO).setScale(2, RoundingMode.DOWN);
        if (precoJusto.signum() <= 0) {
            return new Estimativa.NaoCalculada(metodo(), "Preço justo menor que um centavo.");
        }
        return new Estimativa.Calculada(metodo(), precoJusto,
            "Raiz de (%s x LPA %s x VPA %s) = raiz de %s = %s (dados de %s, fonte %s).".formatted(
                Formato.numero(regras.multiplicadorDeGraham()), Formato.reais(f.lucroPorAcao()),
                Formato.reais(f.valorPatrimonialPorAcao()), Formato.numero(produto), Formato.reais(precoJusto),
                f.dataReferencia(), f.fonte()));
    }
}
