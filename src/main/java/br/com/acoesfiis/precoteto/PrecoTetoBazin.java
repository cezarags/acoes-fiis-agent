package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.ProventoResumo;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.ativo.TipoProvento;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Preço-teto de Décio Bazin.
 *
 * <pre>
 *   teto = dividendo médio anual por ação / yield mínimo
 * </pre>
 *
 * <p>A ideia: "só compro se o dividendo me pagar pelo menos 6% ao ano sobre o preço
 * que paguei". Se a empresa paga R$ 1,20 por ano, o maior preço que mantém 6% é
 * 1,20 / 0,06 = R$ 20,00.
 *
 * <p>Decisões:
 * <ul>
 *   <li><b>Média de N anos fechados</b> (padrão 5), e não os últimos 12 meses como no
 *       livro. Um dividendo extraordinário num ano bom inflaria o teto; a média
 *       suaviza. Ano sem provento entra como zero (conservador).</li>
 *   <li><b>Dividendos + JCP</b>, valores brutos. Amortização não entra: é devolução de
 *       capital, não rendimento.</li>
 *   <li>Arredondamento <b>para baixo</b> (centavo): na dúvida, o teto é menor.</li>
 * </ul>
 */
@Component
class PrecoTetoBazin implements MetodoDePrecoTeto {

    static final Set<TipoProvento> TIPOS_CONSIDERADOS = EnumSet.of(TipoProvento.DIVIDENDO, TipoProvento.JCP);
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final RegrasDePrecoTeto.Acoes regras;

    PrecoTetoBazin(RegrasDePrecoTeto regras) {
        this.regras = regras.acoes();
    }

    @Override
    public MetodoDeValuation metodo() {
        return MetodoDeValuation.BAZIN;
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.ACAO;
    }

    @Override
    public Estimativa estimar(InsumosDoAtivo insumos) {
        int anos = regras.anosNaMediaDeDividendos();
        int ultimoAno = insumos.hoje().getYear() - 1;
        int primeiroAno = ultimoAno - anos + 1;

        BigDecimal soma = insumos.proventos().stream()
            .filter(p -> TIPOS_CONSIDERADOS.contains(p.tipo()))
            .filter(p -> anoEntre(p.dataCom(), primeiroAno, ultimoAno))
            .map(ProventoResumo::valorPorCota)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (soma.signum() == 0) {
            return new Estimativa.NaoCalculada(metodo(),
                "Sem dividendos ou JCP com data-com entre %d e %d.".formatted(primeiroAno, ultimoAno));
        }

        // Escala alta nas contas intermediárias; arredondamos só no resultado final.
        BigDecimal media = soma.divide(BigDecimal.valueOf(anos), 8, RoundingMode.HALF_EVEN);
        BigDecimal yield = regras.yieldMinimoPercentual().divide(CEM, 8, RoundingMode.HALF_EVEN);
        BigDecimal teto = media.divide(yield, 2, RoundingMode.DOWN);

        if (teto.signum() <= 0) {
            return new Estimativa.NaoCalculada(metodo(), "Dividendo médio pequeno demais para um teto em centavos.");
        }
        return new Estimativa.Calculada(metodo(), teto,
            "Dividendos + JCP de %d a %d somam %s; média de %s por ano. Teto = %s / %s = %s.".formatted(
                primeiroAno, ultimoAno, Formato.reais(soma), Formato.reais(media), Formato.reais(media),
                Formato.percentual(regras.yieldMinimoPercentual()), Formato.reais(teto)));
    }

    private static boolean anoEntre(LocalDate data, int primeiro, int ultimo) {
        return data.getYear() >= primeiro && data.getYear() <= ultimo;
    }
}
