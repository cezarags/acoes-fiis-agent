package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.ProventoResumo;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.coleta.LeituraDeMercado.IndicadoresPorAcao;
import br.com.acoesfiis.qualidade.ValorPatrimonialPorCota;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Tudo o que os métodos de preço-teto precisam, já carregado do banco.
 *
 * <p>É o mesmo desenho do {@code DadosDoAtivo} do filtro de qualidade: os métodos
 * recebem este objeto e não acessam banco nem relógio. Viram funções puras, testáveis
 * com números escritos à mão, sem Spring.
 *
 * @param proventos         proventos com data-com na janela da média de dividendos
 * @param fundamentos       LPA e VPA da coleta mais recente (só ações)
 * @param valorPatrimonial  VP por cota mais recente (só FIIs)
 * @param hoje              data do cálculo, vinda do {@link java.time.Clock}
 */
record InsumosDoAtivo(Long ativoId, String ticker, TipoAtivo tipo, List<ProventoResumo> proventos,
                      Optional<IndicadoresPorAcao> fundamentos, Optional<ValorPatrimonialPorCota> valorPatrimonial,
                      LocalDate hoje) {

    InsumosDoAtivo {
        Objects.requireNonNull(ativoId, "ativoId");
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(fundamentos, "fundamentos");
        Objects.requireNonNull(valorPatrimonial, "valorPatrimonial");
        Objects.requireNonNull(hoje, "hoje");
        proventos = List.copyOf(proventos);
    }
}
