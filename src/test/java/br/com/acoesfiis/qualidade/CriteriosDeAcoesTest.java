package br.com.acoesfiis.qualidade;

import static br.com.acoesfiis.qualidade.Cenarios.acao;
import static br.com.acoesfiis.qualidade.Cenarios.acaoSaudavel;
import static br.com.acoesfiis.qualidade.Cenarios.demonstrativo;
import static br.com.acoesfiis.qualidade.Cenarios.demonstrativoDeBanco;
import static br.com.acoesfiis.qualidade.Cenarios.demonstrativos;
import static br.com.acoesfiis.qualidade.Cenarios.dividendosAnuais;
import static br.com.acoesfiis.qualidade.Cenarios.perfilDeBanco;
import static br.com.acoesfiis.qualidade.Cenarios.perfilDeEmpresa;
import static br.com.acoesfiis.qualidade.Cenarios.regrasPadrao;
import static br.com.acoesfiis.qualidade.Cenarios.substituir;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.acoesfiis.ativo.ControleEstatal;
import br.com.acoesfiis.ativo.TipoProvento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Testes unitários dos critérios de ações. Nenhum precisa de Spring ou banco: os
 * critérios são funções puras de {@link DadosDoAtivo}.
 *
 * <p>{@code @Nested} agrupa os testes por critério, e o relatório do JUnit fica
 * parecido com uma especificação.
 */
class CriteriosDeAcoesTest {

    private final RegrasDeQualidade regras = regrasPadrao();

    @Nested
    class LucroConsistente {

        private final CriterioLucroConsistente criterio = new CriterioLucroConsistente(regras);

        @Test
        void aprovaCincoAnosDeLucro() {
            ResultadoDoCriterio resultado = criterio.avaliar(acaoSaudavel());

            assertThat(resultado.situacao()).isEqualTo(Situacao.APROVADO);
            assertThat(resultado.motivo()).contains("6 de 6 anos", "2020 a 2025");
        }

        @Test
        void reprovaUmAnoDePrejuizo() {
            var historico = substituir(demonstrativos(2020, 2025), demonstrativo(2022, "-10", "1000"));

            ResultadoDoCriterio resultado = criterio.avaliar(acao(Optional.of(perfilDeEmpresa()), historico, List.of()));

            assertThat(resultado.situacao()).isEqualTo(Situacao.REPROVADO);
            assertThat(resultado.motivo()).contains("2022");
        }

        @Test
        void lucroZeroContaComoPrejuizo() {
            var historico = substituir(demonstrativos(2020, 2025), demonstrativo(2023, "0", "1000"));

            assertThat(criterio.avaliar(acao(Optional.empty(), historico, List.of())).situacao())
                .isEqualTo(Situacao.REPROVADO);
        }

        @Test
        void historicoCurtoEhDadoInsuficienteENaoAprovacao() {
            ResultadoDoCriterio resultado = criterio.avaliar(acao(Optional.empty(), demonstrativos(2022, 2025), List.of()));

            assertThat(resultado.situacao()).isEqualTo(Situacao.DADOS_INSUFICIENTES);
            assertThat(resultado.motivo()).contains("4 ano(s)", "mínimo é 5");
        }

        @Test
        void buracoNoHistoricoQuebraASequencia() {
            // 2022 está faltando: só 2023-2025 são consecutivos ao ano mais recente.
            var historico = demonstrativos(2017, 2025).stream().filter(d -> d.getAno() != 2022).toList();

            ResultadoDoCriterio resultado = criterio.avaliar(acao(Optional.empty(), historico, List.of()));

            assertThat(resultado.situacao()).isEqualTo(Situacao.DADOS_INSUFICIENTES);
            assertThat(resultado.motivo()).contains("2023 a 2025");
        }

        @Test
        void historicoDesatualizadoEhDadoInsuficiente() {
            // Em junho/2026 o último ano fechado é 2025; com defasagem 1, aceitamos 2024.
            ResultadoDoCriterio resultado = criterio.avaliar(acao(Optional.empty(), demonstrativos(2015, 2023), List.of()));

            assertThat(resultado.situacao()).isEqualTo(Situacao.DADOS_INSUFICIENTES);
            assertThat(resultado.motivo()).contains("2023", "2024");
        }

        @Test
        void aceitaUmAnoDeDefasagem() {
            assertThat(criterio.avaliar(acao(Optional.empty(), demonstrativos(2019, 2024), List.of())).situacao())
                .isEqualTo(Situacao.APROVADO);
        }
    }

    @Nested
    class RoeConsistente {

        private final CriterioRoeConsistente criterio = new CriterioRoeConsistente(regras);

        @Test
        void aprovaRoeDe15PorCentoTodoAno() {
            ResultadoDoCriterio resultado = criterio.avaliar(acaoSaudavel());

            assertThat(resultado.situacao()).isEqualTo(Situacao.APROVADO);
            assertThat(resultado.motivo()).contains("2025: 15,00%");
        }

