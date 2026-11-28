package br.com.acoesfiis.coleta.provedor.brapi;

import br.com.acoesfiis.ativo.Ticker;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.ativo.TipoProvento;
import br.com.acoesfiis.coleta.provedor.AcessoRecusadoException;
import br.com.acoesfiis.coleta.provedor.CandleDiario;
import br.com.acoesfiis.coleta.provedor.CotacaoDeCambio;
import br.com.acoesfiis.coleta.provedor.CotacaoInstantanea;
import br.com.acoesfiis.coleta.provedor.DemonstrativoColetado;
import br.com.acoesfiis.coleta.provedor.FalhaNoProvedorException;
import br.com.acoesfiis.coleta.provedor.IndicadoresColetados;
import br.com.acoesfiis.coleta.provedor.IndicadoresDeFiiColetados;
import br.com.acoesfiis.coleta.provedor.LimiteDeRequisicoesException;
import br.com.acoesfiis.coleta.provedor.ProvedorDeDadosDeMercado;
import br.com.acoesfiis.coleta.provedor.ProventoColetado;
import br.com.acoesfiis.coleta.provedor.ValorMacroeconomico;
import br.com.acoesfiis.coleta.resiliencia.LimitadorDeTaxa;
import br.com.acoesfiis.coleta.resiliencia.Retentativa;
import br.com.acoesfiis.shared.exception.DadoInvalidoException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

/**
 * <b>Adaptador</b> da porta {@link ProvedorDeDadosDeMercado} para a API v2 da brapi.dev.
 *
 * <p>Responsabilidades, e só elas:
 * <ol>
 *   <li>montar as requisições HTTP, com vários tickers por chamada ({@code symbols=A,B});</li>
 *   <li>traduzir o JSON da brapi para os records da porta;</li>
 *   <li>traduzir erros HTTP para as exceções da porta (temporária ou permanente);</li>
 *   <li>respeitar o limite de requisições e tentar de novo quando fizer sentido.</li>
 * </ol>
 * Não sabe nada de banco de dados nem de agendamento: isso é do {@code ColetaService}.
 *
 * <p>Rotas usadas (todas {@code GET}, todas v2):
 * <pre>
 *   cotação          /api/v2/stocks/quote            ações e FIIs
 *   histórico        /api/v2/stocks/historical       ações e FIIs
 *   proventos        /api/v2/stocks/dividends        ações
 *                    /api/v2/fii/dividends           FIIs
 *   indicadores      /api/v2/stocks/statistics       ações
 *   demonstrativos   /api/v2/stocks/income-statement + /api/v2/stocks/balance-sheet
 *   FIIs             /api/v2/fii/indicators
 *   câmbio           /api/v2/currency
 *   macro            /api/v2/macro/latest
 * </pre>
 *
 * <p>Planos da brapi (https://brapi.dev/pricing.md, 24/11/2026): o <b>gratuito</b> aceita
 * 1 ativo por requisição e não inclui proventos, demonstrativos, câmbio nem macro (HTTP
 * 403); o Startup aceita 10 ativos e inclui esses dados; o Pro aceita 20 e inclui os
 * dados detalhados de FIIs.
 */
public class BrapiProvedor implements ProvedorDeDadosDeMercado {

    static final String FONTE = "brapi.dev";

    private static final Logger log = LoggerFactory.getLogger(BrapiProvedor.class);
    private static final ObjectMapper JSON_DE_ERRO = new ObjectMapper();
    private static final int MAXIMO_DE_ATIVOS_DA_API = 20;

    private static final ParameterizedTypeReference<RespostasBrapi.Envelope<RespostasBrapi.DadosCotacao>> COTACAO =
        new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<RespostasBrapi.Envelope<RespostasBrapi.DadosHistorico>> HISTORICO =
        new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<RespostasBrapi.Envelope<RespostasBrapi.DadosDividendosAcao>>
        DIVIDENDOS_ACAO = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<RespostasBrapi.Envelope<RespostasBrapi.DadosEstatisticas>>
        ESTATISTICAS = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<RespostasBrapi.Envelope<List<RespostasBrapi.Dre>>> DRE =
        new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<RespostasBrapi.Envelope<List<RespostasBrapi.Balanco>>> BALANCO =
        new ParameterizedTypeReference<>() { };

