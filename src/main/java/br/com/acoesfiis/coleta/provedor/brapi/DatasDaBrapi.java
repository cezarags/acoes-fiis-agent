package br.com.acoesfiis.coleta.provedor.brapi;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Converte as datas da brapi em {@link LocalDate} do calendário da B3.
 *
 * <p>Fuso horário é a armadilha clássica aqui. A brapi publica "dia 01/10" de dois jeitos:
 * <ul>
 *   <li>proventos (de ações e de FIIs): {@code "2026-10-01T03:00:00.000Z"}, ou seja,
 *       meia-noite de Brasília escrita em UTC. Convertendo o <i>instante</i> para
 *       America/Sao_Paulo, temos 01/10. Se pegássemos só os 10 primeiros caracteres daria
 *       certo também, mas por acaso;</li>
 *   <li>data de referência dos indicadores de FIIs: {@code "2026-10-01 00:00:00+00"},
 *       meia-noite em UTC. Se convertêssemos esse instante para Brasília, viraria 30/09
 *       às 21h, <b>um dia antes</b>. Aqui a data correta é a parte de data do texto.</li>
 * </ul>
 * Conferido em respostas reais em 28/11/2026. A documentação antiga mostrava o segundo
 * formato também nos proventos de FIIs; por isso aceitamos os dois em qualquer campo.
 *
 * Errar a data-com por um dia é grave: muda quem tem direito ao provento.
 */
final class DatasDaBrapi {

    static final ZoneId FUSO_B3 = ZoneId.of("America/Sao_Paulo");

    private DatasDaBrapi() {
    }

    /** Aceita os dois formatos acima; {@code null} ou vazio viram {@code null}. */
    static LocalDate paraData(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        if (texto.indexOf('T') > 0) {
            return Instant.parse(texto).atZone(FUSO_B3).toLocalDate();
        }
        return LocalDate.parse(texto.substring(0, 10));
    }

    /** Candles vêm em segundos desde 1970 (UTC), marcando o início do pregão. */
    static LocalDate deEpoch(long segundos) {
        return Instant.ofEpochSecond(segundos).atZone(FUSO_B3).toLocalDate();
    }
}
