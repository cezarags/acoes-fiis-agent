package br.com.acoesfiis.alerta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.acoesfiis.TestcontainersConfiguration;
import br.com.acoesfiis.precoteto.OportunidadeDetectada;
import br.com.acoesfiis.support.LimpezaDoBanco;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * O módulo inteiro contra um PostgreSQL real: evento -> deduplicação -> envio -> registro.
 *
 * <p>Os canais são <b>falsos</b> (beans deste teste), então nenhuma requisição sai para o
 * Telegram ou para um SMTP. {@code alertas.assincrono=false} faz o envio acontecer na
 * própria thread do teste: sem isso teríamos que "esperar a fila esvaziar", e testes que
 * dependem de tempo são os primeiros a ficarem instáveis.
 *
 * <p>Publicamos o evento dentro de uma {@link TransactionTemplate} porque o ouvinte é
 * {@code @TransactionalEventListener}: sem transação, ele nem é chamado. É exatamente o
 * que acontece em produção, onde quem publica é o {@code OportunidadeService}.
 */
@SpringBootTest(properties = {"alertas.assincrono=false", "alertas.espera-inicial=1ms",
    "alertas.espera-maxima=5ms", "alertas.intervalo-minimo-por-ativo=72h"})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AlertasIntegracaoTest.CanaisFalsos.class})
@WithMockUser
class AlertasIntegracaoTest {

    @Autowired
    private ApplicationEventPublisher eventos;

    @Autowired
    private PlatformTransactionManager transacoes;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Clock relogio;

    @Autowired
    private CanaisFalsos canais;

    private LocalDate hoje;

    @BeforeEach
    void preparar() {
        LimpezaDoBanco.limpar(jdbc);
        canais.telegram.reiniciar();
        canais.email.reiniciar();
        hoje = LocalDate.now(relogio);
    }

    @Test
    void enviaPorTodosOsCanaisERegistra() throws Exception {
        publicarComCommit(EventosDeTeste.bbas3Estatal(hoje));

        assertThat(canais.telegram.recebidas).hasSize(1);
        assertThat(canais.email.recebidas).hasSize(1);
        assertThat(canais.telegram.recebidas.getFirst().corpo()).contains("⚠️ ATENÇÃO", EventosDeTeste.ALERTA_ESTATAL);
        assertThat(statusPorCanal("BBAS3")).containsOnly(Map.entry("FALSO_TELEGRAM", "ENVIADO"),
            Map.entry("FALSO_EMAIL", "ENVIADO"));

        mockMvc.perform(get("/api/alertas"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[*].status", containsInAnyOrder("ENVIADO", "ENVIADO")))
            .andExpect(jsonPath("$[0].ticker").value("BBAS3"))
            .andExpect(jsonPath("$[0].tentativas").value(1));
    }

    @Test
    void eventoRepetidoNoMesmoPregaoNaoReenvia() {
        publicarComCommit(EventosDeTeste.wege3(hoje));
        publicarComCommit(EventosDeTeste.wege3(hoje));

        assertThat(canais.telegram.recebidas).hasSize(1);
        assertThat(contar("SELECT count(*) FROM alerta_enviado")).isEqualTo(2);
    }

    @Test
    void mesmoAtivoDentroDoIntervaloMinimoFicaSuprimido() {
        publicarComCommit(EventosDeTeste.wege3(hoje.minusDays(1)));
        publicarComCommit(EventosDeTeste.wege3(hoje));

        assertThat(canais.telegram.recebidas).hasSize(1);
        assertThat(contar("SELECT count(*) FROM alerta_enviado WHERE status = 'SUPRIMIDO'")).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT erro FROM alerta_enviado WHERE status = 'SUPRIMIDO' LIMIT 1",
            String.class)).contains("últimas 72 hora(s)");
    }

    @Test
    void depoisDoIntervaloMinimoAlertaDeNovo() {
        publicarComCommit(EventosDeTeste.wege3(hoje.minusDays(4)));
        jdbc.update("UPDATE alerta_enviado SET criado_em = criado_em - interval '4 days', "
            + "concluido_em = concluido_em - interval '4 days'");

        publicarComCommit(EventosDeTeste.wege3(hoje));

        assertThat(canais.telegram.recebidas).hasSize(2);
        assertThat(contar("SELECT count(*) FROM alerta_enviado WHERE status = 'ENVIADO'")).isEqualTo(4);
    }