    private final RestClient http;
    private final Retentativa retentativa;
    private final LimitadorDeTaxa limitador;
    private final Clock relogio;
    private final int ativosPorRequisicao;

    public BrapiProvedor(RestClient http, Retentativa retentativa, LimitadorDeTaxa limitador, Clock relogio,
                         int ativosPorRequisicao) {
        this.http = Objects.requireNonNull(http);
        this.retentativa = Objects.requireNonNull(retentativa);
        this.limitador = Objects.requireNonNull(limitador);
        this.relogio = Objects.requireNonNull(relogio);
        if (ativosPorRequisicao < 1 || ativosPorRequisicao > MAXIMO_DE_ATIVOS_DA_API) {
            throw new IllegalArgumentException(
                "ativosPorRequisicao deve estar entre 1 e %d: %d".formatted(MAXIMO_DE_ATIVOS_DA_API, ativosPorRequisicao));
        }
        this.ativosPorRequisicao = ativosPorRequisicao;
    }

    /**
     * Configura o {@link RestClient}: URL base, token e tradução de erros HTTP.
     * É estático para os testes montarem exatamente o mesmo cliente sobre um servidor falso.
     */
    public static RestClient criarRestClient(RestClient.Builder builder, BrapiProperties propriedades) {
        builder.baseUrl(propriedades.urlBase())
            .defaultStatusHandler(HttpStatusCode::isError, (requisicao, resposta) -> {
                throw traduzirErro(resposta);
            });
        if (propriedades.temToken()) {
            // Cabeçalho, e não ?token= na URL: URLs vão parar em logs de proxy e de acesso.
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + propriedades.token().strip());
        }
        return builder.build();
    }

    @Override
    public String nome() {
        return FONTE;
    }

    @Override
    public int ativosPorRequisicao() {
        return ativosPorRequisicao;
    }

    // ================================================================ ações e FIIs

    @Override
    public Map<Ticker, CotacaoInstantanea> cotacoesAtuais(List<Ticker> tickers) {
        return consultarRotaDeAcoes("cotação", tickers, COTACAO,
            (uri, simbolos) -> uri.path("/api/v2/stocks/quote").queryParam("symbols", simbolos).build(),
            BrapiProvedor::paraCotacao);
    }

    @Override
    public Map<Ticker, List<CandleDiario>> historicoRecente(List<Ticker> tickers, int dias) {
        LocalDate hoje = LocalDate.now(relogio.withZone(DatasDaBrapi.FUSO_B3));
        return consultarRotaDeAcoes("histórico", tickers, HISTORICO,
            (uri, simbolos) -> uri.path("/api/v2/stocks/historical")
                .queryParam("symbols", simbolos)
                .queryParam("interval", "1d")
                .queryParam("startDate", hoje.minusDays(dias))
                .queryParam("endDate", hoje)
                .queryParam("sortOrder", "asc")
                .build(),
            (ticker, dados) -> Optional.of(paraCandles(dados)).filter(lista -> !lista.isEmpty()));
    }

    @Override
    public Map<Ticker, List<ProventoColetado>> proventos(List<Ticker> tickers, TipoAtivo tipo, LocalDate desde) {
        // A brapi separa proventos de ações e de FIIs em rotas e formatos diferentes;
        // mandar um FII para a rota de ações dá HTTP 400.
        Map<Ticker, List<RespostasBrapi.Dividendo>> brutos = switch (tipo) {
            case ACAO -> consultarRotaDeAcoes("proventos", tickers, DIVIDENDOS_ACAO,
                (uri, simbolos) -> uri.path("/api/v2/stocks/dividends")
                    .queryParam("symbols", simbolos)
                    .queryParam("startDate", desde)
                    .queryParam("sortBy", "lastDatePrior")
                    .queryParam("sortOrder", "asc")
                    .build(),
                (ticker, dados) -> Optional.ofNullable(dados.cashDividends()));
            case FII -> emLotes(tickers, lote -> {
                RespostasBrapi.DividendosFii resposta = buscar("rendimentos de " + lote,
                    RespostasBrapi.DividendosFii.class,
                    uri -> uri.path("/api/v2/fii/dividends")
                        .queryParam("symbols", simbolos(lote))
                        .queryParam("startDate", desde)
                        .queryParam("sortBy", "lastDatePrior")
                        .queryParam("sortOrder", "asc")
                        .build());
                // Lista plana com "symbol" em cada item: agrupamos por ticker.
                return agruparPorTicker(lote, nuncaNulo(resposta == null ? null : resposta.dividends()),
                    RespostasBrapi.Dividendo::symbol);
            });
        };
        Map<Ticker, List<ProventoColetado>> proventos = new LinkedHashMap<>();
        brutos.forEach((ticker, lista) -> {
            List<ProventoColetado> traduzidos = nuncaNulo(lista).stream()
                .map(bruto -> paraProvento(ticker, bruto))
                .flatMap(Optional::stream)
                .filter(p -> !p.dataCom().isBefore(desde))
                .toList();
            if (!traduzidos.isEmpty()) {
                proventos.put(ticker, traduzidos);
            }
        });
        return proventos;
    }

    @Override
    public Map<Ticker, IndicadoresColetados> indicadores(List<Ticker> tickers) {
        return consultarRotaDeAcoes("indicadores", tickers, ESTATISTICAS,
            (uri, simbolos) -> uri.path("/api/v2/stocks/statistics").queryParam("symbols", simbolos).build(),
            (ticker, d) -> Optional.of(new IndicadoresColetados(d.trailingPE(), d.priceToBook(), d.bookValue(),
                    d.earningsPerShare(), d.dividendYield(), d.profitMargins(), d.enterpriseToEbitda(),
                    d.marketCap()))
                .filter(indicadores -> !indicadores.vazio()));
    }

    /**
     * Duas chamadas por lote, DRE e balanço, combinadas por ano. É o preço de ter os
     * números brutos: o filtro de qualidade calcula ROE e margem ele mesmo, em vez de
     * confiar num "ROE" pronto que cada fonte calcula de um jeito.
     */
    @Override
    public Map<Ticker, List<DemonstrativoColetado>> demonstrativosAnuais(List<Ticker> tickers) {
        Map<Ticker, List<RespostasBrapi.Dre>> dres = consultarRotaDeAcoes("DRE", tickers, DRE,
            (uri, simbolos) -> uri.path("/api/v2/stocks/income-statement")
                .queryParam("symbols", simbolos).queryParam("period", "annual").build(),
            (ticker, lista) -> Optional.ofNullable(lista));
        if (dres.isEmpty()) {
            return Map.of(); // sem DRE não há lucro; nem gastamos a chamada do balanço
        }
        Map<Ticker, List<RespostasBrapi.Balanco>> balancos = consultarRotaDeAcoes("balanço",
            List.copyOf(dres.keySet()), BALANCO,
            (uri, simbolos) -> uri.path("/api/v2/stocks/balance-sheet")
                .queryParam("symbols", simbolos).queryParam("period", "annual").build(),
            (ticker, lista) -> Optional.ofNullable(lista));

        Map<Ticker, List<DemonstrativoColetado>> resultado = new LinkedHashMap<>();
        dres.forEach((ticker, dresDoAtivo) -> {
            List<DemonstrativoColetado> anos = combinarPorAno(ticker, dresDoAtivo,
                balancos.getOrDefault(ticker, List.of()));
            if (!anos.isEmpty()) {
                resultado.put(ticker, anos);
            }
        });
        return resultado;
    }

    @Override
    public Map<Ticker, IndicadoresDeFiiColetados> indicadoresDeFii(List<Ticker> tickers) {
        return emLotes(tickers, lote -> {
            RespostasBrapi.IndicadoresFii resposta = buscar("indicadores de FII " + lote,
                RespostasBrapi.IndicadoresFii.class,
                uri -> uri.path("/api/v2/fii/indicators").queryParam("symbols", simbolos(lote)).build());
            Map<Ticker, IndicadoresDeFiiColetados> porTicker = new LinkedHashMap<>();
            agruparPorTicker(lote, nuncaNulo(resposta == null ? null : resposta.fiis()), RespostasBrapi.DadosFii::symbol)
                .forEach((ticker, itens) -> paraIndicadoresDeFii(ticker, itens.getFirst())
                    .ifPresent(indicadores -> porTicker.put(ticker, indicadores)));
            return porTicker;
        });
    }

    // ================================================================ câmbio e macro

    @Override
    public List<CotacaoDeCambio> cambio(List<String> pares) {
        if (pares.isEmpty()) {
            return List.of();
        }
        RespostasBrapi.Cambio resposta = buscarOuVazio("câmbio " + pares, RespostasBrapi.Cambio.class,
            uri -> uri.path("/api/v2/currency").queryParam("currency", String.join(",", pares)).build());
        return nuncaNulo(resposta == null ? null : resposta.currency()).stream()
            .map(BrapiProvedor::paraCambio)
            .flatMap(Optional::stream)
            .toList();
    }

    @Override
    public List<ValorMacroeconomico> indicadoresMacro(List<String> series) {
        if (series.isEmpty()) {
            return List.of();
        }
        RespostasBrapi.Macro resposta = buscarOuVazio("macro " + series, RespostasBrapi.Macro.class,
            uri -> uri.path("/api/v2/macro/latest").queryParam("symbols", String.join(",", series)).build());
        if (resposta == null) {
            return List.of();
        }
        // Código desconhecido não derruba a resposta: vem em "errors" e seguimos com o resto.
        nuncaNulo(resposta.errors()).forEach(erro ->
            log.warn("brapi não reconheceu a série macro '{}': {} ({})", erro.slug(), erro.message(), erro.code()));
        return nuncaNulo(resposta.results()).stream()
            .map(BrapiProvedor::paraValorMacro)
            .flatMap(Optional::stream)
            .toList();
    }

    // ================================================================ lotes

    /**
     * Consulta uma rota com envelope {@code results[]} (as rotas de ações), em lotes.
     *
     * @param traduzir recebe o {@code data} de cada ativo; vazio quando não há o que gravar
     */
    private <D, R> Map<Ticker, R> consultarRotaDeAcoes(
            String dado, List<Ticker> tickers, ParameterizedTypeReference<RespostasBrapi.Envelope<D>> tipo,
            BiFunction<UriBuilder, String, URI> uri, BiFunction<Ticker, D, Optional<R>> traduzir) {
        return emLotes(tickers, lote -> {
            RespostasBrapi.Envelope<D> envelope = buscar(dado + " de " + lote, tipo,
                construtor -> uri.apply(construtor, simbolos(lote)));
            Map<Ticker, R> porTicker = new LinkedHashMap<>();
            for (RespostasBrapi.Resultado<D> resultado : nuncaNulo(envelope == null ? null : envelope.results())) {
                Optional<Ticker> ticker = tickerPedido(lote, resultado.tickerPedido());
                if (ticker.isEmpty() || resultado.data() == null) {
                    continue;
                }
                if (Boolean.TRUE.equals(resultado.changed())) {
                    log.info("brapi resolveu {} para o ticker atual {}. Considere atualizar o cadastro.",
                        resultado.requestedSymbol(), resultado.symbol());
                }
                traduzir.apply(ticker.get(), resultado.data()).ifPresent(valor -> porTicker.put(ticker.get(), valor));
            }
            return porTicker;
        });
    }

    /**
     * Divide a lista em lotes de {@link #ativosPorRequisicao} e junta os resultados.
     *
     * <p>Se um lote com vários tickers voltar 404, não sabemos <i>qual</i> deles a fonte
     * não conhece, e não vamos perder os outros por causa de um. Repetimos aquele lote
     * ticker a ticker: custa algumas requisições, mas só no caso raro de um ticker inválido.
     */
    private <T> Map<Ticker, T> emLotes(List<Ticker> tickers, Function<List<Ticker>, Map<Ticker, T>> consultaDoLote) {
        Map<Ticker, T> resultado = new LinkedHashMap<>();
        List<Ticker> distintos = tickers.stream().distinct().toList();
        for (int inicio = 0; inicio < distintos.size(); inicio += ativosPorRequisicao) {
            List<Ticker> lote = distintos.subList(inicio, Math.min(inicio + ativosPorRequisicao, distintos.size()));
            try {
                resultado.putAll(consultaDoLote.apply(lote));
            } catch (NaoEncontradoException e) {
                if (lote.size() > 1) {
                    log.info("brapi respondeu 404 para o lote {}. Consultando um a um.", lote);
                    for (Ticker sozinho : lote) {
                        try {
                            resultado.putAll(consultaDoLote.apply(List.of(sozinho)));
                        } catch (NaoEncontradoException ignorado) {
                            log.info("brapi não tem dados de {} (404).", sozinho);
                        }
                    }
                }
            }
        }
        return resultado;
    }

    /** Agrupa itens de uma lista plana ({@code fiis[]}, {@code dividends[]}) pelo campo {@code symbol}. */
    private static <I> Map<Ticker, List<I>> agruparPorTicker(List<Ticker> lote, List<I> itens,
                                                             Function<I, String> simbolo) {
        Map<Ticker, List<I>> grupos = new LinkedHashMap<>();
        for (I item : itens) {
            tickerPedido(lote, simbolo.apply(item))
                .ifPresent(ticker -> grupos.computeIfAbsent(ticker, t -> new ArrayList<>()).add(item));
        }
        return grupos;
    }

    /** Só aceitamos de volta tickers que pedimos. Qualquer outra coisa é ignorada. */
    private static Optional<Ticker> tickerPedido(List<Ticker> lote, String simbolo) {
        if (simbolo == null) {
            return lote.size() == 1 ? Optional.of(lote.getFirst()) : Optional.empty();
        }
        try {
            Ticker ticker = Ticker.of(simbolo);
            return lote.contains(ticker) ? Optional.of(ticker) : Optional.empty();
        } catch (DadoInvalidoException e) {
            return Optional.empty();
        }
    }

    private static String simbolos(List<Ticker> lote) {
        return lote.stream().map(Ticker::valor).collect(Collectors.joining(","));
    }

    // ================================================================ HTTP

    /**
     * Faz a chamada com limite de taxa e retentativa. O 404 sobe como
     * {@link NaoEncontradoException}, uma exceção interna que {@link #emLotes} trata.
     */
    private <T> T buscar(String descricao, Class<T> tipo, Function<UriBuilder, URI> uri) {
        return chamar(descricao, () -> http.get().uri(uri).retrieve().body(tipo));
    }

    private <T> T buscar(String descricao, ParameterizedTypeReference<T> tipo, Function<UriBuilder, URI> uri) {
        return chamar(descricao, () -> http.get().uri(uri).retrieve().body(tipo));
    }

    /** Para rotas que não são por ativo (câmbio, macro): 404 é simplesmente "nada". */
    private <T> T buscarOuVazio(String descricao, Class<T> tipo, Function<UriBuilder, URI> uri) {
        try {
            return buscar(descricao, tipo, uri);
        } catch (NaoEncontradoException e) {
            return null;
        }
    }

    private <T> T chamar(String descricao, java.util.function.Supplier<T> requisicao) {
        return retentativa.executar(descricao, () -> {
            limitador.aguardarVez();
            try {
                return requisicao.get();
            } catch (ResourceAccessException e) {
                // Timeout, conexão recusada, DNS: típicos problemas passageiros de rede.
                throw new FalhaNoProvedorException("Falha de rede ao consultar a brapi: " + e.getMessage(), true, e);
            } catch (FalhaNoProvedorException e) {
                throw e;
            } catch (RestClientException e) {
                // JSON em formato inesperado: a API mudou. Repetir não resolve.
                throw new FalhaNoProvedorException("Resposta inesperada da brapi: " + e.getMessage(), false, e);
            }
        });
    }

    /**
     * Tabela de tradução dos códigos HTTP documentados pela brapi. A mensagem inclui o
     * {@code code} e a {@code message} do corpo de erro: num 403, por exemplo, é ali que
     * a brapi diz qual plano inclui o dado.
     */
    static FalhaNoProvedorException traduzirErro(ClientHttpResponse resposta) throws IOException {
        int status = resposta.getStatusCode().value();
        String detalhe = lerDetalheDoErro(resposta);
        return switch (status) {
            case 404 -> new NaoEncontradoException();
            case 429 -> new LimiteDeRequisicoesException("brapi respondeu 429 (limite de requisições)" + detalhe,
                lerRetryAfter(resposta.getHeaders()));
            case 401 -> new AcessoRecusadoException(
                "brapi respondeu 401: token ausente, inválido ou expirado. Confira BRAPI_TOKEN" + detalhe);
            case 403 -> new AcessoRecusadoException(
                "brapi respondeu 403: o plano atual não inclui este dado (veja brapi.dev/pricing)" + detalhe);
            case 400 -> new FalhaNoProvedorException("brapi respondeu 400: parâmetros recusados" + detalhe
                + ". Se o plano aceita menos ativos por chamada, ajuste BRAPI_ATIVOS_POR_REQUISICAO.", false);
            default -> new FalhaNoProvedorException("brapi respondeu HTTP " + status + detalhe,
                resposta.getStatusCode().is5xxServerError());
        };
    }

    /** {@code " (MISSING_TOKEN: Token de autenticação não fornecido)"}, ou vazio. */
    private static String lerDetalheDoErro(ClientHttpResponse resposta) {
        try {
            byte[] corpo = resposta.getBody().readNBytes(4_096);
            if (corpo.length == 0) {
                return "";
            }
            RespostasBrapi.Erro erro = JSON_DE_ERRO.readValue(corpo, RespostasBrapi.Erro.class);
            String texto = java.util.stream.Stream.of(erro.code(), erro.message())
                .filter(Objects::nonNull).collect(Collectors.joining(": "));
            return texto.isEmpty() ? "" : " (" + texto + ")";
        } catch (IOException | RuntimeException e) {
            return ""; // corpo que não é o JSON de erro documentado: o status já basta
        }
    }

    /** {@code Retry-After} em segundos (o formato de data HTTP é raro em APIs e é ignorado). */
    private static Duration lerRetryAfter(HttpHeaders cabecalhos) {
        String valor = cabecalhos.getFirst(HttpHeaders.RETRY_AFTER);
        if (valor == null) {
            return null;
        }
        try {
            return Duration.ofSeconds(Long.parseLong(valor.strip()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Marca interna para 404. Nunca sai deste adaptador. */
    private static final class NaoEncontradoException extends FalhaNoProvedorException {
        NaoEncontradoException() {
            super("não encontrado", false);
        }
    }

    // ============================================================ tradução

    private static Optional<CotacaoInstantanea> paraCotacao(Ticker ticker, RespostasBrapi.DadosCotacao dados) {
        if (dados.regularMarketPrice() == null || dados.regularMarketPrice().signum() <= 0
            || dados.regularMarketTime() == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new CotacaoInstantanea(dados.regularMarketPrice(), Instant.parse(dados.regularMarketTime())));
        } catch (DateTimeParseException e) {
            log.warn("Cotação de {} ignorada: horário em formato desconhecido ({}).", ticker, dados.regularMarketTime());
            return Optional.empty();
        }
    }

    private static List<CandleDiario> paraCandles(RespostasBrapi.DadosHistorico dados) {
        return nuncaNulo(dados.historicalDataPrice()).stream()
            .map(BrapiProvedor::paraCandle)
            .flatMap(Optional::stream)
            .sorted(Comparator.comparing(CandleDiario::dataPregao))
            .toList();
    }

    /**
     * Candle sem algum preço é descartado, e não completado com zero: um zero gravado
     * pareceria uma queda de 100%.
     */
    private static Optional<CandleDiario> paraCandle(RespostasBrapi.Candle c) {
        if (c.date() == null || c.open() == null || c.high() == null || c.low() == null || c.close() == null) {
            return Optional.empty();
        }
        return Optional.of(new CandleDiario(DatasDaBrapi.deEpoch(c.date()), c.open(), c.high(), c.low(),
            c.close(), c.volume() == null ? 0 : c.volume()));
    }

    private static Optional<ProventoColetado> paraProvento(Ticker ticker, RespostasBrapi.Dividendo bruto) {
        Optional<TipoProvento> tipo = paraTipo(bruto.label());
        // Valor efetivamente pago (rawRate) quando a fonte o envia; senão, rate.
        BigDecimal valor = bruto.rawRate() != null ? bruto.rawRate() : bruto.rate();
        LocalDate dataCom;
        LocalDate dataPagamento;
        try {
            dataCom = DatasDaBrapi.paraData(bruto.lastDatePrior());
            dataPagamento = DatasDaBrapi.paraData(bruto.paymentDate());
        } catch (DateTimeParseException e) {
            log.warn("Provento de {} ignorado: data em formato desconhecido ({}).", ticker, e.getParsedString());
            return Optional.empty();
        }
        if (tipo.isEmpty() || valor == null || valor.signum() <= 0 || dataCom == null) {
            log.debug("Provento de {} ignorado (label={}, valor={}, dataCom={}).", ticker, bruto.label(), valor, dataCom);
            return Optional.empty();
        }
        if (dataPagamento != null && dataPagamento.isBefore(dataCom)) {
            log.warn("Provento de {} ignorado: pagamento {} antes da data-com {}.", ticker, dataPagamento, dataCom);
            return Optional.empty();
        }
        return Optional.of(new ProventoColetado(tipo.get(), valor, dataCom, dataPagamento));
    }

    /**
     * Traduz o rótulo da fonte. Rótulo desconhecido (ex.: BONIFICACAO, que é em ações e não
     * em dinheiro) é ignorado: é melhor faltar um dado do que gravar um tipo errado.
     */
    static Optional<TipoProvento> paraTipo(String label) {
        if (label == null) {
            return Optional.empty();
        }
        String normalizado = Normalizer.normalize(label, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .strip()
            .toUpperCase(Locale.ROOT);
        return switch (normalizado) {
            case "DIVIDENDO", "DIVIDENDOS" -> Optional.of(TipoProvento.DIVIDENDO);
            case "JCP", "JUROS SOBRE CAPITAL PROPRIO" -> Optional.of(TipoProvento.JCP);
            case "RENDIMENTO", "RENDIMENTOS" -> Optional.of(TipoProvento.RENDIMENTO);
            case "AMORTIZACAO" -> Optional.of(TipoProvento.AMORTIZACAO);
            default -> Optional.empty();
        };
    }

    /**
     * Junta DRE e balanço do mesmo ano. Um ano sem lucro líquido ou sem patrimônio
     * líquido é descartado: sem eles não há ROE, e inventar zero reprovaria (ou aprovaria)
     * a empresa por um dado que não existe.
     */
    private static List<DemonstrativoColetado> combinarPorAno(Ticker ticker, List<RespostasBrapi.Dre> dres,
                                                              List<RespostasBrapi.Balanco> balancos) {
        Map<Integer, RespostasBrapi.Balanco> balancoPorAno = new TreeMap<>();
        for (RespostasBrapi.Balanco balanco : nuncaNulo(balancos)) {
            ano(balanco.endDate()).ifPresent(ano -> balancoPorAno.putIfAbsent(ano, balanco));
        }
        Map<Integer, DemonstrativoColetado> porAno = new TreeMap<>(Comparator.reverseOrder());
        for (RespostasBrapi.Dre dre : nuncaNulo(dres)) {
            Optional<Integer> ano = ano(dre.endDate());
            if (ano.isEmpty() || porAno.containsKey(ano.get())) {
                continue;
            }
            RespostasBrapi.Balanco balanco = balancoPorAno.get(ano.get());
            BigDecimal patrimonio = balanco == null ? null : balanco.shareholdersEquity();
            if (dre.netIncome() == null || patrimonio == null) {
                log.debug("Demonstrativo {} de {} ignorado: falta lucro ou patrimônio líquido.", ano.get(), ticker);
                continue;
            }
            BigDecimal receita = dre.totalRevenue() != null && dre.totalRevenue().signum() > 0 ? dre.totalRevenue() : null;
            porAno.put(ano.get(), new DemonstrativoColetado(ano.get(), receita, dre.netIncome(), patrimonio,
                dre.cleanEbitda(), dividaLiquida(balanco)));
        }
        return List.copyOf(porAno.values());
    }

    /**
     * Dívida líquida = (empréstimos e financiamentos + debêntures, de curto e longo prazo)
     * menos (caixa + aplicações de curto prazo).
     *
     * <p>Decisão: arrendamentos (IFRS 16, {@code leaseFinancing}) ficam de fora. Incluí-los
     * é igualmente defensável; o importante é usar a mesma regra para todas as empresas.
     * Sem nenhum componente de dívida, devolvemos nulo ("não informado"), não zero.
     */
    static BigDecimal dividaLiquida(RespostasBrapi.Balanco b) {
        BigDecimal divida = somar(b.loansAndFinancing(), b.longTermLoansAndFinancing(), b.debentures(),
            b.longTermDebentures());
        BigDecimal caixa = somar(b.cash(), b.shortTermInvestments());
        if (divida == null || caixa == null) {
            return null;
        }
        return divida.subtract(caixa);
    }

    /** Soma os não nulos; nulo se todos forem nulos. */
    private static BigDecimal somar(BigDecimal... parcelas) {
        BigDecimal total = null;
        for (BigDecimal parcela : parcelas) {
            if (parcela != null) {
                total = total == null ? parcela : total.add(parcela);
            }
        }
        return total;
    }

    private static Optional<Integer> ano(String data) {
        try {
            LocalDate dia = DatasDaBrapi.paraData(data);
            return Optional.ofNullable(dia).map(LocalDate::getYear);
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    private static Optional<IndicadoresDeFiiColetados> paraIndicadoresDeFii(Ticker ticker, RespostasBrapi.DadosFii d) {
        LocalDate data;
        try {
            data = DatasDaBrapi.paraData(d.asOfDate());
        } catch (DateTimeParseException e) {
            data = null;
        }
        if (data == null || d.navPerShare() == null || d.navPerShare().signum() <= 0) {
            log.debug("Indicadores do FII {} ignorados (data={}, VP/cota={}).", ticker, d.asOfDate(), d.navPerShare());
            return Optional.empty();
        }
        return Optional.of(new IndicadoresDeFiiColetados(data, d.navPerShare(), d.priceToNav(), d.dividendYield12m()));
    }

    private static Optional<CotacaoDeCambio> paraCambio(RespostasBrapi.DadosCambio d) {
        try {
            BigDecimal compra = new BigDecimal(d.bidPrice().strip());
            BigDecimal venda = new BigDecimal(d.askPrice().strip());
            Instant momento = Instant.ofEpochSecond(Long.parseLong(d.updatedAtTimestamp().strip()));
            String par = d.fromCurrency().strip().toUpperCase(Locale.ROOT) + "-"
                + d.toCurrency().strip().toUpperCase(Locale.ROOT);
            if (compra.signum() <= 0 || venda.signum() <= 0) {
                return Optional.empty();
            }
            return Optional.of(new CotacaoDeCambio(par, compra, venda, momento));
        } catch (RuntimeException e) {
            // Os números vêm como texto: nulo ou "N/A" cai aqui, e o par é ignorado.
            log.warn("Cotação de câmbio ignorada ({}): {}", d, e.getMessage());
            return Optional.empty();
        }
    }

    private static Optional<ValorMacroeconomico> paraValorMacro(RespostasBrapi.SerieMacro s) {
        if (s.series() == null || s.series().slug() == null || s.latest() == null || s.latest().value() == null) {
            return Optional.empty();
        }
        try {
            LocalDate data = DatasDaBrapi.paraData(s.latest().date());
            return Optional.ofNullable(data)
                .map(dia -> new ValorMacroeconomico(s.series().slug(), dia, s.latest().value(), s.series().unit()));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    private static <T> List<T> nuncaNulo(List<T> lista) {
        return lista == null ? List.of() : lista;
    }
}
