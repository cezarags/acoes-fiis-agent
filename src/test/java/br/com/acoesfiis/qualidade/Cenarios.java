package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.AtivoResumo;
import br.com.acoesfiis.ativo.ControleEstatal;
import br.com.acoesfiis.ativo.CotacaoResumo;
import br.com.acoesfiis.ativo.ProventoResumo;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.ativo.TipoProvento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Dados de teste prontos (padrão "Test Data Builder"). Cada teste parte de um ativo
 * <b>bom</b>, que passa em tudo, e muda só o que interessa. Assim o teste mostra
 * exatamente qual dado causou a reprovação, sem ruído.
 */
final class Cenarios {

    /** Data fixa: o teste não pode depender do dia em que roda. */
    static final LocalDate HOJE = LocalDate.of(2026, 6, 15);
    static final long ATIVO_ID = 1L;

    private Cenarios() {
    }

    /** Mesmos valores do application.yml (o RegrasDeQualidadeBindingTest garante isso). */
    static RegrasDeQualidade regrasPadrao() {
        return regras(false);
    }

    static RegrasDeQualidade regras(boolean bloquearControleEstatal) {
        return new RegrasDeQualidade(
            new RegrasDeQualidade.Historico(5, 10, 1),
            new RegrasDeQualidade.Acoes(bd("12"), bd("80"), 0, bd("2.5"), bd("12"), bd("50"), 5,
                EnumSet.of(SegmentoDeListagem.NOVO_MERCADO, SegmentoDeListagem.NIVEL_2, SegmentoDeListagem.NIVEL_1)),
            new RegrasDeQualidade.Fiis(bd("10"), bd("35"), bd("0.70"), bd("1.20"), 12, 11, 120, 7),
            bloquearControleEstatal);
    }

    static BigDecimal bd(String valor) {
        return new BigDecimal(valor);
    }

    // ---------------------------------------------------------------- ações

    static AtivoResumo acao(ControleEstatal controle) {
        return new AtivoResumo(ATIVO_ID, "WEGE3", "WEG ON", TipoAtivo.ACAO, controle);
    }

    /**
     * Demonstrativo "saudável": receita 1000, lucro 150 (margem 15%), PL 1000 (ROE 15%),
     * EBITDA 300 e dívida líquida 300 (1,0x).
     */
    static DemonstrativoAnual demonstrativo(int ano) {
        return demonstrativo(ano, "150", "1000");
    }

    static DemonstrativoAnual demonstrativo(int ano, String lucro, String patrimonio) {
        return new DemonstrativoAnual(ATIVO_ID, ano, bd("1000"), bd(lucro), bd(patrimonio), bd("300"), bd("300"),
            null, "teste");
    }

    static DemonstrativoAnual demonstrativoDeBanco(int ano, String basileia) {
        return new DemonstrativoAnual(ATIVO_ID, ano, null, bd("150"), bd("1000"), null, null, bd(basileia), "teste");
    }

    /** Demonstrativos saudáveis de {@code primeiroAno} até {@code ultimoAno}. */
    static List<DemonstrativoAnual> demonstrativos(int primeiroAno, int ultimoAno) {
        return IntStream.rangeClosed(primeiroAno, ultimoAno).mapToObj(Cenarios::demonstrativo).toList();
    }

    /** Um dividendo por ano, de {@code primeiroAno} até {@code ultimoAno}. */
    static List<ProventoResumo> dividendosAnuais(int primeiroAno, int ultimoAno) {
        return IntStream.rangeClosed(primeiroAno, ultimoAno)
            .mapToObj(ano -> provento(TipoProvento.DIVIDENDO, LocalDate.of(ano, 4, 10)))
            .toList();
    }

    static ProventoResumo provento(TipoProvento tipo, LocalDate dataCom) {
        return new ProventoResumo(tipo, bd("0.50"), dataCom, dataCom.plusDays(15));
    }

    static PerfilDeAnalise perfilDeEmpresa() {
        return PerfilDeAnalise.deAcao(ATIVO_ID, Setor.EMPRESA_NAO_FINANCEIRA, SegmentoDeListagem.NOVO_MERCADO);
    }

    static PerfilDeAnalise perfilDeBanco() {
        return PerfilDeAnalise.deAcao(ATIVO_ID, Setor.BANCO, SegmentoDeListagem.NIVEL_1);
    }

