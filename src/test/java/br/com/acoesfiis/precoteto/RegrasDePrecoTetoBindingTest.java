package br.com.acoesfiis.precoteto;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/** O bloco {@code preco-teto:} do application.yml tem os mesmos valores dos testes unitários. */
class RegrasDePrecoTetoBindingTest {

    @Test
    void applicationYmlTemOsMesmosParametrosDosTestes() throws IOException {
        StandardEnvironment ambiente = new StandardEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
            .forEach(fonte -> ambiente.getPropertySources().addLast(fonte));

        // O resolver troca ${PRECO_TETO_AGENDAMENTO:false} pelo valor padrão, como o Spring faz.
        RegrasDePrecoTeto regras = new Binder(ConfigurationPropertySources.get(ambiente),
            new PropertySourcesPlaceholdersResolver(ambiente))
            .bind("preco-teto", RegrasDePrecoTeto.class)
            .get();

        assertThat(regras).usingRecursiveComparison()
            .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
            .isEqualTo(Cenarios.regrasPadrao());
    }
}
