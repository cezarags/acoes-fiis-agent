package br.com.acoesfiis.precoteto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Evento publicado quando um ativo vira oportunidade pela <b>primeira vez</b> num pregão.
 *
 * <p>Ninguém escuta ainda. Ele existe para o próximo módulo (alertas por e-mail,
 * Telegram...) se pendurar aqui sem que este módulo saiba que ele existe: é o
 * desacoplamento de <i>event-driven</i>, só que dentro do mesmo processo. Quem escutar
 * deve usar {@code @TransactionalEventListener}, para só reagir depois do commit (não
 * queremos mandar um alerta de algo que sofreu rollback).
 */
public record OportunidadeDetectada(String ticker, LocalDate dataPregao, BigDecimal preco, BigDecimal precoTeto,
                                    MetodoDeValuation metodo, BigDecimal margemPercentual, List<String> alertas) {

    public OportunidadeDetectada {
        alertas = List.copyOf(alertas);
    }
}
