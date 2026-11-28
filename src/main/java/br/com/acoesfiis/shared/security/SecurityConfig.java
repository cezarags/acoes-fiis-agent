package br.com.acoesfiis.shared.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Configuração básica de segurança.
 *
 * <p>Princípio adotado: <b>negar por padrão</b>. Tudo exige autenticação, exceto o que
 * for liberado explicitamente aqui. Assim, um endpoint novo nunca nasce público por
 * esquecimento.
 *
 * <p>Por enquanto usamos HTTP Basic com o usuário definido em configuração. É
 * suficiente para uso pessoal e será substituído por JWT/OAuth2 quando a plataforma
 * tiver usuários de verdade.
 */
@Configuration
public class SecurityConfig {

    private static final String[] PUBLIC_ENDPOINTS = {
        "/actuator/health",
        "/actuator/health/**",
        "/actuator/info"
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                .anyRequest().authenticated())
            // API stateless: o cliente se autentica a cada requisição, sem sessão no servidor.
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // CSRF protege sessões baseadas em cookie. Sem sessão e sem cookie, não se aplica.
            .csrf(AbstractHttpConfigurer::disable)
            .httpBasic(Customizer.withDefaults())
            .build();
    }
}
