package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.AtivoResumo;
import br.com.acoesfiis.ativo.AtivoService;
import br.com.acoesfiis.ativo.MercadoService;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Porta de entrada pública do filtro de qualidade.
 *
 * <p>Para quem vai construir o módulo de preço-teto e alertas de compra: use
 * {@link #aprovados()} (job diário) ou {@link #exigirAprovacao(String)} (um ativo), e
 * trabalhe sempre com {@link AtivoAprovado}. Nunca chame o cálculo de oportunidade
 * com um ticker solto.
 *
 * <p>O filtro é recalculado a cada chamada, sem cache. Para uso pessoal (dezenas de
 * ativos) isso é barato e garante que o resultado nunca está velho. Se o catálogo
 * crescer muito, o próximo passo é gravar uma "fotografia" diária da avaliação.
 */
@Service
@Transactional(readOnly = true)
public class FiltroDeQualidade {

    private final AtivoService ativoService;
    private final MercadoService mercadoService;
    private final PerfilDeAnaliseRepository perfilRepository;
    private final DemonstrativoAnualRepository demonstrativoRepository;
    private final IndicadorFiiRepository indicadorFiiRepository;
    private final AvaliadorDeQualidade avaliador;
    private final RegrasDeQualidade regras;
    private final Clock relogio;

    FiltroDeQualidade(AtivoService ativoService, MercadoService mercadoService,
                      PerfilDeAnaliseRepository perfilRepository, DemonstrativoAnualRepository demonstrativoRepository,
                      IndicadorFiiRepository indicadorFiiRepository, AvaliadorDeQualidade avaliador,
                      RegrasDeQualidade regras, Clock relogio) {
        this.ativoService = ativoService;
        this.mercadoService = mercadoService;
        this.perfilRepository = perfilRepository;
        this.demonstrativoRepository = demonstrativoRepository;
        this.indicadorFiiRepository = indicadorFiiRepository;
        this.avaliador = avaliador;
        this.regras = regras;
        this.relogio = relogio;
    }

    /** Avalia um ativo e explica cada critério. */
    public ResultadoDaAvaliacao avaliar(String ticker) {
        return avaliar(ativoService.buscarPorTicker(ticker));
    }

    /** Avalia todos os ativos cadastrados (ações e FIIs), em ordem de ticker. */
    public List<ResultadoDaAvaliacao> avaliarTodos() {
        return ativoService.listar(null).stream().map(this::avaliar).toList();
    }

    /** Ativos aprovados hoje. É daqui que o futuro módulo de preço-teto deve partir. */
    public List<AtivoAprovado> aprovados() {
        return avaliarTodos().stream()
            .filter(ResultadoDaAvaliacao::aprovado)
            .map(AtivoAprovado::new)
            .toList();
    }

    /**
     * Devolve o "passaporte" do ativo, ou lança {@link RegraDeNegocioException} (HTTP 422)
     * com os motivos da reprovação.
     */
    public AtivoAprovado exigirAprovacao(String ticker) {
        ResultadoDaAvaliacao resultado = avaliar(ticker);
        if (!resultado.aprovado()) {
            throw new RegraDeNegocioException("O ativo %s foi reprovado no filtro de qualidade. %s"
                .formatted(resultado.ticker(), String.join(" | ", resultado.bloqueios())));
        }
        return new AtivoAprovado(resultado);
    }

    private ResultadoDaAvaliacao avaliar(AtivoResumo ativo) {
        LocalDate hoje = LocalDate.now(relogio);
        Optional<PerfilDeAnalise> perfil = perfilRepository.findById(ativo.id());
        DadosDoAtivo dados = switch (ativo.tipo()) {
            case ACAO -> new DadosDoAtivo(ativo, perfil,
                demonstrativoRepository.findByAtivoIdOrderByAnoDesc(ativo.id()), Optional.empty(),
                mercadoService.proventosDesde(ativo.ticker(), inicioDosProventos(TipoAtivo.ACAO, hoje)),
                Optional.empty(), hoje);
            case FII -> new DadosDoAtivo(ativo, perfil, List.of(),
                indicadorFiiRepository.findFirstByAtivoIdOrderByDataReferenciaDesc(ativo.id()),
                mercadoService.proventosDesde(ativo.ticker(), inicioDosProventos(TipoAtivo.FII, hoje)),
                mercadoService.ultimaCotacao(ativo.ticker()), hoje);
        };
        return avaliador.avaliar(dados);
    }

    /** Carregamos só os proventos da janela que os critérios olham, não o histórico inteiro. */
    private LocalDate inicioDosProventos(TipoAtivo tipo, LocalDate hoje) {
        return switch (tipo) {
            case ACAO -> LocalDate.of(hoje.getYear() - regras.acoes().anosComDividendosMinimos(), 1, 1);
            case FII -> hoje.withDayOfMonth(1).minusMonths(regras.fiis().janelaDeRendimentosEmMeses());
        };
    }
}
