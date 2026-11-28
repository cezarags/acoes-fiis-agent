package br.com.acoesfiis.coleta;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuração geral da coleta ({@code coleta.*}).
 *
 * @param agendamentoHabilitado liga os jobs. Desligado nos testes, para nenhum teste
 *     disparar uma chamada real à internet só porque rodou às 10h15 de uma terça.
 * @param feriados dias sem pregão na B3 (além de sábados e domingos), no formato ISO
 *     {@code 2026-12-25}. Lidos como texto e convertidos em {@link ColetaConfig}, para
 *     o formato não depender de configuração de locale do conversor do Spring.
 */
@ConfigurationProperties("coleta")
record ColetaProperties(
    @DefaultValue("false") boolean agendamentoHabilitado,
    @DefaultValue List<String> feriados) {
}
