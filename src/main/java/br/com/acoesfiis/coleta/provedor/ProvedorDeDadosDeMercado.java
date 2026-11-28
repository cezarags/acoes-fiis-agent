package br.com.acoesfiis.coleta.provedor;

import br.com.acoesfiis.ativo.Ticker;
import br.com.acoesfiis.ativo.TipoAtivo;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * <b>Porta</b> (no sentido da Arquitetura Hexagonal) para qualquer fonte de dados de
 * mercado: brapi, Yahoo, arquivos da B3, dados abertos da CVM...
 *
 * <p>O resto do sistema conversa só com esta interface e com os records deste pacote,
 * nunca com o JSON de um fornecedor. Trocar de fonte, ou combinar duas, vira escrever
 * uma nova implementação (um <b>adaptador</b>), sem tocar nos jobs nem no banco.
 *
 * <p><b>Consultas em lote.</b> Os métodos por ativo recebem uma lista de tickers e
 * devolvem um {@link Map}. Uma chamada HTTP com {@code symbols=PETR4,VALE3} gasta uma
 * requisição da cota em vez de duas. Quantos tickers cabem numa chamada depende do plano
 * contratado ({@link #ativosPorRequisicao()}); quem chama divide a lista em lotes desse
 * tamanho, e assim uma falha derruba só um lote, e não a coleta inteira.
 *
 * <p>Contrato de erros, igual para toda implementação:
 * <ul>
 *   <li>"não há dado" é resposta normal: o ticker simplesmente não aparece no mapa;</li>
 *   <li>falha de comunicação vira uma subclasse de {@link FalhaNoProvedorException},
 *       que diz se vale a pena tentar de novo ({@link FalhaNoProvedorException#temporaria()}).</li>
 * </ul>
 */
public interface ProvedorDeDadosDeMercado {

    /** Nome gravado na coluna {@code fonte} de tudo que este provedor trouxer. */
    String nome();

    /** Quantos tickers a fonte aceita numa única chamada (depende do plano). Sempre {@code >= 1}. */
    int ativosPorRequisicao();

    /** Último preço conhecido de cada ativo (pode ter atraso, conforme o plano da fonte). */
    Map<Ticker, CotacaoInstantanea> cotacoesAtuais(List<Ticker> tickers);

    /** Candles diários (OHLC) dos pregões mais recentes, do mais antigo ao mais novo. */
    Map<Ticker, List<CandleDiario>> historicoRecente(List<Ticker> tickers, int dias);

    /** Proventos com data-com a partir de {@code desde}. Todos os tickers devem ser do mesmo tipo. */
    Map<Ticker, List<ProventoColetado>> proventos(List<Ticker> tickers, TipoAtivo tipo, LocalDate desde);

    /** Indicadores fundamentalistas atuais de ações (P/L, P/VP, DY...). */
    Map<Ticker, IndicadoresColetados> indicadores(List<Ticker> tickers);

    /** DRE e balanço anuais de ações, já reduzidos ao que o filtro de qualidade usa. */
    Map<Ticker, List<DemonstrativoColetado>> demonstrativosAnuais(List<Ticker> tickers);

    /** Indicadores de FIIs (valor patrimonial por cota, P/VP, DY), do informe mensal à CVM. */
    Map<Ticker, IndicadoresDeFiiColetados> indicadoresDeFii(List<Ticker> tickers);

    /** Cotação atual de pares de moedas no formato {@code ORIGEM-DESTINO}, como {@code USD-BRL}. */
    List<CotacaoDeCambio> cambio(List<String> pares);

    /** Último valor de séries macroeconômicas, como {@code selic} e {@code ipca}. */
    List<ValorMacroeconomico> indicadoresMacro(List<String> series);
}
