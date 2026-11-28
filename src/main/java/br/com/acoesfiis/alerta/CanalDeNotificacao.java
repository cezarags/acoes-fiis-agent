package br.com.acoesfiis.alerta;

/**
 * <b>Porta</b> de saída para entregar um alerta ao usuário (arquitetura hexagonal).
 *
 * <p>O {@link DespachanteDeAlertas} só conhece esta interface. Telegram e e-mail são
 * <b>adaptadores</b> que a implementam. Para criar um canal novo (WhatsApp, push, Slack),
 * basta escrever mais um adaptador e registrá-lo como bean: nenhuma linha da regra de
 * deduplicação, do retry ou do registro no banco muda (princípio aberto/fechado).
 *
 * <p>O contrato de erro faz parte da porta: o adaptador traduz qualquer falha da
 * tecnologia (HTTP, SMTP) para {@link FalhaNoEnvioException}, dizendo se ela é
 * temporária (vale tentar de novo) ou permanente (token errado, destinatário inválido).
 */
public interface CanalDeNotificacao {

    /** Nome estável do canal, gravado no banco (ex.: {@code TELEGRAM}). */
    String nome();

    /**
     * Entrega a mensagem. Retorna normalmente só se o serviço externo confirmou o envio.
     *
     * @throws FalhaNoEnvioException se não foi possível entregar
     */
    void enviar(MensagemDeAlerta mensagem);
}
