package br.com.acoesfiis.precoteto;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RegrasDePrecoTeto.class)
class PrecoTetoConfig {

    /**
     * Agendamento só quando ligado, no mesmo padrão da coleta: nos testes fica desligado
     * e nenhum job dispara no meio de um teste. As rotinas continuam disponíveis pelos
     * endpoints manuais.
     */
    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @ConditionalOnProperty(name = "preco-teto.agendamento.habilitado", havingValue = "true")
    static class Agendamento {

        @Bean
        AgendamentoDePrecoTeto agendamentoDePrecoTeto(RotinasDePrecoTeto rotinas) {
            return new AgendamentoDePrecoTeto(rotinas);
        }
    }
}
