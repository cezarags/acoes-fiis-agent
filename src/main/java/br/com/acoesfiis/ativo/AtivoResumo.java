package br.com.acoesfiis.ativo;

import java.util.List;

/**
 * Visão pública e imutável de um ativo: é o que os outros módulos (carteira, valuation...)
 * recebem. É o "contrato" do módulo {@code ativo} com o resto do sistema.
 *
 * <p>{@code alertas} é derivado (não fica no banco): hoje vem só de
 * {@link ControleEstatal}, mas é uma lista para acomodar outros riscos no futuro
 * (liquidez baixa, recuperação judicial...) sem mudar o contrato.
 */
public record AtivoResumo(Long id, String ticker, String nome, TipoAtivo tipo,
                          ControleEstatal controleEstatal, List<String> alertas) {

    public AtivoResumo(Long id, String ticker, String nome, TipoAtivo tipo, ControleEstatal controleEstatal) {
        this(id, ticker, nome, tipo, controleEstatal, controleEstatal.alerta().stream().toList());
    }

    public AtivoResumo {
        alertas = List.copyOf(alertas);
    }
}
