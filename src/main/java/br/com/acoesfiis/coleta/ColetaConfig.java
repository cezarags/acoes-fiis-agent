package br.com.acoesfiis.coleta;

import java.time.LocalDate;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ColetaProperties.class)
class ColetaConfig {

    @Bean
    CalendarioDoPregao calendarioDoPregao(ColetaProperties propriedades) {
        return new CalendarioDoPregao(propriedades.feriados().stream()
            .map(String::strip)
            .filter(dia -> !dia.isEmpty())
            .map(LocalDate::parse) // data inválida derruba a subida: melhor que um feriado ignorado
            .collect(Collectors.toSet()));
    }

    /**
     * {@code @EnableScheduling} só quando a coleta está ligada. Separado numa classe
     * aninhada para a condição valer só para o agendamento, e não para o resto da config.
     */
    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @ConditionalOnProperty(name = "coleta.agendamento-habilitado", havingValue = "true")
    static class Agendamento {

        @Bean
        ColetaAgendada coletaAgendada(ColetaService coleta) {
            return new ColetaAgendada(coleta);
        }
    }
}
