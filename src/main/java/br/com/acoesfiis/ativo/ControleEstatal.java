package br.com.acoesfiis.ativo;

import java.util.Optional;

/**
 * Quanto o governo pode interferir diretamente na gestão do ativo.
 *
 * <p>Existe porque interferência estatal é um risco específico do mercado brasileiro:
 * a empresa pode ser usada para política pública (preço de combustível, crédito
 * subsidiado, tarifa congelada) em prejuízo do acionista minoritário.
 *
 * <p>O valor é informado no cadastro, nunca deduzido pelo sistema: a composição
 * acionária muda (privatizações, ofertas) e não temos ainda uma fonte oficial
 * integrada para confirmá-la. Ver a regra do projeto "não inventar dados".
 */
public enum ControleEstatal {

    /** Sem participação relevante do governo na gestão. */
    PRIVADO(null),

    /**
     * O governo não controla, mas influencia: participação relevante, ação preferencial
     * de classe especial (golden share), direito de veto ou indicação de conselheiros.
     */
    INFLUENCIA_ESTATAL("O governo tem influência relevante neste ativo (participação, golden share ou veto). "
        + "Decisões podem atender a interesses políticos além do retorno ao acionista."),

    /** União, estado ou município é o acionista controlador (estatal ou economia mista). */
    CONTROLE_ESTATAL("Ativo controlado pelo governo. Há risco de interferência direta na gestão, "
        + "em preços, investimentos e distribuição de dividendos.");

    private final String alerta;

    ControleEstatal(String alerta) {
        this.alerta = alerta;
    }

    /** Mensagem de alerta a exibir ao usuário, se houver risco de interferência. */
    public Optional<String> alerta() {
        return Optional.ofNullable(alerta);
    }
}