        @Test
        void toleraUmAnoFracoEmCinco() {
            // 4 de 5 anos acima = 80%, exatamente o mínimo: o limite é inclusivo.
            var historico = substituir(demonstrativos(2021, 2025), demonstrativo(2023, "80", "1000"));

            assertThat(criterio.avaliar(acao(Optional.empty(), historico, List.of())).situacao())
                .isEqualTo(Situacao.APROVADO);
        }

        @Test
        void reprovaDoisAnosFracosEmCinco() {
            var historico = substituir(substituir(demonstrativos(2021, 2025),
                demonstrativo(2023, "80", "1000")), demonstrativo(2024, "90", "1000"));

            ResultadoDoCriterio resultado = criterio.avaliar(acao(Optional.empty(), historico, List.of()));

            assertThat(resultado.situacao()).isEqualTo(Situacao.REPROVADO);
            assertThat(resultado.motivo()).contains("3 de 5 anos", "2023: 8,00%", "2024: 9,00%");
        }

        @Test
        void patrimonioNegativoContaComoAnoAbaixoDoMinimo() {
            // Lucro positivo com PL negativo daria ROE "negativo" sem sentido.
            var historico = substituir(substituir(demonstrativos(2021, 2025),
                demonstrativo(2024, "150", "-500")), demonstrativo(2025, "150", "-400"));

            ResultadoDoCriterio resultado = criterio.avaliar(acao(Optional.empty(), historico, List.of()));

            assertThat(resultado.situacao()).isEqualTo(Situacao.REPROVADO);
            assertThat(resultado.motivo()).contains("patrimônio líquido negativo");
        }
    }

    @Nested
    class MargemEstavel {

        private final CriterioMargemEstavel criterio = new CriterioMargemEstavel(regras);

        @Test
        void aprovaMargemConstante() {
            assertThat(criterio.avaliar(acaoSaudavel()).situacao()).isEqualTo(Situacao.APROVADO);
        }

        @Test
        void reprovaAnoDeColapsoDaMargem() {
            // Margens 15,15,15,15,2: média 12,4%, piso 6,2%. O ano de 2% reprova.
            var historico = substituir(demonstrativos(2021, 2025), demonstrativo(2025, "20", "1000"));

            ResultadoDoCriterio resultado = criterio.avaliar(acao(Optional.of(perfilDeEmpresa()), historico, List.of()));

            assertThat(resultado.situacao()).isEqualTo(Situacao.REPROVADO);
            assertThat(resultado.motivo()).contains("pior ano 2025", "2,00%");
        }

