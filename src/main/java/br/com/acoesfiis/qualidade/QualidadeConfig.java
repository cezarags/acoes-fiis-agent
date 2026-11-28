package br.com.acoesfiis.qualidade;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RegrasDeQualidade.class)
class QualidadeConfig {
}
