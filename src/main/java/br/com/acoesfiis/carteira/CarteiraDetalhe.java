package br.com.acoesfiis.carteira;

import br.com.acoesfiis.ativo.ControleEstatal;
import br.com.acoesfiis.ativo.TipoAtivo;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * O que a API devolve sobre uma carteira. Montado dentro da transação, já com os dados
 * dos ativos, para que nenhum carregamento LAZY aconteça fora dela.
 *
 * <p>Os valores são de <b>custo</b> (o que foi pago), não de mercado: o valor atual
 * depende de cotações confiáveis, que entram com o módulo de coleta de dados.
 */
public record CarteiraDetalhe(Long id, String nome, Instant criadaEm, BigDecimal custoTotal,
                              List<Item> posicoes) {

    public record Item(String ticker, String nome, TipoAtivo tipo, ControleEstatal controleEstatal,
                       List<String> alertas, long quantidade, BigDecimal precoMedio, BigDecimal custoTotal) {
    }
}
