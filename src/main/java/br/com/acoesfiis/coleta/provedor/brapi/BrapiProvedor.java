package br.com.acoesfiis.coleta.provedor.brapi;

import br.com.acoesfiis.ativo.Ticker;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.ativo.TipoProvento;
import br.com.acoesfiis.coleta.provedor.AcessoRecusadoException;
import br.com.acoesfiis.coleta.provedor.CandleDiario;
import br.com.acoesfiis.coleta.provedor.CotacaoInstantanea;
import br.com.acoesfiis.coleta.provedor.FalhaNoProvedorException;
import br.com.acoesfiis.coleta.provedor.IndicadoresColetados;
import br.com.acoesfiis.coleta.provedor.LimiteDeRequisicoesException;
import br.com.acoesfiis.coleta.provedor.ProvedorDeDadosDeMercado;
import br.com.acoesfiis.coleta.provedor.ProventoColetado;
import br.com.acoesfiis.coleta.resiliencia.LimitadorDeTaxa;
import br.com.acoesfiis.coleta.resiliencia.Retentativa;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

/**
 * <b>Adaptador</b> da porta {@link ProvedorDeDadosDeMercado} para a API da brapi.dev (v2).
 *
 * <p>Responsabilidades, e só elas:
 * <ol>
 *   <li>montar as requisições HTTP;</li>
 *   <li>traduzir o JSON da brapi para os records da porta;</li>
 *   <li>traduzir erros HTTP para as exceções da porta (temporária ou permanente);</li>
 *   <li>respeitar o limite de requisições e tentar de novo quando fizer sentido.</li>
 * </ol>
 * Não sabe nada de banco de dados nem de agendamento: isso é do {@code ColetaService}.
 *
 * <p>Plano gratuito da brapi (consultado em 28/11/2026): 15 mil requisições por mês,
 * 1 ativo por requisição, 1 requisição simultânea, atraso de ~30 min, histórico de 3
 * meses e <b>sem proventos</b>. Por isso pedimos um ticker por chamada e tratamos o
 * HTTP 403 de proventos como "fora do plano", não como erro.
 */
public class BrapiProvedor implements ProvedorDeDadosDeMercado {

    static final String FONTE = "brapi.dev";

    private static final Logger log = LoggerFactory.getLogger(BrapiProvedor.class);

    private final RestClient http;
    private final Retentativa retentativa;
    private final LimitadorDeTaxa limitador;
    private final Clock relogio;

