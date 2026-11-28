package br.com.acoesfiis.ativo;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Visão pública e imutável de um provento, para outros módulos (ex.: o filtro de
 * qualidade verifica se o ativo paga dividendos de forma constante).
 *
 * <p>A entidade {@link Provento} continua package-private: quem está fora do módulo
 * recebe só os dados, nunca o objeto gerenciado pelo JPA.
 */
public record ProventoResumo(TipoProvento tipo, BigDecimal valorPorCota, LocalDate dataCom,
                             LocalDate dataPagamento) {

    static ProventoResumo de(Provento provento) {
        return new ProventoResumo(provento.getTipo(), provento.getValorPorCota(), provento.getDataCom(),
            provento.getDataPagamento());
    }
}
