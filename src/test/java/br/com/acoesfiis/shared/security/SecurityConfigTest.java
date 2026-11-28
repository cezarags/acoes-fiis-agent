package br.com.acoesfiis.shared.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.acoesfiis.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifica as regras de acesso definidas em {@link SecurityConfig}.
 *
 * <p>Testar segurança é tão importante quanto testar regra de negócio: uma linha
 * trocada no {@code SecurityFilterChain} pode expor a API inteira.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthIsPublicAndReportsUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            // Anônimo não vê detalhes (ex.: qual banco está conectado).
            .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    @WithMockUser
    void healthShowsDatabaseDetailsToAuthenticatedUser() throws Exception {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.components.db.status").value("UP"));
    }

    @Test
    void anyOtherEndpointRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/qualquer-coisa"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser
    void authenticatedUserPassesSecurityFilter() throws Exception {
        // Não existe controller nesta rota ainda: 404 prova que a segurança deixou passar.
        mockMvc.perform(get("/api/qualquer-coisa"))
            .andExpect(status().isNotFound());
    }
}
