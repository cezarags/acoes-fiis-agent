package br.com.acoesfiis.alerta.telegram;

import br.com.acoesfiis.alerta.AlertaProperties;
import br.com.acoesfiis.alerta.CanalDeNotificacao;
import br.com.acoesfiis.alerta.FalhaNoEnvioException;
import br.com.acoesfiis.alerta.MensagemDeAlerta;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * <b>Adaptador</b> da porta {@link CanalDeNotificacao} para a Bot API do Telegram.
 *
 * <p>Um único método da API: {@code POST /bot<token>/sendMessage} com {@code chat_id} e
 * {@code text}. A resposta é sempre um JSON {@code {"ok": true|false, ...}}.
 *
 * <p>Tradução de erros (o coração de um adaptador):
 * <ul>
 *   <li>HTTP 429: o Telegram limita mensagens (~1 por segundo por chat) e diz quanto
 *       esperar em {@code parameters.retry_after}. Temporária, respeitando esse tempo.</li>
 *   <li>HTTP 5xx, timeout, rede: temporária.</li>
 *   <li>HTTP 400 ("chat not found"), 401 (token inválido), 403 (o usuário bloqueou o bot):
 *       permanente. Tentar de novo não vai mudar a resposta.</li>
 * </ul>
 *
 * <p><b>Segurança:</b> o token faz parte da URL. As exceções do {@code RestClient} trazem
 * a URL na mensagem, então nunca repassamos {@code e.getMessage()} delas. A mensagem da
 * nossa exceção vai para o log e para o banco, e não pode conter o token.
 */
public class TelegramCanal implements CanalDeNotificacao {

    public static final String NOME = "TELEGRAM";

    /** Limite da Bot API para o texto de uma mensagem. */
    static final int TAMANHO_MAXIMO_DO_TEXTO = 4096;

    private static final int HTTP_LIMITE_DE_REQUISICOES = 429;
    private static final Duration ESPERA_PADRAO_DO_429 = Duration.ofSeconds(5);

    private final RestClient http;
    private final String chatId;

    /**
     * @param builder já com o {@code requestFactory} escolhido (nos testes, o do servidor
     *                falso); aqui só acrescentamos a URL base
     */
    TelegramCanal(RestClient.Builder builder, AlertaProperties.Telegram propriedades) {
        Objects.requireNonNull(propriedades, "propriedades");
        this.http = builder.baseUrl(propriedades.urlBase() + "/bot" + propriedades.token()).build();
        this.chatId = Objects.requireNonNull(propriedades.chatId(), "chatId");
    }

    /** Monta o canal real, com timeouts explícitos (sem eles, uma conexão pendurada trava a fila). */
    public static TelegramCanal criar(RestClient.Builder builder, AlertaProperties.Telegram propriedades) {
        HttpClient cliente = HttpClient.newBuilder().connectTimeout(propriedades.timeoutConexao()).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(cliente);
        fabrica.setReadTimeout(propriedades.timeoutLeitura());
        return new TelegramCanal(builder.requestFactory(fabrica), propriedades);
    }

    @Override
    public String nome() {
        return NOME;
    }

    @Override
    public void enviar(MensagemDeAlerta mensagem) {
        Resposta resposta;
        try {
            resposta = http.post()
                .uri("/sendMessage")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new Pedido(chatId, limitar(mensagem.corpo()), true))
                .exchange((pedido, retorno) -> new Resposta(retorno.getStatusCode().value(),
                    lerCorpo(retorno.bodyTo(RespostaDaApi.class))));
        } catch (RestClientException e) {
            // Só o tipo da causa raiz, nunca e.getMessage(): ele contém a URL com o token.
            throw FalhaNoEnvioException.temporaria(
                "Falha de comunicação com o Telegram (" + e.getMostSpecificCause().getClass().getSimpleName() + ")");
        }
        traduzir(resposta);
    }

    private static void traduzir(Resposta resposta) {
        int status = resposta.status();
        RespostaDaApi corpo = resposta.corpo();
        if (status >= 200 && status < 300 && corpo.ok()) {
            return;
        }
        String descricao = "Telegram respondeu HTTP %d: %s".formatted(status, corpo.descricaoOuPadrao());
        if (status == HTTP_LIMITE_DE_REQUISICOES) {
            throw FalhaNoEnvioException.temporariaComEspera(descricao, corpo.esperaSugerida().orElse(ESPERA_PADRAO_DO_429));
        }
        if (status >= 500) {
            throw FalhaNoEnvioException.temporaria(descricao);
        }
        throw FalhaNoEnvioException.permanente(descricao);
    }

    /** Um 502 de um proxy pode vir em HTML: sem JSON, seguimos só com o status. */
    private static RespostaDaApi lerCorpo(RespostaDaApi corpo) {
        return corpo != null ? corpo : RespostaDaApi.VAZIA;
    }

    private static String limitar(String texto) {
        return texto.length() <= TAMANHO_MAXIMO_DO_TEXTO ? texto
            : texto.substring(0, TAMANHO_MAXIMO_DO_TEXTO - 1) + "…";
    }

    record Pedido(@JsonProperty("chat_id") String chatId, String text,
                  @JsonProperty("disable_web_page_preview") boolean semPreviaDeLink) {
    }

    private record Resposta(int status, RespostaDaApi corpo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RespostaDaApi(boolean ok, String description, Parametros parameters) {

        static final RespostaDaApi VAZIA = new RespostaDaApi(false, null, null);

        String descricaoOuPadrao() {
            return description != null ? description : "(sem descrição)";
        }

        Optional<Duration> esperaSugerida() {
            return Optional.ofNullable(parameters)
                .map(Parametros::retryAfter)
                .map(Duration::ofSeconds);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Parametros(@JsonProperty("retry_after") Integer retryAfter) {
    }
}
