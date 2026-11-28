package br.com.acoesfiis.qualidade;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.StandardEnvironment;

/**
 * Garante duas coisas sem subir o Spring inteiro:
 * <ol>
 *   <li>o bloco {@code qualidade:} do application.yml é lido corretamente para o record;</li>
 *   <li>os valores de {@link Cenarios#regrasPadrao()}, usados nos testes unitários, são
 *       os mesmos do application.yml. Se alguém mudar um, este teste avisa.</li>
 * </ol>
 */
class RegrasDeQualidadeBindingTest {

    @Test
    void applicationYmlTemOsMesmosLimitesDosTestes() throws IOException {
        StandardEnvironment ambiente = new StandardEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
            .forEach(fonte -> ambiente.getPropertySources().addLast(fonte));

        RegrasDeQualidade regras = new Binder(ConfigurationPropertySources.get(ambiente))
            .bind("qualidade", RegrasDeQualidade.class)
            .get();

        assertThat(regras).usingRecursiveComparison()
            .withComparatorForType(java.math.BigDecimal::compareTo, java.math.BigDecimal.class)
            .isEqualTo(Cenarios.regrasPadrao());
    }
}
