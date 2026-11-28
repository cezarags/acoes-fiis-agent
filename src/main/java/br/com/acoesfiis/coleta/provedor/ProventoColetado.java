package br.com.acoesfiis.coleta.provedor;

import br.com.acoesfiis.ativo.TipoProvento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Provento como veio da fonte, já traduzido para o vocabulário do nosso domínio.
 *
 * @param dataPagamento pode ser nula: proventos são anunciados antes de a data ser definida.
 */
public record ProventoColetado(TipoProvento tipo, BigDecimal valorPorCota, LocalDate dataCom,
                               LocalDate dataPagamento) {

    public ProventoColetado {
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(valorPorCota, "valorPorCota");
        Objects.requireNonNull(dataCom, "dataCom");
    }
}
