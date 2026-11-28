package br.com.acoesfiis.precoteto;

import static br.com.acoesfiis.precoteto.Cenarios.HOJE;
import static br.com.acoesfiis.precoteto.Cenarios.bd;
import static br.com.acoesfiis.precoteto.Cenarios.regrasPadrao;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.acoesfiis.ativo.TipoAtivo;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Teto de R$ 20,00 (Bazin, calculado ontem) e margem mínima de 10% para ações. */
class AvaliadorDeOportunidadeTest {

    private static final Optional<TetoVigente> TETO_20 =
        Optional.of(new TetoVigente(bd("20.00"), MetodoDeValuation.BAZIN, HOJE.minusDays(1)));

    private final AvaliadorDeOportunidade avaliador = new AvaliadorDeOportunidade(regrasPadrao());

    @ParameterizedTest(name = "preço {0} -> margem {1}% -> {2}")
    @CsvSource({
        // (20 - 17) / 20 = 15%
        "17.00, 15.00, OPORTUNIDADE",
        // (20 - 18) / 20 = 10%: exatamente no mínimo, passa
        "18.00, 10.00, OPORTUNIDADE",
        // (20 - 18,0001) / 20 = 9,9995% -> 9,99% (para baixo): não passa
        "18.0001, 9.99, MARGEM_INSUFICIENTE",
        // (20 - 18,50) / 20 = 7,5%: abaixo do teto, mas sem folga
        "18.50, 7.50, MARGEM_INSUFICIENTE",
        "20.00, 0.00, ACIMA_DO_TETO",
        // (20 - 21) / 20 = -5%
        "21.00, -5.00, ACIMA_DO_TETO"
    })
    void comparaPrecoComTeto(String preco, String margem, Veredito esperado) {
        AvaliacaoDeOportunidade avaliacao = avaliar(TipoAtivo.ACAO, TETO_20, cotacao(preco, 0));

        assertThat(avaliacao.veredito()).isEqualTo(esperado);
        assertThat(avaliacao.margemPercentual()).isEqualByComparingTo(margem);
        assertThat(avaliacao.precoTeto()).isEqualByComparingTo("20.00");
    }

    @Test
    void fiiUsaAMargemMinimaDeFii() {
        Optional<TetoVigente> teto100 = Optional.of(
            new TetoVigente(bd("100.00"), MetodoDeValuation.PRECO_SOBRE_VALOR_PATRIMONIAL, HOJE));

        // (100 - 94) / 100 = 6% >= 5% (mínimo de FII), mas seria < 10% (mínimo de ação).
        assertThat(avaliar(TipoAtivo.FII, teto100, cotacao("94.00", 0)).veredito()).isEqualTo(Veredito.OPORTUNIDADE);
        assertThat(avaliar(TipoAtivo.ACAO, teto100, cotacao("94.00", 0)).veredito())
            .isEqualTo(Veredito.MARGEM_INSUFICIENTE);
    }

    @Test
    void semTetoOuComTetoVelhoNaoHaSinal() {
        assertThat(avaliar(TipoAtivo.ACAO, Optional.empty(), cotacao("1.00", 0)).veredito())
            .isEqualTo(Veredito.SEM_PRECO_TETO);

        Optional<TetoVigente> tetoVelho = Optional.of(new TetoVigente(bd("20.00"), MetodoDeValuation.BAZIN,
            HOJE.minusDays(5)));
        AvaliacaoDeOportunidade avaliacao = avaliar(TipoAtivo.ACAO, tetoVelho, cotacao("1.00", 0));
        assertThat(avaliacao.veredito()).isEqualTo(Veredito.SEM_PRECO_TETO);
        assertThat(avaliacao.margemPercentual()).isNull();
    }

    @Test
    void semCotacaoOuComCotacaoVelhaNaoHaSinal() {
        assertThat(avaliar(TipoAtivo.ACAO, TETO_20, Optional.empty()).veredito()).isEqualTo(Veredito.SEM_COTACAO);
        assertThat(avaliar(TipoAtivo.ACAO, TETO_20, cotacao("10.00", 5)).veredito()).isEqualTo(Veredito.SEM_COTACAO);
        // 4 dias (sexta -> terça com feriado na segunda) ainda vale.
        assertThat(avaliar(TipoAtivo.ACAO, TETO_20, cotacao("10.00", 4)).veredito())
            .isEqualTo(Veredito.OPORTUNIDADE);
    }

    @Test
    void alertasDoFiltroAcompanhamAAvaliacao() {
        AvaliacaoDeOportunidade avaliacao = avaliador.avaliar("PETR4", TipoAtivo.ACAO,
            List.of("Empresa controlada pelo governo"), TETO_20, cotacao("15.00", 0), HOJE);

        assertThat(avaliacao.oportunidade()).isTrue();
        assertThat(avaliacao.alertas()).containsExactly("Empresa controlada pelo governo");
        assertThat(avaliacao.motivo()).contains("R$ 15,00", "R$ 20,00", "25,00%", "10,00%");
    }

    private AvaliacaoDeOportunidade avaliar(TipoAtivo tipo, Optional<TetoVigente> teto,
                                            Optional<CotacaoAtual> cotacao) {
        return avaliador.avaliar("WEGE3", tipo, List.of(), teto, cotacao, HOJE);
    }

    private static Optional<CotacaoAtual> cotacao(String preco, int diasAtras) {
        return Optional.of(new CotacaoAtual(bd(preco), HOJE.minusDays(diasAtras), "teste"));
    }
}
