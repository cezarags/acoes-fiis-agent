package br.com.acoesfiis.ativo;

import br.com.acoesfiis.shared.exception.ConflitoException;
import br.com.acoesfiis.shared.exception.DadoInvalidoException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registro e consulta de dados de mercado (cotações e proventos) de um ativo.
 *
 * <p>Por enquanto os dados entram manualmente pela API, sempre com a {@code fonte}
 * informada. Quando existir o módulo de coleta, ele chamará estes mesmos métodos.
 *
 * <p>Fica package-private: só o controller deste módulo o usa hoje. Quando outro
 * módulo precisar de cotações, decidimos qual parte vira pública.
 */
@Service
@Transactional(readOnly = true)
class MercadoService {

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
}
