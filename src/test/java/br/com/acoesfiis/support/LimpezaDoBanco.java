package br.com.acoesfiis.support;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Apaga os dados de negócio entre testes de integração.
 *
 * <p>Os testes compartilham o mesmo banco (o Spring reaproveita o contexto e o
 * container entre classes, o que deixa a suíte muito mais rápida). Sem limpeza, um
 * teste veria dados de outro e o resultado dependeria da ordem de execução: o
 * clássico "teste que falha só às vezes".
 */
public final class LimpezaDoBanco {

    private LimpezaDoBanco() {
    }

    public static void limpar(JdbcTemplate jdbc) {
        jdbc.execute("TRUNCATE alerta_enviado, oportunidade, preco_teto, cotacao_cambio, indicador_macro, cotacao_intradiaria, indicador_fundamentalista, perfil_de_analise, demonstrativo_anual, "
            + "indicador_fii, posicao, carteira, provento, cotacao, ativo RESTART IDENTITY CASCADE");
    }
}