    public BrapiProvedor(RestClient http, Retentativa retentativa, LimitadorDeTaxa limitador, Clock relogio) {
        this.http = Objects.requireNonNull(http);
        this.retentativa = Objects.requireNonNull(retentativa);
        this.limitador = Objects.requireNonNull(limitador);
        this.relogio = Objects.requireNonNull(relogio);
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
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + propriedades.token());
        }
        return builder.build();
    }

    @Override
    public String nome() {
        return FONTE;
    }

    @Override
    public Optional<CotacaoInstantanea> cotacaoAtual(Ticker ticker) {
        return primeiro(buscar("cotação de " + ticker, RespostasBrapi.Cotacao.class,
                uri -> uri.path("/api/v2/stocks/quote").queryParam("symbols", ticker.valor()).build()),
            RespostasBrapi.Cotacao::results)
            .filter(dados -> dados.regularMarketPrice() != null && dados.regularMarketTime() != null)
            .map(dados -> new CotacaoInstantanea(dados.regularMarketPrice(),
                Instant.parse(dados.regularMarketTime())));
    }

    @Override
    public List<CandleDiario> historicoRecente(Ticker ticker, int dias) {
        LocalDate hoje = LocalDate.now(relogio.withZone(DatasDaBrapi.FUSO_B3));
        return primeiro(buscar("histórico de " + ticker, RespostasBrapi.Historico.class,
                uri -> uri.path("/api/v2/stocks/historical")
                    .queryParam("symbols", ticker.valor())
                    .queryParam("interval", "1d")
                    .queryParam("startDate", hoje.minusDays(dias))
                    .queryParam("endDate", hoje)
                    .queryParam("sortOrder", "asc")
                    .build()),
            RespostasBrapi.Historico::results)
            .map(RespostasBrapi.DadosHistorico::historicalDataPrice)
            .stream()
            .flatMap(Collection::stream)
            .map(BrapiProvedor::paraCandle)
            .flatMap(Optional::stream)
            .sorted(Comparator.comparing(CandleDiario::dataPregao))
            .toList();
    }

    @Override
    public List<ProventoColetado> proventos(Ticker ticker, TipoAtivo tipo, LocalDate desde) {
        // A brapi separa proventos de ações e de FIIs em rotas e formatos diferentes;
        // mandar um FII para a rota de ações dá HTTP 400.
        List<RespostasBrapi.Dividendo> brutos = switch (tipo) {
            case ACAO -> primeiro(buscar("proventos de " + ticker, RespostasBrapi.DividendosAcao.class,
                    uri -> uri.path("/api/v2/stocks/dividends")
                        .queryParam("symbols", ticker.valor())
                        .queryParam("startDate", desde)
                        .queryParam("sortBy", "lastDatePrior")
                        .queryParam("sortOrder", "asc")
                        .build()),
                RespostasBrapi.DividendosAcao::results)
                .map(RespostasBrapi.DadosDividendosAcao::cashDividends)
                .orElse(List.of());
            case FII -> buscar("rendimentos de " + ticker, RespostasBrapi.DividendosFii.class,
                    uri -> uri.path("/api/v2/fii/dividends")
                        .queryParam("symbols", ticker.valor())
                        .queryParam("startDate", desde)
                        .queryParam("sortBy", "lastDatePrior")
                        .queryParam("sortOrder", "asc")
                        .build())
                .map(RespostasBrapi.DividendosFii::dividends)
                .orElse(List.of());
        };
        List<ProventoColetado> proventos = new ArrayList<>();
        for (RespostasBrapi.Dividendo bruto : nuncaNulo(brutos)) {
            paraProvento(ticker, bruto).filter(p -> !p.dataCom().isBefore(desde)).ifPresent(proventos::add);
        }
        return proventos;
    }

    @Override
    public Optional<IndicadoresColetados> indicadores(Ticker ticker) {
        return primeiro(buscar("indicadores de " + ticker, RespostasBrapi.Estatisticas.class,
                uri -> uri.path("/api/v2/stocks/statistics").queryParam("symbols", ticker.valor()).build()),
            RespostasBrapi.Estatisticas::results)
            .map(d -> new IndicadoresColetados(d.trailingPE(), d.priceToBook(), d.bookValue(),
                d.earningsPerShare(), d.dividendYield(), d.profitMargins(), d.enterpriseToEbitda(),
                d.marketCap()))
            .filter(indicadores -> !indicadores.vazio());
    }

    // ================================================================ HTTP

    /**
     * Faz a chamada com limite de taxa e retentativa. 404 vira {@link Optional#empty()}:
     * para nós "a fonte não tem esse ativo" é uma resposta, não uma falha.
     */
    private <T> Optional<T> buscar(String descricao, Class<T> tipoResposta, Function<UriBuilder, java.net.URI> uri) {
        Supplier<Optional<T>> chamada = () -> {
            limitador.aguardarVez();
            try {
                return Optional.ofNullable(http.get().uri(uri).retrieve().body(tipoResposta));
            } catch (NaoEncontradoException e) {
                return Optional.empty();
            } catch (ResourceAccessException e) {
                // Timeout, conexão recusada, DNS: típicos problemas passageiros de rede.
                throw new FalhaNoProvedorException("Falha de rede ao consultar a brapi: " + e.getMessage(), true, e);
            } catch (FalhaNoProvedorException e) {
                throw e;
            } catch (RestClientException e) {
                // JSON em formato inesperado: a API mudou. Repetir não resolve.
                throw new FalhaNoProvedorException("Resposta inesperada da brapi: " + e.getMessage(), false, e);
            }
        };
        return retentativa.executar(descricao, chamada);
    }

    /** Tabela de tradução dos códigos HTTP documentados pela brapi. */
    static FalhaNoProvedorException traduzirErro(ClientHttpResponse resposta) throws IOException {
        int status = resposta.getStatusCode().value();
        return switch (status) {
            case 404 -> new NaoEncontradoException();
            case 429 -> new LimiteDeRequisicoesException("brapi respondeu 429 (limite de requisições)",
                lerRetryAfter(resposta.getHeaders()));
            case 401 -> new AcessoRecusadoException(
                "brapi respondeu 401: token ausente, inválido ou expirado. Confira BRAPI_TOKEN.");
            case 403 -> new AcessoRecusadoException("brapi respondeu 403: o plano atual não inclui este dado.");
            default -> new FalhaNoProvedorException("brapi respondeu HTTP " + status,
                resposta.getStatusCode().is5xxServerError());
        };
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

    /** Pedimos um ticker por vez, então interessa o primeiro resultado (se houver). */
    private static <R, D> Optional<D> primeiro(Optional<R> resposta,
                                               Function<R, List<RespostasBrapi.Resultado<D>>> resultados) {
        return resposta.map(resultados)
            .flatMap(lista -> nuncaNulo(lista).stream().findFirst())
            .map(RespostasBrapi.Resultado::data);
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

    private static <T> List<T> nuncaNulo(List<T> lista) {
        return lista == null ? List.of() : lista;
    }
}
