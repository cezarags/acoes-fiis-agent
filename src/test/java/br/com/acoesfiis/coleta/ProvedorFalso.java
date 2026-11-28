package br.com.acoesfiis.coleta;

import br.com.acoesfiis.ativo.Ticker;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.coleta.provedor.CandleDiario;
import br.com.acoesfiis.coleta.provedor.CotacaoDeCambio;
import br.com.acoesfiis.coleta.provedor.CotacaoInstantanea;
import br.com.acoesfiis.coleta.provedor.DemonstrativoColetado;
import br.com.acoesfiis.coleta.provedor.FalhaNoProvedorException;
import br.com.acoesfiis.coleta.provedor.IndicadoresColetados;
import br.com.acoesfiis.coleta.provedor.IndicadoresDeFiiColetados;
import br.com.acoesfiis.coleta.provedor.ProvedorDeDadosDeMercado;
import br.com.acoesfiis.coleta.provedor.ProventoColetado;
import br.com.acoesfiis.coleta.provedor.ValorMacroeconomico;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Implementação falsa da porta, programável pelo teste. É a recompensa de ter uma porta:
 * testamos jobs e banco sem HTTP nenhum, e o teste diz exatamente o que a "fonte" responde.
 *
 * <p>{@link #lotes} guarda cada chamada (a lista de tickers de cada uma), para o teste
 * verificar quantas requisições a coleta gastaria. Uma falha programada para um ticker
 * derruba o lote inteiro em que ele estiver, como aconteceria com a API real.
 */
class ProvedorFalso implements ProvedorDeDadosDeMercado {

    int ativosPorRequisicao = 1;
    final Map<String, CotacaoInstantanea> cotacoes = new HashMap<>();
    final Map<String, List<CandleDiario>> candles = new HashMap<>();
    final Map<String, List<ProventoColetado>> proventos = new HashMap<>();
    final Map<String, IndicadoresColetados> indicadores = new HashMap<>();
    final Map<String, List<DemonstrativoColetado>> demonstrativos = new HashMap<>();
    final Map<String, IndicadoresDeFiiColetados> indicadoresDeFii = new HashMap<>();
    final List<CotacaoDeCambio> cambio = new ArrayList<>();
    final List<ValorMacroeconomico> macro = new ArrayList<>();
    final Map<String, RuntimeException> falhas = new HashMap<>();
    RuntimeException falhaGeral;
    final List<List<String>> lotes = new ArrayList<>();

    void limpar() {
        ativosPorRequisicao = 1;
        cotacoes.clear();
        candles.clear();
        proventos.clear();
        indicadores.clear();
        demonstrativos.clear();
        indicadoresDeFii.clear();
        cambio.clear();
        macro.clear();
        falhas.clear();
        falhaGeral = null;
        lotes.clear();
    }

    /** Todos os tickers consultados, na ordem, achatando os lotes. */
    List<String> chamadas() {
        return lotes.stream().flatMap(List::stream).toList();
    }

    @Override
    public String nome() {
        return "fonte-falsa";
    }

    @Override
    public int ativosPorRequisicao() {
        return ativosPorRequisicao;
    }

    @Override
    public Map<Ticker, CotacaoInstantanea> cotacoesAtuais(List<Ticker> tickers) {
        return responder(tickers, cotacoes);
    }

    @Override
    public Map<Ticker, List<CandleDiario>> historicoRecente(List<Ticker> tickers, int dias) {
        return responder(tickers, candles);
    }

    @Override
    public Map<Ticker, List<ProventoColetado>> proventos(List<Ticker> tickers, TipoAtivo tipo, LocalDate desde) {
        return responder(tickers, proventos);
    }

    @Override
    public Map<Ticker, IndicadoresColetados> indicadores(List<Ticker> tickers) {
        return responder(tickers, indicadores);
    }

    @Override
    public Map<Ticker, List<DemonstrativoColetado>> demonstrativosAnuais(List<Ticker> tickers) {
        return responder(tickers, demonstrativos);
    }

    @Override
    public Map<Ticker, IndicadoresDeFiiColetados> indicadoresDeFii(List<Ticker> tickers) {
        return responder(tickers, indicadoresDeFii);
    }

    @Override
    public List<CotacaoDeCambio> cambio(List<String> pares) {
        lancarFalhaGeral();
        return List.copyOf(cambio);
    }

    @Override
    public List<ValorMacroeconomico> indicadoresMacro(List<String> series) {
        lancarFalhaGeral();
        return List.copyOf(macro);
    }

    private <T> Map<Ticker, T> responder(List<Ticker> tickers, Map<String, T> dados) {
        lotes.add(tickers.stream().map(Ticker::valor).toList());
        for (Ticker ticker : tickers) {
            RuntimeException falha = falhas.get(ticker.valor());
            if (falha != null) {
                throw falha;
            }
        }
        Map<Ticker, T> resposta = new LinkedHashMap<>();
        for (Ticker ticker : tickers) {
            T dado = dados.get(ticker.valor());
            if (dado != null) {
                resposta.put(ticker, dado);
            }
        }
        return resposta;
    }

    private void lancarFalhaGeral() {
        if (falhaGeral != null) {
            throw falhaGeral;
        }
    }

    static FalhaNoProvedorException foraDoAr() {
        return new FalhaNoProvedorException("fonte fora do ar", true);
    }
}
