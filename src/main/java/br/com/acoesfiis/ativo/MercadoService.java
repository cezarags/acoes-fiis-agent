package br.com.acoesfiis.ativo;

import br.com.acoesfiis.shared.exception.ConflitoException;
import br.com.acoesfiis.shared.exception.DadoInvalidoException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registro e consulta de dados de mercado (cotações e proventos) de um ativo.
 *
 * <p>Por enquanto os dados entram manualmente pela API, sempre com a {@code fonte}
 * informada. Quando existir o módulo de coleta, ele chamará estes mesmos métodos.
 *
 * <p>A classe é pública, mas só os métodos de <b>leitura</b> que outros módulos precisam
 * (hoje, o filtro de qualidade) são públicos, e eles devolvem records imutáveis
 * ({@link ProventoResumo}, {@link CotacaoResumo}). O registro de dados continua
 * package-private: só o controller deste módulo escreve cotações e proventos.
 */
@Service
@Transactional(readOnly = true)
public class MercadoService {

    private final AtivoService ativoService;
    private final CotacaoRepository cotacaoRepository;
    private final ProventoRepository proventoRepository;

    MercadoService(AtivoService ativoService, CotacaoRepository cotacaoRepository,
                   ProventoRepository proventoRepository) {
        this.ativoService = ativoService;
        this.cotacaoRepository = cotacaoRepository;
        this.proventoRepository = proventoRepository;
    }

    @Transactional
    Cotacao registrarCotacao(String ticker, LocalDate dataPregao, BigDecimal abertura, BigDecimal maxima,
                             BigDecimal minima, BigDecimal fechamento, long volume, String fonte) {
        Ativo ativo = ativoService.buscarEntidade(Ticker.of(ticker));
        if (cotacaoRepository.existsByAtivoAndDataPregao(ativo, dataPregao)) {
            throw new ConflitoException("Já existe cotação de %s em %s.".formatted(ativo.getTicker(), dataPregao));
        }
        return cotacaoRepository.save(
            new Cotacao(ativo, dataPregao, abertura, maxima, minima, fechamento, volume, fonte.strip()));
    }

    List<Cotacao> listarCotacoes(String ticker, LocalDate de, LocalDate ate) {
        if (de.isAfter(ate)) {
            throw new DadoInvalidoException("A data inicial (%s) é posterior à final (%s).".formatted(de, ate));
        }
        Ativo ativo = ativoService.buscarEntidade(Ticker.of(ticker));
        return cotacaoRepository.findByAtivoAndDataPregaoBetweenOrderByDataPregaoAsc(ativo, de, ate);
    }

    @Transactional
    Provento registrarProvento(String ticker, TipoProvento tipo, BigDecimal valorPorCota, LocalDate dataCom,
                               LocalDate dataPagamento, String fonte) {
        if (dataPagamento != null && dataPagamento.isBefore(dataCom)) {
            throw new DadoInvalidoException("A data de pagamento não pode ser anterior à data-com.");
        }
        Ativo ativo = ativoService.buscarEntidade(Ticker.of(ticker));
        if (proventoRepository.existsByAtivoAndTipoAndDataCom(ativo, tipo, dataCom)) {
            throw new ConflitoException(
                "Já existe %s de %s com data-com %s.".formatted(tipo, ativo.getTicker(), dataCom));
        }
        return proventoRepository.save(
            new Provento(ativo, tipo, valorPorCota, dataCom, dataPagamento, fonte.strip()));
    }

    List<Provento> listarProventos(String ticker) {
        Ativo ativo = ativoService.buscarEntidade(Ticker.of(ticker));
        return proventoRepository.findByAtivoOrderByDataComDesc(ativo);
    }

    // ---------------------------------------------------------------- API pública de leitura

    /** Proventos com data-com a partir de {@code desde}, do mais antigo para o mais novo. */
    public List<ProventoResumo> proventosDesde(String ticker, LocalDate desde) {
        Ativo ativo = ativoService.buscarEntidade(Ticker.of(ticker));
        return proventoRepository.findByAtivoAndDataComGreaterThanEqualOrderByDataComAsc(ativo, desde).stream()
            .map(ProventoResumo::de)
            .toList();
    }

    /** Cotação do pregão mais recente registrado, se houver alguma. */
    public Optional<CotacaoResumo> ultimaCotacao(String ticker) {
        Ativo ativo = ativoService.buscarEntidade(Ticker.of(ticker));
        return cotacaoRepository.findFirstByAtivoOrderByDataPregaoDesc(ativo).map(CotacaoResumo::de);
    }
}
