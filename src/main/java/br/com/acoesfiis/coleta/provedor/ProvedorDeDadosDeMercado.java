package br.com.acoesfiis.coleta.provedor;

import br.com.acoesfiis.ativo.Ticker;
import br.com.acoesfiis.ativo.TipoAtivo;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * <b>Porta</b> (no sentido da Arquitetura Hexagonal) para qualquer fonte de dados de
 * mercado: brapi, Yahoo, arquivos da B3, dados abertos da CVM...
 *
 * <p>O resto do sistema conversa só com esta interface e com os records deste pacote,
 * nunca com o JSON de um fornecedor. Trocar de fonte, ou combinar duas, vira escrever
 * uma nova implementação (um <b>adaptador</b>), sem tocar nos jobs nem no banco.
 *
 * <p>Contrato de erros, igual para toda implementação:
 * <ul>
 *   <li>"não há dado" é resposta normal: {@link Optional#empty()} ou lista vazia;</li>
 *   <li>falha de comunicação vira uma subclasse de {@link FalhaNoProvedorException},
 *       que diz se vale a pena tentar de novo ({@link FalhaNoProvedorException#temporaria()}).</li>
 * </ul>
 */
public interface ProvedorDeDadosDeMercado {

    /** Nome gravado na coluna {@code fonte} de tudo que este provedor trouxer. */
    String nome();

    /** Último preço conhecido (pode ter atraso, conforme o plano da fonte). */
    Optional<CotacaoInstantanea> cotacaoAtual(Ticker ticker);

    /** Candles diários (OHLC) dos pregões mais recentes, do mais antigo ao mais novo. */
    List<CandleDiario> historicoRecente(Ticker ticker, int dias);

    /** Proventos com data-com a partir de {@code desde}. */
    List<ProventoColetado> proventos(Ticker ticker, TipoAtivo tipo, LocalDate desde);

    /** Indicadores fundamentalistas atuais (P/L, P/VP, DY...). */
    Optional<IndicadoresColetados> indicadores(Ticker ticker);
}
