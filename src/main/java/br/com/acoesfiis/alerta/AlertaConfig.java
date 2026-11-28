package br.com.acoesfiis.alerta;

import br.com.acoesfiis.alerta.email.EmailCanal;
import br.com.acoesfiis.alerta.telegram.TelegramCanal;
import br.com.acoesfiis.coleta.resiliencia.Espera;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

/**
 * Monta o módulo de alertas. É o único lugar que sabe quais canais existem.
 *
 * <p>Cada canal é um bean <b>condicional</b>: só existe se estiver habilitado. O
 * despachante recebe a lista dos que existem ({@code List<CanalDeNotificacao>}), então
 * ligar ou desligar um canal é só configuração. Nos testes, todos ficam desligados e
 * nenhum teste chama a rede.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AlertaProperties.class)
class AlertaConfig {

    @Bean
    EnvioComRetentativa envioComRetentativa(AlertaProperties propriedades) {
        return new EnvioComRetentativa(propriedades.tentativas(), propriedades.esperaInicial(),
            propriedades.esperaMaxima(), Espera.real());
    }

    @Bean
    DespachanteDeAlertas despachanteDeAlertas(List<CanalDeNotificacao> canais, RedatorDeAlerta redator,
                                              RegistroDeAlertas registro, EnvioComRetentativa envio) {
        return new DespachanteDeAlertas(canais, redator, registro, envio);
    }

    /**
     * O executor <b>não</b> é exposto como bean: um bean do tipo {@code Executor} faria o
     * Spring Boot desistir de criar o executor padrão da aplicação. Ele pertence ao ouvinte,
     * que o desliga no {@code close()}.
     */
    @Bean
    OuvinteDeOportunidades ouvinteDeOportunidades(DespachanteDeAlertas despachante, AlertaProperties propriedades) {
        return new OuvinteDeOportunidades(despachante, executor(propriedades));
    }

    /**
     * Uma thread só, com fila limitada. Uma thread basta (são poucos alertas por dia) e
     * ainda respeita o limite do Telegram de ~1 mensagem por segundo no mesmo chat. A fila
     * limitada evita que um canal travado acumule alertas até estourar a memória.
     */
    private static Executor executor(AlertaProperties propriedades) {
        if (!propriedades.assincrono()) {
            return Runnable::run;
        }
        return new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(propriedades.capacidadeDaFila()),
            Thread.ofPlatform().name("alertas-", 1).daemon(false).factory(),
            new ThreadPoolExecutor.AbortPolicy());
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "alertas.telegram.habilitado", havingValue = "true")
    static class CanalTelegram {

        @Bean
        TelegramCanal telegramCanal(RestClient.Builder builder, AlertaProperties propriedades) {
            return TelegramCanal.criar(builder, propriedades.telegram());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = "alertas.email.habilitado", havingValue = "true")
    static class CanalEmail {

        @Bean
        EmailCanal emailCanal(ObjectProvider<JavaMailSender> remetentes, AlertaProperties propriedades) {
            JavaMailSender remetente = remetentes.getIfAvailable(() -> {
                throw new IllegalStateException(
                    "alertas.email.habilitado=true, mas não há servidor SMTP: defina SPRING_MAIL_HOST.");
            });
            return new EmailCanal(remetente, propriedades.email().remetente(), propriedades.email().destinatarios());
        }
    }
}
