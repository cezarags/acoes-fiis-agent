package br.com.acoesfiis.coleta;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leitura pública dos dados coletados, para outros módulos (preço-teto e, no futuro, a IA analista).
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
    private final CotacaoCambioRepository cambio;
    private final IndicadorMacroRepository macro;

    LeituraDeMercado(CotacaoIntradiariaRepository cotacoes, IndicadorFundamentalistaRepository indicadores,
                     CotacaoCambioRepository cambio, IndicadorMacroRepository macro) {
        this.cotacoes = cotacoes;
        this.indicadores = indicadores;
        this.cambio = cambio;
        this.macro = macro;
    }

    /** Cotação mais recente de um par de moedas, como {@code USD-BRL}. */
    public Optional<Cambio> ultimoCambio(String par) {
        return cambio.findFirstByParOrderByMomentoCotacaoDesc(par)
            .map(c -> new Cambio(c.getPar(), c.getCompra(), c.getVenda(), c.getMomentoCotacao(), c.getFonte()));
    }

    /** Valor mais recente de uma série macro, como {@code selic}. Atenção à unidade. */
    public Optional<Macro> ultimoIndicadorMacro(String serie) {
        return macro.findFirstBySerieOrderByDataReferenciaDesc(serie)
            .map(m -> new Macro(m.getSerie(), m.getDataReferencia(), m.getValor(), m.getUnidade(), m.getFonte()));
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

    public record Cambio(String par, BigDecimal compra, BigDecimal venda, Instant momento, String fonte) {
    }

    /** @param unidade como a fonte informa: percentPerYear, percentPerMonth, index... */
    public record Macro(String serie, LocalDate dataReferencia, BigDecimal valor, String unidade, String fonte) {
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