    @Test
    void rollbackDeQuemPublicouNaoEnviaNada() {
        new TransactionTemplate(transacoes).executeWithoutResult(transacao -> {
            eventos.publishEvent(EventosDeTeste.wege3(hoje));
            transacao.setRollbackOnly();
        });

        assertThat(canais.telegram.recebidas).isEmpty();
        assertThat(contar("SELECT count(*) FROM alerta_enviado")).isZero();
    }

    @Test
    void falhaPermanenteEmUmCanalNaoAfetaOOutroNemQuemPublicou() {
        canais.telegram.falharCom(FalhaNoEnvioException.permanente("Telegram respondeu HTTP 400: chat not found"));

        assertThatCode(() -> publicarComCommit(EventosDeTeste.wege3(hoje))).doesNotThrowAnyException();

        assertThat(canais.email.recebidas).hasSize(1);
        assertThat(statusPorCanal("WEGE3")).containsOnly(Map.entry("FALSO_TELEGRAM", "FALHOU"),
            Map.entry("FALSO_EMAIL", "ENVIADO"));
        assertThat(jdbc.queryForObject("SELECT erro FROM alerta_enviado WHERE canal = 'FALSO_TELEGRAM'", String.class))
            .isEqualTo("Telegram respondeu HTTP 400: chat not found");
    }

    @Test
    void falhaTemporariaSeRecuperaNaSegundaTentativa() {
        canais.telegram.falharCom(FalhaNoEnvioException.temporaria("timeout"));

        publicarComCommit(EventosDeTeste.wege3(hoje));

        assertThat(canais.telegram.recebidas).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT tentativas FROM alerta_enviado WHERE canal = 'FALSO_TELEGRAM'",
            Integer.class)).isEqualTo(2);
    }

    @Test
    void endpointDeTesteUsaOsCanaisLigadosSemRegistrar() throws Exception {
        mockMvc.perform(get("/api/alertas/canais"))
            .andExpect(jsonPath("$", containsInAnyOrder("FALSO_TELEGRAM", "FALSO_EMAIL")));

        mockMvc.perform(post("/api/alertas/teste"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].sucesso").value(true));

        assertThat(canais.telegram.recebidas).hasSize(1);
        assertThat(contar("SELECT count(*) FROM alerta_enviado")).isZero();
    }

    private void publicarComCommit(OportunidadeDetectada evento) {
        new TransactionTemplate(transacoes).executeWithoutResult(transacao -> eventos.publishEvent(evento));
    }

    private long contar(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }

    private Map<String, String> statusPorCanal(String ticker) {
        return Map.copyOf(jdbc.query("SELECT canal, status FROM alerta_enviado WHERE ticker = ?",
            (linha, n) -> Map.entry(linha.getString("canal"), linha.getString("status")), ticker)
            .stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class CanaisFalsos {

        final CanalFalso telegram = new CanalFalso("FALSO_TELEGRAM");
        final CanalFalso email = new CanalFalso("FALSO_EMAIL");

        @Bean
        CanalDeNotificacao canalFalsoTelegram() {
            return telegram;
        }

        @Bean
        CanalDeNotificacao canalFalsoEmail() {
            return email;
        }
    }

    /** Guarda o que "recebeu" e, se pedido, falha nas próximas chamadas. */
    static final class CanalFalso implements CanalDeNotificacao {

        private final String nome;
        final List<MensagemDeAlerta> recebidas = new CopyOnWriteArrayList<>();
        private final Deque<FalhaNoEnvioException> falhas = new ArrayDeque<>();

        CanalFalso(String nome) {
            this.nome = nome;
        }

        void falharCom(FalhaNoEnvioException falha) {
            falhas.add(falha);
        }

        synchronized void reiniciar() {
            recebidas.clear();
            falhas.clear();
        }

        @Override
        public String nome() {
            return nome;
        }

        @Override
        public synchronized void enviar(MensagemDeAlerta mensagem) {
            if (!falhas.isEmpty()) {
                FalhaNoEnvioException falha = falhas.poll();
                if (!falha.temporaria()) {
                    falhas.addFirst(falha);
                }
                throw falha;
            }
            recebidas.add(mensagem);
        }
    }
}
