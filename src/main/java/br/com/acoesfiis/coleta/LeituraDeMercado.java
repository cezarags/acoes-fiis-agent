package br.com.acoesfiis.coleta;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leitura pública dos dados coletados, para outros módulos (hoje, o preço-teto).
 *
 * <p>Mesmo princípio do {@code MercadoService}: as entidades e os repositórios
 * continuam package-private, e quem está fora do pacote recebe records imutáveis. O
 * módulo coleta pode mudar o seu mapeamento sem quebrar ninguém.
 */
@Service
@Transactional(readOnly = true)
public class LeituraDeMercado {

    private final CotacaoIntradiariaRepository cotacoes;
    private final IndicadorFundamentalistaRepository indicadores;

    LeituraDeMercado(CotacaoIntradiariaRepository cotacoes, IndicadorFundamentalistaRepository indicadores) {
        this.cotacoes = cotacoes;
        this.indicadores = indicadores;
    }

    /** Preço coletado durante o pregão mais recente, se houver algum. */
    public Optional<PrecoIntradiario> ultimoPrecoIntradiario(Long ativoId) {
        return cotacoes.findFirstByAtivoIdOrderByMomentoCotacaoDesc(ativoId)
            .map(c -> new PrecoIntradiario(c.getPreco(), c.getMomentoCotacao(), c.getFonte()));
    }

    /** LPA e VPA da coleta mais recente. Cada um pode ser nulo: a fonte nem sempre informa. */
    public Optional<IndicadoresPorAcao> indicadoresPorAcaoMaisRecentes(Long ativoId) {
        return indicadores.findFirstByAtivoIdOrderByDataReferenciaDescIdDesc(ativoId)
            .map(i -> new IndicadoresPorAcao(i.getDataReferencia(), i.getLucroPorAcao(),
                i.getValorPatrimonialPorAcao(), i.getFonte()));
    }

    /** Preço de um negócio durante o pregão, com o instante informado pela fonte. */
    public record PrecoIntradiario(BigDecimal preco, Instant momento, String fonte) {
    }

    /**
     * @param lucroPorAcao            LPA; nulo se a fonte não informou
     * @param valorPatrimonialPorAcao VPA; nulo se a fonte não informou
     */
    public record IndicadoresPorAcao(LocalDate dataReferencia, BigDecimal lucroPorAcao,
                                     BigDecimal valorPatrimonialPorAcao, String fonte) {
    }
}
