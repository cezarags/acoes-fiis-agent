package br.com.acoesfiis.ativo;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Visão pública do preço de fechamento de um pregão, para outros módulos. */
public record CotacaoResumo(LocalDate dataPregao, BigDecimal fechamento) {

    static CotacaoResumo de(Cotacao cotacao) {
        return new CotacaoResumo(cotacao.getDataPregao(), cotacao.getFechamento());
    }
}
