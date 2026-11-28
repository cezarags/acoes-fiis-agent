package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.qualidade.AtivoAprovado;
import br.com.acoesfiis.qualidade.ResultadoDoCriterio;
import br.com.acoesfiis.qualidade.Situacao;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compara a cotação atual com o teto vigente e registra as oportunidades.
 *
 * <p>A assinatura é a regra de negócio: {@code verificar(AtivoAprovado)}. Não há
 * {@code verificar(String ticker)}, então o compilador impede que um ativo reprovado
 * chegue até aqui.
 */
@Service
@Transactional(readOnly = true)
class OportunidadeService {

    private static final Logger log = LoggerFactory.getLogger(OportunidadeService.class);

    private final PrecoTetoService precoTetoService;
    private final CarregadorDeInsumos carregador;
    private final AvaliadorDeOportunidade avaliador;
    private final OportunidadeRepository repository;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;

    OportunidadeService(PrecoTetoService precoTetoService, CarregadorDeInsumos carregador,
                        AvaliadorDeOportunidade avaliador, OportunidadeRepository repository,
                        ApplicationEventPublisher eventos, Clock relogio) {
        this.precoTetoService = precoTetoService;
        this.carregador = carregador;
        this.avaliador = avaliador;
        this.repository = repository;
        this.eventos = eventos;
        this.relogio = relogio;
    }

    /** Avalia sem gravar nada. */
    AvaliacaoDeOportunidade avaliar(AtivoAprovado ativo) {
        return avaliador.avaliar(ativo.ticker(), ativo.avaliacao().tipo(), ativo.avaliacao().alertas(),
            precoTetoService.vigente(ativo), carregador.cotacaoAtual(ativo), LocalDate.now(relogio));
    }

    /**
     * Avalia e, se for oportunidade, registra (uma por ativo por pregão). Na primeira vez
     * do pregão publica {@link OportunidadeDetectada}; nas seguintes só atualiza o preço,
     * para o módulo de alertas não disparar a cada 15 minutos.
     */
    @Transactional
    AvaliacaoDeOportunidade verificar(AtivoAprovado ativo) {
        AvaliacaoDeOportunidade avaliacao = avaliar(ativo);
        if (!avaliacao.oportunidade()) {
            return avaliacao;
        }
        repository.findByAtivoIdAndDataPregao(ativo.ativoId(), avaliacao.dataPregao())
            .ifPresentOrElse(
                existente -> existente.atualizarCom(avaliacao, relogio.instant()),
                () -> {
                    repository.save(new Oportunidade(ativo, avaliacao, relogio.instant()));
                    log.info("Oportunidade: {}", avaliacao.motivo());
                    eventos.publishEvent(new OportunidadeDetectada(avaliacao.ticker(), ativo.avaliacao().tipo(),
                        avaliacao.dataPregao(), avaliacao.preco(), avaliacao.precoTeto(), avaliacao.metodo(),
                        avaliacao.margemPercentual(), avaliacao.alertas(), criteriosAprovados(ativo)));
                });
        return avaliacao;
    }

    private static List<String> criteriosAprovados(AtivoAprovado ativo) {
        return ativo.avaliacao().criterios().stream()
            .filter(criterio -> criterio.situacao() == Situacao.APROVADO)
            .map(ResultadoDoCriterio::descricao)
            .toList();
    }

    List<Oportunidade> listarDesde(LocalDate desde) {
        return repository.findByDataPregaoGreaterThanEqualOrderByDataPregaoDescMargemPercentualDesc(desde);
    }
}