    /** Ação privada, Novo Mercado, 2020 a 2025 saudáveis e dividendos todo ano. */
    static DadosDoAtivo acaoSaudavel() {
        return acao(Optional.of(perfilDeEmpresa()), demonstrativos(2020, 2025), dividendosAnuais(2020, 2025));
    }

    static DadosDoAtivo acao(Optional<PerfilDeAnalise> perfil, List<DemonstrativoAnual> demonstrativos,
                             List<ProventoResumo> proventos) {
        return acao(ControleEstatal.PRIVADO, perfil, demonstrativos, proventos);
    }

    static DadosDoAtivo acao(ControleEstatal controle, Optional<PerfilDeAnalise> perfil,
                             List<DemonstrativoAnual> demonstrativos, List<ProventoResumo> proventos) {
        return new DadosDoAtivo(acao(controle), perfil, demonstrativos, List.of(), proventos,
            Optional.empty(), HOJE);
    }

    /** Troca o demonstrativo de um ano por outro, mantendo os demais. */
    static List<DemonstrativoAnual> substituir(List<DemonstrativoAnual> lista, DemonstrativoAnual novo) {
        List<DemonstrativoAnual> copia = new ArrayList<>(lista.stream().filter(d -> d.getAno() != novo.getAno()).toList());
        copia.add(novo);
        return copia;
    }

    // ---------------------------------------------------------------- FIIs

    static AtivoResumo fii(ControleEstatal controle) {
        return new AtivoResumo(ATIVO_ID, "HGLG11", "CSHG Logística", TipoAtivo.FII, controle);
    }

    /** VP de R$ 100, vacância 5%, maior exposição 20%, referência de um mês atrás. */
    static IndicadorFii indicadorFii(String vacancia, String exposicao) {
        return indicadorFii(HOJE.minusMonths(1), vacancia, exposicao);
    }

    /** Como acima, numa data qualquer. Vacância e exposição nulas = "a fonte não informou". */
    static IndicadorFii indicadorFii(LocalDate data, String vacancia, String exposicao) {
        return new IndicadorFii(ATIVO_ID, data, bd("100"), vacancia == null ? null : bd(vacancia),
            exposicao == null ? null : bd(exposicao), "teste");
    }

    /** Rendimento em cada um dos {@code meses} meses fechados anteriores a HOJE. */
    static List<ProventoResumo> rendimentosMensais(int meses) {
        return IntStream.rangeClosed(1, meses)
            .mapToObj(i -> provento(TipoProvento.RENDIMENTO, HOJE.withDayOfMonth(1).minusMonths(i)))
            .toList();
    }

    static CotacaoResumo cotacao(String fechamento) {
        return new CotacaoResumo(HOJE.minusDays(1), bd(fechamento));
    }

    /** FII de tijolo privado: P/VP 1,00, vacância 5%, exposição 20%, 12 meses de rendimento. */
    static DadosDoAtivo fiiSaudavel() {
        return fii(TipoFii.TIJOLO, indicadorFii("5", "20"), cotacao("100"), rendimentosMensais(12));
    }

    static DadosDoAtivo fii(TipoFii tipo, IndicadorFii indicador, CotacaoResumo cotacao,
                            List<ProventoResumo> rendimentos) {
        return fii(tipo, indicador == null ? List.of() : List.of(indicador), cotacao, rendimentos);
    }

    static DadosDoAtivo fii(TipoFii tipo, List<IndicadorFii> indicadores, CotacaoResumo cotacao,
                            List<ProventoResumo> rendimentos) {
        return new DadosDoAtivo(fii(ControleEstatal.PRIVADO), Optional.of(PerfilDeAnalise.deFii(ATIVO_ID, tipo)),
            List.of(), indicadores, rendimentos, Optional.ofNullable(cotacao), HOJE);
    }

    /** Todos os critérios, na mesma ordem do @Order, como o Spring montaria. */
    static List<CriterioDeQualidade> todosOsCriterios(RegrasDeQualidade regras) {
        return List.of(
            new CriterioLucroConsistente(regras),
            new CriterioRoeConsistente(regras),
            new CriterioMargemEstavel(regras),
            new CriterioEndividamento(regras),
            new CriterioIndiceDeBasileia(regras),
            new CriterioDividendosConstantes(regras),
            new CriterioGovernanca(regras),
            new CriterioInterferenciaEstatal(regras),
            new CriterioRendimentosRecorrentes(regras),
            new CriterioVacancia(regras),
            new CriterioConcentracao(regras),
            new CriterioPrecoSobreValorPatrimonial(regras));
    }
}
