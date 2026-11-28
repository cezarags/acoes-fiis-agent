package br.com.acoesfiis.qualidade;

import static br.com.acoesfiis.qualidade.Cenarios.HOJE;
import static br.com.acoesfiis.qualidade.Cenarios.cotacao;
import static br.com.acoesfiis.qualidade.Cenarios.fii;
import static br.com.acoesfiis.qualidade.Cenarios.fiiSaudavel;
import static br.com.acoesfiis.qualidade.Cenarios.indicadorFii;
import static br.com.acoesfiis.qualidade.Cenarios.regrasPadrao;
import static br.com.acoesfiis.qualidade.Cenarios.rendimentosMensais;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.acoesfiis.ativo.CotacaoResumo;
import br.com.acoesfiis.ativo.ProventoResumo;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CriteriosDeFiisTest {

    private final RegrasDeQualidade regras = regrasPadrao();

    @Nested
    class RendimentosRecorrentes {

        private final CriterioRendimentosRecorrentes criterio = new CriterioRendimentosRecorrentes(regras);

        @Test
        void aprovaDozeMesesDeRendimento() {
            ResultadoDoCriterio resultado = criterio.avaliar(fiiSaudavel());

            assertThat(resultado.situacao()).isEqualTo(Situacao.APROVADO);
            // Junho/2026 ainda não fechou: a janela vai de junho/2025 a maio/2026.
            assertThat(resultado.motivo()).contains("12 de 12 meses", "2025-06 a 2026-05");
        }

        @Test
        void toleraUmMesSemRendimento() {
            List<ProventoResumo> rendimentos = new ArrayList<>(rendimentosMensais(12));
            rendimentos.remove(3);

            assertThat(criterio.avaliar(fii(TipoFii.TIJOLO, indicadorFii("5", "20"), cotacao("100"), rendimentos))
                .situacao()).isEqualTo(Situacao.APROVADO);
        }

        @Test
        void reprovaDoisMesesSemRendimento() {
            var dados = fii(TipoFii.TIJOLO, indicadorFii("5", "20"), cotacao("100"), rendimentosMensais(10));

            ResultadoDoCriterio resultado = criterio.avaliar(dados);

            assertThat(resultado.situacao()).isEqualTo(Situacao.REPROVADO);
            assertThat(resultado.motivo()).contains("10 de 12", "2025-06", "2025-07");
        }

        @Test
        void semNenhumRendimentoEhDadoInsuficiente() {
            var dados = fii(TipoFii.TIJOLO, indicadorFii("5", "20"), cotacao("100"), List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(Situacao.DADOS_INSUFICIENTES);
        }
    }

    @Nested
    class Vacancia {

        private final CriterioVacancia criterio = new CriterioVacancia(regras);

        @ParameterizedTest(name = "vacância de {0}% → {1}")
        @CsvSource({"0, APROVADO", "10, APROVADO", "10.01, REPROVADO", "35, REPROVADO"})
        void comparaComOLimite(String vacancia, Situacao esperada) {
            var dados = fii(TipoFii.TIJOLO, indicadorFii(vacancia, "20"), cotacao("100"), List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(esperada);
        }

        @Test
        void naoSeAplicaAFiiDePapel() {
            var dados = fii(TipoFii.PAPEL, indicadorFii(null, "20"), cotacao("100"), List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(Situacao.NAO_APLICAVEL);
        }

        @Test
        void fiiDeTijoloSemVacanciaInformadaEhDadoInsuficiente() {
            var dados = fii(TipoFii.TIJOLO, indicadorFii(null, "20"), cotacao("100"), List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(Situacao.DADOS_INSUFICIENTES);
        }

        @Test
        void indicadorVelhoEhDadoInsuficiente() {
            var antigo = new IndicadorFii(1L, HOJE.minusDays(121), new BigDecimal("100"), new BigDecimal("1"),
                new BigDecimal("20"), "teste");

            ResultadoDoCriterio resultado = criterio.avaliar(fii(TipoFii.TIJOLO, antigo, cotacao("100"), List.of()));

            assertThat(resultado.situacao()).isEqualTo(Situacao.DADOS_INSUFICIENTES);
            assertThat(resultado.motivo()).contains("121 dias");
        }
    }

    @Nested
    class Concentracao {

        private final CriterioConcentracao criterio = new CriterioConcentracao(regras);

        @Test
        void aprovaCarteiraDiversificada() {
            assertThat(criterio.avaliar(fiiSaudavel()).situacao()).isEqualTo(Situacao.APROVADO);
        }

        @Test
        void reprovaInquilinoDominante() {
            var dados = fii(TipoFii.TIJOLO, indicadorFii("0", "60"), cotacao("100"), List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(Situacao.REPROVADO);
        }

        @Test
        void valeTambemParaFiiDePapel() {
            var dados = fii(TipoFii.PAPEL, indicadorFii(null, "50"), cotacao("100"), List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(Situacao.REPROVADO);
        }

        @Test
        void usaORelatorioMaisRecenteQueTemOConcentracao() {
            // Outubro veio da coleta automática (só VP); setembro foi cadastrado à mão.
            var outubroColetado = indicadorFii(HOJE.minusDays(20), null, null);
            var setembroManual = indicadorFii(HOJE.minusDays(50), "5", "20");

            ResultadoDoCriterio resultado = criterio.avaliar(
                fii(TipoFii.TIJOLO, List.of(outubroColetado, setembroManual), cotacao("100"), List.of()));

            assertThat(resultado.situacao()).isEqualTo(Situacao.APROVADO);
            assertThat(resultado.motivo()).contains(HOJE.minusDays(50).toString());
        }

        @Test
        void soColetaAutomaticaSemConcentracaoEhDadoInsuficiente() {
            var dados = fii(TipoFii.TIJOLO, indicadorFii(null, null), cotacao("100"), List.of());

            ResultadoDoCriterio resultado = criterio.avaliar(dados);

            // O filtro é obrigatório: sem medir a concentração, o FII não é aprovado.
            assertThat(resultado.situacao()).isEqualTo(Situacao.DADOS_INSUFICIENTES);
            assertThat(resultado.motivo()).contains("concentração");
        }
    }

    @Nested
    class PrecoSobreValorPatrimonial {

        private final CriterioPrecoSobreValorPatrimonial criterio = new CriterioPrecoSobreValorPatrimonial(regras);

        @ParameterizedTest(name = "cotação R$ {0} com VP R$ 100 → {1}")
        @CsvSource({"69, REPROVADO", "70, APROVADO", "100, APROVADO", "120, APROVADO", "121, REPROVADO"})
        void exigeFaixaSaudavel(String fechamento, Situacao esperada) {
            var dados = fii(TipoFii.TIJOLO, indicadorFii("5", "20"), cotacao(fechamento), List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(esperada);
        }

        @Test
        void explicaOPvpBaixoDemais() {
            var dados = fii(TipoFii.TIJOLO, indicadorFii("5", "20"), cotacao("60"), List.of());

            assertThat(criterio.avaliar(dados).motivo()).contains("P/VP de 0,60", "precificando um problema");
        }

        @Test
        void cotacaoVelhaEhDadoInsuficiente() {
            var velha = new CotacaoResumo(HOJE.minusDays(30), new BigDecimal("100"));

            var dados = fii(TipoFii.TIJOLO, indicadorFii("5", "20"), velha, List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(Situacao.DADOS_INSUFICIENTES);
        }

        @Test
        void semCotacaoEhDadoInsuficiente() {
            var dados = fii(TipoFii.TIJOLO, indicadorFii("5", "20"), null, List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(Situacao.DADOS_INSUFICIENTES);
        }
    }
}
