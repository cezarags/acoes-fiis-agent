package br.com.acoesfiis;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Sobe um PostgreSQL real (em Docker) para os testes.
 *
 * <p>{@code @ServiceConnection} faz o Spring Boot ler a URL, o usuário e a senha do
 * container e sobrescrever o datasource, sem precisar de nenhuma propriedade manual.
 *
 * <p>Usamos a mesma imagem do docker-compose.yml para que teste e desenvolvimento
 * rodem contra a mesma versão do banco.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    static final DockerImageName POSTGRES_IMAGE = DockerImageName.parse("postgres:17-alpine");

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgresContainer() {
        return new PostgreSQLContainer<>(POSTGRES_IMAGE);
    }
}
