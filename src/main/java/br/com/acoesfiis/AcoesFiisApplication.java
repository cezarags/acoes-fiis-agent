package br.com.acoesfiis;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Ponto de entrada da aplicação.
 *
 * <p>Fica no pacote raiz ({@code br.com.acoesfiis}) porque o component scan do Spring
 * começa aqui e desce para os subpacotes. Cada módulo de negócio (ativos, carteira,
 * dividendos...) será um subpacote deste.
 */
@SpringBootApplication
public class AcoesFiisApplication {

    public static void main(String[] args) {
        SpringApplication.run(AcoesFiisApplication.class, args);
    }
}
