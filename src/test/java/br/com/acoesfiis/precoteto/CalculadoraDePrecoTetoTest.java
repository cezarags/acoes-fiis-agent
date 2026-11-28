package br.com.acoesfiis.precoteto;

import static br.com.acoesfiis.precoteto.Cenarios.HOJE;
import static br.com.acoesfiis.precoteto.Cenarios.acao;
import static br.com.acoesfiis.precoteto.Cenarios.dividendo;
import static br.com.acoesfiis.precoteto.Cenarios.fii;
import static br.com.acoesfiis.precoteto.Cenarios.lpaVpa;
import static br.com.acoesfiis.precoteto.Cenarios.regrasPadrao;
import static br.com.acoesfiis.precoteto.Cenarios.vp;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.acoesfiis.ativo.ProventoResumo;
import br.com.acoesfiis.ativo.TipoAtivo;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CalculadoraDePrecoTetoTest {

    /** Dividendo de 1,20 por ano: Bazin = 20,00. */
    private static final List<ProventoResumo> DIVIDENDOS = List.of(dividendo("1.20", 2021), dividendo("1.20", 2022),
        dividendo("1.20", 2023), dividendo("1.20", 2024), dividendo("1.20", 2025));

    private final RegrasDePrecoTeto regras = regrasPadrao();
    private final CalculadoraDePrecoTeto calculadora = new CalculadoraDePrecoTeto(List.of(
        new PrecoTetoBazin(regras), new PrecoJustoGraham(regras), new PrecoTetoPorValorPatrimonial(regras)));

    @Test
    void oMenorTetoVence() {
        // Bazin 20,00 x Graham 21,21 (LPA 2, VPA 10): adota 20,00 pelo Bazin.
        PrecoTetoCalculado calculo = calculadora.calcular(
            acao(DIVIDENDOS, Optional.of(lpaVpa("2.00", "10.00", HOJE))));

        assertThat(calculo.estimativas()).hasSize(2);
        assertThat(calculo.adotada()).hasValueSatisfying(a -> {
            assertThat(a.metodo()).isEqualTo(MetodoDeValuation.BAZIN);
            assertThat(a.valor()).isEqualByComparingTo("20.00");
        });
        assertThat(calculo.estimativa(MetodoDeValuation.GRAHAM))
            .hasValueSatisfying(g -> assertThat(g.valor()).isEqualByComparingTo("21.21"));
    }

    @Test
    void quandoOGrahamEhMenorEleVence() {
        // Graham com LPA 1 e VPA 10 = 15,00 < Bazin 20,00.
        PrecoTetoCalculado calculo = calculadora.calcular(
            acao(DIVIDENDOS, Optional.of(lpaVpa("1.00", "10.00", HOJE))));

        assertThat(calculo.adotada()).hasValueSatisfying(a -> {
            assertThat(a.metodo()).isEqualTo(MetodoDeValuation.GRAHAM);
            assertThat(a.valor()).isEqualByComparingTo("15.00");
        });
    }

    @Test
    void semGrahamUsaSoOBazin() {
        PrecoTetoCalculado calculo = calculadora.calcular(acao(DIVIDENDOS, Optional.empty()));

        assertThat(calculo.adotada()).hasValueSatisfying(a -> assertThat(a.metodo()).isEqualTo(MetodoDeValuation.BAZIN));
        assertThat(calculo.memoria()).contains("BAZIN:", "GRAHAM: LPA e VPA não disponíveis");
    }

    @Test
    void semNenhumMetodoNaoHaTeto() {
        PrecoTetoCalculado calculo = calculadora.calcular(acao(List.of(), Optional.empty()));

        assertThat(calculo.adotada()).isEmpty();
    }

    @Test
    void fiiUsaSoOPvp() {
        PrecoTetoCalculado calculo = calculadora.calcular(fii(Optional.of(vp("100.00", HOJE))));

        assertThat(calculo.estimativas()).extracting(Estimativa::metodo)
            .containsExactly(MetodoDeValuation.PRECO_SOBRE_VALOR_PATRIMONIAL);
        assertThat(calculo.adotada()).hasValueSatisfying(a -> assertThat(a.valor()).isEqualByComparingTo("100.00"));
    }

    @Test
    void erroNumMetodoNaoViraTetoENemDerrubaOsOutros() {
        MetodoDePrecoTeto quebrado = new MetodoDePrecoTeto() {
            @Override
            public MetodoDeValuation metodo() {
                return MetodoDeValuation.GRAHAM;
            }

            @Override
            public boolean aplicaA(TipoAtivo tipo) {
                return true;
            }

            @Override
            public Estimativa estimar(InsumosDoAtivo insumos) {
                throw new ArithmeticException("bug");
            }
        };
        CalculadoraDePrecoTeto comBug = new CalculadoraDePrecoTeto(List.of(new PrecoTetoBazin(regras), quebrado));

        PrecoTetoCalculado calculo = comBug.calcular(acao(DIVIDENDOS, Optional.empty()));

        assertThat(calculo.estimativas()).hasSize(2);
        assertThat(calculo.estimativas().get(1)).isInstanceOf(Estimativa.NaoCalculada.class);
        assertThat(calculo.adotada()).hasValueSatisfying(a -> assertThat(a.metodo()).isEqualTo(MetodoDeValuation.BAZIN));
    }
}
