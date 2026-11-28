package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.TipoAtivo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Evento publicado quando um ativo vira oportunidade pela <b>primeira vez</b> num pregão.
 *
 * <p>O módulo {@code alerta} escuta este evento sem que este módulo saiba que ele existe:
 * é o desacoplamento de <i>event-driven</i>, só que dentro do mesmo processo. Quem escuta
 * usa {@code @TransactionalEventListener}, para só reagir depois do commit (não queremos
 * mandar um alerta de algo que sofreu rollback).
 *
 * <p>O evento carrega tudo o que o alerta precisa mostrar (<i>event-carried state
 * transfer</i>): quem escuta não precisa voltar a consultar este módulo.
 *
 * @param alertas            riscos que o filtro de qualidade apontou (ex.: controle estatal)
 * @param criteriosAprovados descrição dos critérios de qualidade em que o ativo passou
 */
public record OportunidadeDetectada(String ticker, TipoAtivo tipo, LocalDate dataPregao, BigDecimal preco,
                                    BigDecimal precoTeto, MetodoDeValuation metodo, BigDecimal margemPercentual,
                                    List<String> alertas, List<String> criteriosAprovados) {

    public OportunidadeDetectada {
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(dataPregao, "dataPregao");
        alertas = List.copyOf(alertas);
        criteriosAprovados = List.copyOf(criteriosAprovados);
    }
}