        @Test
        void naoSeAplicaABancos() {
            var dados = acao(Optional.of(perfilDeBanco()), demonstrativos(2020, 2025), List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(Situacao.NAO_APLICAVEL);
        }

        @Test
        void semPerfilNaoSabemosSeEhBanco() {
            var dados = acao(Optional.empty(), demonstrativos(2020, 2025), List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(Situacao.DADOS_INSUFICIENTES);
        }
    }

    @Nested
    class Endividamento {

        private final CriterioEndividamento criterio = new CriterioEndividamento(regras);

        private DemonstrativoAnual comDivida(String ebitda, String dividaLiquida) {
            return new DemonstrativoAnual(1L, 2025, new BigDecimal("1000"), new BigDecimal("150"),
                new BigDecimal("1000"), ebitda == null ? null : new BigDecimal(ebitda),
                dividaLiquida == null ? null : new BigDecimal(dividaLiquida), null, "teste");
        }

        private Situacao avaliar(DemonstrativoAnual ultimoAno) {
            return criterio.avaliar(acao(Optional.of(perfilDeEmpresa()), List.of(ultimoAno), List.of())).situacao();
        }

        @Test
        void aprovaNoLimite() {
            assertThat(avaliar(comDivida("100", "250"))).isEqualTo(Situacao.APROVADO);
        }

        @Test
        void reprovaAcimaDoLimite() {
            assertThat(avaliar(comDivida("100", "251"))).isEqualTo(Situacao.REPROVADO);
        }

        @Test
        void caixaLiquidoAprovaMesmoSemEbitda() {
            assertThat(avaliar(comDivida(null, "-50"))).isEqualTo(Situacao.APROVADO);
        }

        @Test
        void ebitdaNegativoComDividaReprova() {
            assertThat(avaliar(comDivida("-10", "100"))).isEqualTo(Situacao.REPROVADO);
        }

        @Test
        void dividaNaoInformadaEhDadoInsuficiente() {
            assertThat(avaliar(comDivida("100", null))).isEqualTo(Situacao.DADOS_INSUFICIENTES);
        }

        @Test
        void naoSeAplicaABancos() {
            var dados = acao(Optional.of(perfilDeBanco()), List.of(demonstrativoDeBanco(2025, "15")), List.of());

            assertThat(criterio.avaliar(dados).situacao()).isEqualTo(Situacao.NAO_APLICAVEL);
        }
    }

    @Nested
    class IndiceDeBasileia {

        private final CriterioIndiceDeBasileia criterio = new CriterioIndiceDeBasileia(regras);

        private Situacao avaliar(String basileia) {
            var dados = acao(Optional.of(perfilDeBanco()), List.of(demonstrativoDeBanco(2025, basileia)), List.of());
            return criterio.avaliar(dados).situacao();
        }

        @Test
        void aprovaBancoBemCapitalizado() {
            assertThat(avaliar("15.3")).isEqualTo(Situacao.APROVADO);
        }

        @Test
        void reprovaBancoAbaixoDoMinimo() {
            assertThat(avaliar("11.9")).isEqualTo(Situacao.REPROVADO);
        }

        @Test
        void naoSeAplicaAEmpresasNaoFinanceiras() {
            assertThat(criterio.avaliar(acaoSaudavel()).situacao()).isEqualTo(Situacao.NAO_APLICAVEL);
        }
    }

    @Nested
    class DividendosConstantes {

        private final CriterioDividendosConstantes criterio = new CriterioDividendosConstantes(regras);

        @Test
        void aprovaPagamentoEmTodosOsUltimosCincoAnos() {
            ResultadoDoCriterio resultado = criterio.avaliar(acaoSaudavel());

            assertThat(resultado.situacao()).isEqualTo(Situacao.APROVADO);
            assertThat(resultado.motivo()).contains("2021 a 2025");
        }

        @Test
        void reprovaAnoSemPagamento() {
            var proventos = dividendosAnuais(2021, 2025).stream()
                .filter(p -> p.dataCom().getYear() != 2023)
                .toList();

            ResultadoDoCriterio resultado = criterio.avaliar(acao(Optional.empty(), List.of(), proventos));

            assertThat(resultado.situacao()).isEqualTo(Situacao.REPROVADO);
            assertThat(resultado.motivo()).contains("2023");
        }

        @Test
        void jcpContaComoDistribuicao() {
            var proventos = List.of(2021, 2022, 2023, 2024, 2025).stream()
                .map(ano -> Cenarios.provento(TipoProvento.JCP, LocalDate.of(ano, 12, 20)))
                .toList();

            assertThat(criterio.avaliar(acao(Optional.empty(), List.of(), proventos)).situacao())
                .isEqualTo(Situacao.APROVADO);
        }

        @Test
        void amortizacaoNaoConta() {
            var proventos = List.of(2021, 2022, 2023, 2024, 2025).stream()
                .map(ano -> Cenarios.provento(TipoProvento.AMORTIZACAO, LocalDate.of(ano, 5, 1)))
                .toList();

            assertThat(criterio.avaliar(acao(Optional.empty(), List.of(), proventos)).situacao())
                .isEqualTo(Situacao.DADOS_INSUFICIENTES);
        }
    }

    @Nested
    class Governanca {

        private final CriterioGovernanca criterio = new CriterioGovernanca(regras);

        @Test
        void aprovaNovoMercado() {
            assertThat(criterio.avaliar(acaoSaudavel()).situacao()).isEqualTo(Situacao.APROVADO);
        }

        @Test
        void reprovaSegmentoTradicional() {
            var perfil = PerfilDeAnalise.deAcao(1L, Setor.EMPRESA_NAO_FINANCEIRA, SegmentoDeListagem.TRADICIONAL);

            assertThat(criterio.avaliar(acao(Optional.of(perfil), List.of(), List.of())).situacao())
                .isEqualTo(Situacao.REPROVADO);
        }
    }

    @Nested
    class InterferenciaEstatal {

        @Test
        void privadoAprova() {
            assertThat(new CriterioInterferenciaEstatal(regras).avaliar(acaoSaudavel()).situacao())
                .isEqualTo(Situacao.APROVADO);
        }

        @Test
        void controleEstatalGeraAlertaQueNaoBloqueia() {
            var dados = acao(ControleEstatal.CONTROLE_ESTATAL, Optional.empty(), List.of(), List.of());

            ResultadoDoCriterio resultado = new CriterioInterferenciaEstatal(regras).avaliar(dados);

            assertThat(resultado.situacao()).isEqualTo(Situacao.ALERTA);
            assertThat(resultado.situacao().bloqueia()).isFalse();
            assertThat(resultado.motivo()).isEqualTo(ControleEstatal.CONTROLE_ESTATAL.alerta().orElseThrow());
        }

        @Test
        void influenciaEstatalGeraAlerta() {
            var dados = acao(ControleEstatal.INFLUENCIA_ESTATAL, Optional.empty(), List.of(), List.of());

            assertThat(new CriterioInterferenciaEstatal(regras).avaliar(dados).situacao()).isEqualTo(Situacao.ALERTA);
        }

        @Test
        void politicaPodeTransformarControleEstatalEmReprovacao() {
            var criterio = new CriterioInterferenciaEstatal(Cenarios.regras(true));

            var estatal = acao(ControleEstatal.CONTROLE_ESTATAL, Optional.empty(), List.of(), List.of());
            var influencia = acao(ControleEstatal.INFLUENCIA_ESTATAL, Optional.empty(), List.of(), List.of());

            assertThat(criterio.avaliar(estatal).situacao()).isEqualTo(Situacao.REPROVADO);
            assertThat(criterio.avaliar(influencia).situacao()).isEqualTo(Situacao.ALERTA);
        }
    }
}
