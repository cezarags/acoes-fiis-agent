package br.com.acoesfiis.coleta;

import br.com.acoesfiis.ativo.Ticker;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.coleta.provedor.CandleDiario;
import br.com.acoesfiis.coleta.provedor.CotacaoInstantanea;
import br.com.acoesfiis.coleta.provedor.FalhaNoProvedorException;
import br.com.acoesfiis.coleta.provedor.IndicadoresColetados;
import br.com.acoesfiis.coleta.provedor.ProvedorDeDadosDeMercado;
import br.com.acoesfiis.coleta.provedor.ProventoColetado;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Implementação falsa da porta, programável pelo teste. É a recompensa de ter uma porta:
 * testamos jobs e banco sem HTTP nenhum, e o teste diz exatamente o que a "fonte" responde.
 */
class ProvedorFalso implements ProvedorDeDadosDeMercado {

    final Map<String, CotacaoInstantanea> cotacoes = new HashMap<>();
    final Map<String, List<CandleDiario>> candles = new HashMap<>();
    final Map<String, List<ProventoColetado>> proventos = new HashMap<>();
    final Map<String, IndicadoresColetados> indicadores = new HashMap<>();
    final Map<String, RuntimeException> falhas = new HashMap<>();
    final List<String> chamadas = new ArrayList<>();

    void limpar() {
        cotacoes.clear();
        candles.clear();
        proventos.clear();
        indicadores.clear();
        falhas.clear();
        chamadas.clear();
    }

    @Override
    public String nome() {
        return "fonte-falsa";
    }

    @Override
    public Optional<CotacaoInstantanea> cotacaoAtual(Ticker ticker) {
        registrar(ticker);
        return Optional.ofNullable(cotacoes.get(ticker.valor()));
    }

    @Override
    public List<CandleDiario> historicoRecente(Ticker ticker, int dias) {
        registrar(ticker);
        return candles.getOrDefault(ticker.valor(), List.of());
    }

    @Override
    public List<ProventoColetado> proventos(Ticker ticker, TipoAtivo tipo, LocalDate desde) {
        registrar(ticker);
        return proventos.getOrDefault(ticker.valor(), List.of());
    }

    @Override
    public Optional<IndicadoresColetados> indicadores(Ticker ticker) {
        registrar(ticker);
        return Optional.ofNullable(indicadores.get(ticker.valor()));
    }

    private void registrar(Ticker ticker) {
        chamadas.add(ticker.valor());
        RuntimeException falha = falhas.get(ticker.valor());
        if (falha != null) {
            throw falha;
        }
    }

    static FalhaNoProvedorException foraDoAr() {
        return new FalhaNoProvedorException("fonte fora do ar", true);
    }
}
