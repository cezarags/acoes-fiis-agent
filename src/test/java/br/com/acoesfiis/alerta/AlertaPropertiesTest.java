package br.com.acoesfiis.alerta;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

class AlertaPropertiesTest {

    private static final Validator VALIDADOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void padraoDoApplicationYmlEValidoEComCanaisDesligados() throws IOException {
        StandardEnvironment ambiente = new StandardEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
            .forEach(fonte -> ambiente.getPropertySources().addLast(fonte));

        AlertaProperties propriedades = new Binder(ConfigurationPropertySources.get(ambiente),
            new PropertySourcesPlaceholdersResolver(ambiente))
            .bind("alertas", AlertaProperties.class)
            .get();

        assertThat(VALIDADOR.validate(propriedades)).isEmpty();
        assertThat(propriedades.telegram().habilitado()).isFalse();
        assertThat(propriedades.email().habilitado()).isFalse();
        assertThat(propriedades.email().destinatarios()).isEmpty();
        assertThat(propriedades.intervaloMinimoPorAtivo()).isEqualTo(Duration.ofHours(72));
    }

    @Test
    void telegramLigadoSemTokenNaoSobe() {
        Set<ConstraintViolation<AlertaProperties>> violacoes = VALIDADOR.validate(
            propriedades(telegram(true, "", "4242"), emailDesligado()));

        assertThat(violacoes).extracting(ConstraintViolation::getMessage)
            .containsExactly("Com alertas.telegram.habilitado=true, defina TELEGRAM_BOT_TOKEN e TELEGRAM_CHAT_ID.");
    }

    @Test
    void emailLigadoSemDestinatarioNaoSobe() {
        Set<ConstraintViolation<AlertaProperties>> violacoes = VALIDADOR.validate(
            propriedades(telegram(false, null, null), new AlertaProperties.Email(true, "eu@exemplo.com", List.of(" "))));

        assertThat(violacoes).extracting(ConstraintViolation::getMessage)
            .containsExactly("Com alertas.email.habilitado=true, defina EMAIL_REMETENTE e EMAIL_DESTINATARIOS.");
    }

    @Test
    void canaisCompletosSaoValidos() {
        assertThat(VALIDADOR.validate(propriedades(telegram(true, "123:abc", "4242"),
            new AlertaProperties.Email(true, "agente@exemplo.com", List.of("eu@exemplo.com"))))).isEmpty();
    }

    private static AlertaProperties propriedades(AlertaProperties.Telegram telegram, AlertaProperties.Email email) {
        return new AlertaProperties(true, Duration.ofHours(72), 3, Duration.ofSeconds(2), Duration.ofSeconds(30), 10,
            telegram, email);
    }

    private static AlertaProperties.Telegram telegram(boolean habilitado, String token, String chatId) {
        return new AlertaProperties.Telegram(habilitado, "https://api.telegram.org", token, chatId,
            Duration.ofSeconds(5), Duration.ofSeconds(10));
    }

    private static AlertaProperties.Email emailDesligado() {
        return new AlertaProperties.Email(false, null, null);
    }
}
