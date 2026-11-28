package br.com.acoesfiis.alerta;

/** Situação de um alerta registrado. Gravado pelo nome no banco. */
public enum StatusDoAlerta {
    /** Reservado, envio em andamento. Se ficar assim, a aplicação caiu no meio do envio. */
    PENDENTE,
    /** O canal confirmou a entrega. */
    ENVIADO,
    /** Todas as tentativas falharam (ou a falha era permanente). */
    FALHOU,
    /** Não enviado de propósito: o mesmo ativo já foi alertado neste canal há pouco tempo. */
    SUPRIMIDO
}
