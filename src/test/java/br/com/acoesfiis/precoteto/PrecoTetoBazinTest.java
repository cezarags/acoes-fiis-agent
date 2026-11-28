package br.com.acoesfiis.precoteto;

import static br.com.acoesfiis.precoteto.Cenarios.acao;
import static br.com.acoesfiis.precoteto.Cenarios.bd;
import static br.com.acoesfiis.precoteto.Cenarios.dividendo;
import static br.com.acoesfiis.precoteto.Cenarios.provento;
import static br.com.acoesfiis.precoteto.Cenarios.regrasPadrao;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.ativo.TipoProvento;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Bazin com números conferíveis à mão. Hoje = 15/06/2026, então a média usa os anos
 * fechados de 2021 a 2025, e o yield mínimo é 6%.
 */
class PrecoTetoBazinTest {

    private final PrecoTetoBazin bazin = new PrecoTetoBazin(regrasPadrao());

    @Test
    void tetoEhAMediaDeCincoAnosDivididaPeloYieldMinimo() {
        // 1,00 + 1,20 + 0,80 + 1,50 + 1,50 = 6,00 -> média 1,20 -> 1,20 / 0,06 = 20,00
        Estimativa estimativa = bazin.estimar(acao(List.of(
            dividendo("1.00", 2021), dividendo("1.20", 2022), dividendo("0.80", 2023),
            dividendo("1.50", 2024), dividendo("1.50", 2025)), Optional.empty()));

        assertThat(estimativa).isInstanceOfSatisfying(Estimativa.Calculada.class, c -> {
            assertThat(c.valor()).isEqualByComparingTo("20.00");
            assertThat(c.explicacao()).contains("R$ 6,00", "R$ 1,20", "6,00%", "R$ 20,00");
        });
    }

    @Test
    void somaDividendosEJcpDoMesmoAno() {
        // 2025: 0,50 dividendo + 0,70 JCP = 1,20; demais anos 1,20. Média 1,20 -> 20,00
        Estimativa estimativa = bazin.estimar(acao(List.of(
            dividendo("1.20", 2021), dividendo("1.20", 2022), dividendo("1.20", 2023), dividendo("1.20", 2024),
            dividendo("0.50", 2025), provento(TipoProvento.JCP, "0.70", LocalDate.of(2025, 11, 3))),
            Optional.empty()));

        assertThat(valor(estimativa)).isEqualByComparingTo("20.00");
    }

    @Test
    void ignoraAmortizacaoAnoCorrenteEAnosForaDaJanela() {
        // Só entram os 6,00 de 2021-2025. Amortização (devolução de capital), o dividendo
        // de 2026 (ano não fechado) e o de 2020 (fora da janela) ficam de fora.
        Estimativa estimativa = bazin.estimar(acao(List.of(
            dividendo("9.99", 2020),
            dividendo("1.20", 2021), dividendo("1.20", 2022), dividendo("1.20", 2023), dividendo("1.20", 2024),
            dividendo("1.20", 2025),
            provento(TipoProvento.AMORTIZACAO, "5.00", LocalDate.of(2025, 8, 1)),
            dividendo("3.00", 2026)), Optional.empty()));

        assertThat(valor(estimativa)).isEqualByComparingTo("20.00");
    }

    @Test
    void anoSemDividendoEntraComoZero() {
        // 1,50 x 4 anos = 6,00, mas dividido por 5 anos: média 1,20 -> 20,00 (e não 25,00).
        Estimativa estimativa = bazin.estimar(acao(List.of(
            dividendo("1.50", 2021), dividendo("1.50", 2022), dividendo("1.50", 2024), dividendo("1.50", 2025)),
            Optional.empty()));

        assertThat(valor(estimativa)).isEqualByComparingTo("20.00");
    }

    @Test
    void arredondaOTetoParaBaixo() {
        // Média 1,00 / 0,06 = 16,6666... -> 16,66 (e não 16,67): na dúvida, teto menor.
        Estimativa estimativa = bazin.estimar(acao(List.of(
            dividendo("1.00", 2021), dividendo("1.00", 2022), dividendo("1.00", 2023), dividendo("1.00", 2024),
            dividendo("1.00", 2025)), Optional.empty()));

        assertThat(valor(estimativa)).isEqualByComparingTo("16.66");
    }

    @Test
    void yieldMaisExigenteDaTetoMenor() {
        RegrasDePrecoTeto regras = regrasPadrao();
        RegrasDePrecoTeto oitoPorCento = new RegrasDePrecoTeto(
            new RegrasDePrecoTeto.Acoes(bd("8"), 5, bd("22.5"), 30, bd("10")),
            regras.fiis(), regras.oportunidade(), regras.agendamento());

        // Média 1,20 / 0,08 = 15,00
        Estimativa estimativa = new PrecoTetoBazin(oitoPorCento).estimar(acao(List.of(
            dividendo("1.20", 2021), dividendo("1.20", 2022), dividendo("1.20", 2023), dividendo("1.20", 2024),
            dividendo("1.20", 2025)), Optional.empty()));

        assertThat(valor(estimativa)).isEqualByComparingTo("15.00");
    }

    @Test
    void semDividendosNaJanelaNaoCalcula() {
        Estimativa estimativa = bazin.estimar(acao(List.of(dividendo("2.00", 2019)), Optional.empty()));

        assertThat(estimativa).isInstanceOfSatisfying(Estimativa.NaoCalculada.class,
            n -> assertThat(n.explicacao()).contains("2021", "2025"));
    }

    @Test
    void naoSeAplicaAFii() {
        assertThat(bazin.aplicaA(TipoAtivo.ACAO)).isTrue();
        assertThat(bazin.aplicaA(TipoAtivo.FII)).isFalse();
    }

    private static java.math.BigDecimal valor(Estimativa estimativa) {
        assertThat(estimativa).isInstanceOf(Estimativa.Calculada.class);
        return ((Estimativa.Calculada) estimativa).valor();
    }
}
