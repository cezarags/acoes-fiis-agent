package br.com.acoesfiis;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Teste de contexto: garante que a aplicação inteira sobe (beans, segurança,
 * conexão com o banco e migrações do Flyway).
 *
 * <p>É o teste mais barato para pegar erros de configuração antes de chegarem
 * à produção.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AcoesFiisApplicationTests {

    @Autowired
    private Flyway flyway;

    @Test
    void contextLoads() {
        // Se o contexto não subir, o teste falha antes de chegar aqui.
    }

    @Test
    void flywayAppliesAllMigrations() {
        assertThat(flyway.info().pending())
            .as("Nenhuma migração deve ficar pendente após a inicialização")
            .isEmpty();
    }
}
