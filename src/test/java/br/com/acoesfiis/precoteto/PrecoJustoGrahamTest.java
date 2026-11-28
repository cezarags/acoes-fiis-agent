package br.com.acoesfiis.precoteto;

import static br.com.acoesfiis.precoteto.Cenarios.HOJE;
import static br.com.acoesfiis.precoteto.Cenarios.acao;
import static br.com.acoesfiis.precoteto.Cenarios.lpaVpa;
import static br.com.acoesfiis.precoteto.Cenarios.regrasPadrao;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PrecoJustoGrahamTest {

    private final PrecoJustoGraham graham = new PrecoJustoGraham(regrasPadrao());

    @ParameterizedTest(name = "LPA {0} e VPA {1} -> {2}")
    @CsvSource({
        // 22,5 x 2 x 10 = 450; raiz de 450 = 21,2132... -> 21,21
        "2.00, 10.00, 21.21",
        // 22,5 x 4 x 25 = 2250; raiz = 47,4341... -> 47,43
        "4.00, 25.00, 47.43",
        // 22,5 x 1 x 10 = 225; raiz exata = 15,00
        "1.00, 10.00, 15.00",
        // 22,5 x 0,50 x 8 = 90; raiz = 9,4868... -> 9,48 (para baixo, não 9,49)
        "0.50, 8.00, 9.48"
    })
    void calculaARaizDe22VirgulaCincoVezesLpaVezesVpa(String lpa, String vpa, String esperado) {
        Estimativa estimativa = graham.estimar(acao(List.of(), Optional.of(lpaVpa(lpa, vpa, HOJE.minusDays(3)))));

        assertThat(estimativa).isInstanceOfSatisfying(Estimativa.Calculada.class,
            c -> assertThat(c.valor()).isEqualByComparingTo(esperado));
    }

    @ParameterizedTest(name = "LPA {0} e VPA {1} não calcula")
    @CsvSource({"0.00, 10.00", "-1.50, 10.00", "2.00, 0.00", "2.00, -3.00"})
    void prejuizoOuPatrimonioNegativoNaoCalcula(String lpa, String vpa) {
        Estimativa estimativa = graham.estimar(acao(List.of(), Optional.of(lpaVpa(lpa, vpa, HOJE))));

        assertThat(estimativa).isInstanceOf(Estimativa.NaoCalculada.class);
    }

    @Test
    void indicadoresVelhosNaoSaoUsados() {
        Estimativa estimativa = graham.estimar(acao(List.of(),
            Optional.of(lpaVpa("2.00", "10.00", HOJE.minusDays(31)))));

        assertThat(estimativa).isInstanceOfSatisfying(Estimativa.NaoCalculada.class,
            n -> assertThat(n.explicacao()).contains("31 dias"));
    }

    @Test
    void indicadorNoLimiteDeIdadeAindaVale() {
        Estimativa estimativa = graham.estimar(acao(List.of(),
            Optional.of(lpaVpa("2.00", "10.00", HOJE.minusDays(30)))));

        assertThat(estimativa).isInstanceOf(Estimativa.Calculada.class);
    }

    @Test
    void semIndicadoresOuComLpaNuloNaoCalcula() {
        assertThat(graham.estimar(acao(List.of(), Optional.empty()))).isInstanceOf(Estimativa.NaoCalculada.class);
        assertThat(graham.estimar(acao(List.of(), Optional.of(lpaVpa(null, "10.00", HOJE)))))
            .isInstanceOf(Estimativa.NaoCalculada.class);
    }
}
