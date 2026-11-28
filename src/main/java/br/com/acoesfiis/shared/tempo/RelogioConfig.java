package br.com.acoesfiis.shared.tempo;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Fornece o {@link Clock} da aplicação.
 *
 * <p>Por que não chamar {@code LocalDate.now()} direto? Porque "hoje" é uma
 * <b>dependência escondida</b>: um teste que roda em dezembro passa e o mesmo teste em
 * janeiro falha. Recebendo o relógio por injeção, os testes podem fixar a data.
 *
 * <p>O fuso é o da B3 ({@code America/Sao_Paulo}), e não o do servidor: num servidor em
 * UTC, às 22h de Brasília já seria "amanhã", e o sistema olharia o pregão errado.
 */
@Configuration(proxyBeanMethods = false)
class RelogioConfig {

    static final ZoneId FUSO_DA_B3 = ZoneId.of("America/Sao_Paulo");

    @Bean
    Clock relogio() {
        return Clock.system(FUSO_DA_B3);
    }
}
