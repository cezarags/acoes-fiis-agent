package br.com.acoesfiis.alerta.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.acoesfiis.alerta.AlertaProperties;
import br.com.acoesfiis.alerta.FalhaNoEnvioException;
import br.com.acoesfiis.alerta.MensagemDeAlerta;
import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * O adaptador contra um Telegram <b>simulado</b> pelo {@link MockRestServiceServer}: as
 * requisições são interceptadas antes de irem para a rede. As respostas de erro seguem
 * o formato documentado da Bot API ({@code ok}, {@code error_code}, {@code description}).
 */
class TelegramCanalTest {

    private static final String TOKEN = "123456:TOKEN-SECRETO";
    private static final String URL = "https://api.telegram.test/bot" + TOKEN + "/sendMessage";
    private static final MensagemDeAlerta MENSAGEM = new MensagemDeAlerta("Oportunidade: WEGE3", "WEGE3 a R$ 15,00");

    private MockRestServiceServer servidor;
    private TelegramCanal canal;

    @BeforeEach
    void montar() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        canal = new TelegramCanal(builder, new AlertaProperties.Telegram(true, "https://api.telegram.test", TOKEN,
            "4242", Duration.ofSeconds(1), Duration.ofSeconds(1)));
    }

    @Test
    void enviaOTextoParaOChatConfigurado() {
        servidor.expect(requestTo(URL))
            .andExpect(method(HttpMethod.POST))
            .andExpect(jsonPath("$.chat_id").value("4242"))
            .andExpect(jsonPath("$.text").value("WEGE3 a R$ 15,00"))
            .andExpect(jsonPath("$.disable_web_page_preview").value(true))
            .andRespond(withSuccess("{\"ok\":true,\"result\":{\"message_id\":1}}", MediaType.APPLICATION_JSON));

        canal.enviar(MENSAGEM);

        servidor.verify();
    }

    @Test
    void limiteDeRequisicoesETemporarioERespeitaRetryAfter() {
        servidor.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"ok\":false,\"error_code\":429,\"description\":\"Too Many Requests: retry after 7\","
                + "\"parameters\":{\"retry_after\":7}}"));

        FalhaNoEnvioException falha = catchThrowableOfType(FalhaNoEnvioException.class, () -> canal.enviar(MENSAGEM));

        assertThat(falha.temporaria()).isTrue();
        assertThat(falha.aguardar()).contains(Duration.ofSeconds(7));
        assertThat(falha).hasMessageContaining("HTTP 429");
    }

    @Test
    void erroDoServidorETemporarioMesmoSemJson() {
        servidor.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_GATEWAY)
            .contentType(MediaType.TEXT_HTML).body("<html>502</html>"));

        assertThatThrownBy(() -> canal.enviar(MENSAGEM))
            .isInstanceOfSatisfying(FalhaNoEnvioException.class, f -> assertThat(f.temporaria()).isTrue());
    }

    @Test
    void chatInexistenteEPermanente() {
        servidor.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"ok\":false,\"error_code\":400,\"description\":\"Bad Request: chat not found\"}"));

        assertThatThrownBy(() -> canal.enviar(MENSAGEM))
            .isInstanceOfSatisfying(FalhaNoEnvioException.class, f -> assertThat(f.temporaria()).isFalse())
            .hasMessage("Telegram respondeu HTTP 400: Bad Request: chat not found");
    }

    @Test
    void tokenInvalidoEPermanente() {
        servidor.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"ok\":false,\"error_code\":401,\"description\":\"Unauthorized\"}"));

        assertThatThrownBy(() -> canal.enviar(MENSAGEM))
            .isInstanceOfSatisfying(FalhaNoEnvioException.class, f -> assertThat(f.temporaria()).isFalse());
    }

    @Test
    void falhaDeRedeETemporariaENuncaVazaOToken() {
        servidor.expect(requestTo(URL)).andRespond(withException(new IOException("Connection refused")));

        FalhaNoEnvioException falha = catchThrowableOfType(FalhaNoEnvioException.class, () -> canal.enviar(MENSAGEM));

        assertThat(falha.temporaria()).isTrue();
        assertThat(falha.getMessage()).doesNotContain(TOKEN);
        assertThat(falha.getCause()).isNull();
    }

    @Test
    void textoLongoECortadoNoLimiteDaApi() {
        servidor.expect(requestTo(URL))
            .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.hasLength(TelegramCanal.TAMANHO_MAXIMO_DO_TEXTO)))
            .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));

        canal.enviar(new MensagemDeAlerta("assunto", "x".repeat(5000)));

        servidor.verify();
    }

    @Test
    void toStringDaConfiguracaoNaoMostraOToken() {
        assertThat(new AlertaProperties.Telegram(true, "https://api.telegram.org", TOKEN, "4242",
            Duration.ofSeconds(1), Duration.ofSeconds(1)).toString()).doesNotContain(TOKEN).contains("***");
    }
}
