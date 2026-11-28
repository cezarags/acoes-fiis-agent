package br.com.acoesfiis.alerta;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

/**
 * Configuração dos alertas (prefixo {@code alertas} no {@code application.yml}).
 *
 * <p>Token, chat id e destinatários vêm de variáveis de ambiente e nunca do código:
 * quem tem o token do bot manda mensagens em nome dele. As validações {@code @AssertTrue}
 * fazem a aplicação <b>não subir</b> se um canal estiver ligado sem o que precisa, em vez
 * de descobrirmos o problema só quando o primeiro alerta falhar, num dia de pregão.
 */
@Validated
@ConfigurationProperties(prefix = "alertas")
public record AlertaProperties(
    /** false: envia na própria thread de quem publicou o evento (usado nos testes). */
    boolean assincrono,
    /** Depois de um envio, o mesmo ativo não é alertado de novo no mesmo canal por este tempo. */
    @NotNull Duration intervaloMinimoPorAtivo,
    @Min(1) @Max(10) int tentativas,
    @NotNull Duration esperaInicial,
    @NotNull Duration esperaMaxima,
    /** Alertas esperando envio. Acima disso, os novos são descartados (com log de erro). */
    @Min(1) int capacidadeDaFila,
    @Valid @NotNull Telegram telegram,
    @Valid @NotNull Email email) {

    public record Telegram(
        boolean habilitado,
        @NotBlank String urlBase,
        String token,
        String chatId,
        @NotNull Duration timeoutConexao,
        @NotNull Duration timeoutLeitura) {

        @AssertTrue(message = "Com alertas.telegram.habilitado=true, defina TELEGRAM_BOT_TOKEN e TELEGRAM_CHAT_ID.")
        public boolean isConfiguracaoCompleta() {
            return !habilitado || (StringUtils.hasText(token) && StringUtils.hasText(chatId));
        }

        /** O toString padrão do record imprimiria o token em qualquer log ou mensagem de erro. */
        @Override
        public String toString() {
            return "Telegram[habilitado=%s, urlBase=%s, token=%s, chatId=%s]".formatted(habilitado, urlBase,
                StringUtils.hasText(token) ? "***" : "(vazio)", chatId);
        }
    }

    public record Email(
        boolean habilitado,
        String remetente,
        List<String> destinatarios) {

        public Email {
            destinatarios = destinatarios == null ? List.of()
                : destinatarios.stream().filter(StringUtils::hasText).map(String::trim).toList();
        }

        @AssertTrue(message = "Com alertas.email.habilitado=true, defina EMAIL_REMETENTE e EMAIL_DESTINATARIOS.")
        public boolean isConfiguracaoCompleta() {
            return !habilitado || (StringUtils.hasText(remetente) && !destinatarios.isEmpty());
        }
    }
}
