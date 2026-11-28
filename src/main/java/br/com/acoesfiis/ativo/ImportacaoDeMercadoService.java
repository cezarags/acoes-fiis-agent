package br.com.acoesfiis.ativo;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Porta de entrada pública do módulo {@code ativo} para dados que chegam de fontes
 * automáticas (o módulo {@code coleta}).
 *
 * <p>Por que não reaproveitar {@link MercadoService}? Porque a semântica é outra:
 * <ul>
 *   <li>Na API manual, gravar uma cotação que já existe é um <b>erro do usuário</b>
 *       (HTTP 409), e ele precisa saber.</li>
 *   <li>Na coleta automática, buscar de novo um pregão que já está salvo é
 *       <b>normal</b>: o job roda todo dia pedindo os últimos 5 pregões, justamente
 *       para recuperar dias perdidos. Aqui a operação precisa ser <b>idempotente</b>:
 *       rodar uma ou dez vezes deixa o banco no mesmo estado.</li>
 * </ul>
 *
 * <p>Os métodos devolvem {@code true} quando gravaram algo novo e {@code false} quando o
 * dado já existia, para o chamador poder contar e registrar no log.
 */
@Service
public class ImportacaoDeMercadoService {

    private final AtivoService ativoService;
    private final CotacaoRepository cotacaoRepository;
    private final ProventoRepository proventoRepository;

    ImportacaoDeMercadoService(AtivoService ativoService, CotacaoRepository cotacaoRepository,
                               ProventoRepository proventoRepository) {
        this.ativoService = ativoService;
        this.cotacaoRepository = cotacaoRepository;
        this.proventoRepository = proventoRepository;
    }

    /**
     * Grava o candle diário se ainda não existir cotação do ativo naquele pregão.
     *
     * @throws br.com.acoesfiis.shared.exception.RegraDeNegocioException se o candle for
     *     incoerente (mínima acima da máxima etc.): dado ruim da fonte não entra no banco.
     */
    @Transactional
    public boolean importarCotacaoDiaria(String ticker, LocalDate dataPregao, BigDecimal abertura,
                                         BigDecimal maxima, BigDecimal minima, BigDecimal fechamento,
                                         long volume, String fonte) {
        Ativo ativo = ativoService.buscarEntidade(Ticker.of(ticker));
        if (cotacaoRepository.existsByAtivoAndDataPregao(ativo, dataPregao)) {
            return false;
        }
        cotacaoRepository.save(
            new Cotacao(ativo, dataPregao, abertura, maxima, minima, fechamento, volume, fonte));
        return true;
    }

    /** Grava o provento se ainda não existir um do mesmo tipo com a mesma data-com. */
    @Transactional
    public boolean importarProvento(String ticker, TipoProvento tipo, BigDecimal valorPorCota,
                                    LocalDate dataCom, LocalDate dataPagamento, String fonte) {
        Ativo ativo = ativoService.buscarEntidade(Ticker.of(ticker));
        if (proventoRepository.existsByAtivoAndTipoAndDataCom(ativo, tipo, dataCom)) {
            return false;
        }
        proventoRepository.save(new Provento(ativo, tipo, valorPorCota, dataCom, dataPagamento, fonte));
        return true;
    }
}
