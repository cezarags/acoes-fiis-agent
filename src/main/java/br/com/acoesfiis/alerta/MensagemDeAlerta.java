package br.com.acoesfiis.alerta;

import java.util.Objects;

/**
 * O que será entregue, já redigido e independente de canal.
 *
 * <p>Texto puro de propósito: Telegram (sem {@code parse_mode}) e e-mail em texto
 * mostram igual, e não corremos o risco de um caractere como {@code <} ou {@code _}
 * vindo de um motivo do filtro quebrar a formatação HTML/Markdown do Telegram.
 *
 * @param assunto linha curta (assunto do e-mail)
 * @param corpo   o texto completo
 */
public record MensagemDeAlerta(String assunto, String corpo) {

    public MensagemDeAlerta {
        Objects.requireNonNull(assunto, "assunto");
        Objects.requireNonNull(corpo, "corpo");
        if (assunto.isBlank() || corpo.isBlank()) {
            throw new IllegalArgumentException("A mensagem precisa de assunto e corpo.");
        }
    }
}
