package br.com.acoesfiis.alerta;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A espera é falsa: anotamos o que foi pedido em vez de dormir, e o teste roda em milissegundos. */
class EnvioComRetentativaTest {

    private static final MensagemDeAlerta MENSAGEM = new MensagemDeAlerta("assunto", "corpo");

    private final List<Duration> esperas = new ArrayList<>();
    private final EnvioComRetentativa envio = new EnvioComRetentativa(3, Duration.ofSeconds(2),
        Duration.ofSeconds(30), esperas::add);

    @Test
    void sucessoDePrimeiraNaoEspera() {
        CanalRoteirizado canal = new CanalRoteirizado();

        ResultadoDoEnvio resultado = envio.enviar(canal, MENSAGEM);

        assertThat(resultado).isEqualTo(ResultadoDoEnvio.sucesso(1));
        assertThat(esperas).isEmpty();
        assertThat(canal.chamadas).isEqualTo(1);
    }

    @Test
    void falhaTemporariaTentaDeNovoComBackoffExponencial() {
        CanalRoteirizado canal = new CanalRoteirizado(
            FalhaNoEnvioException.temporaria("timeout"), FalhaNoEnvioException.temporaria("timeout"));

        ResultadoDoEnvio resultado = envio.enviar(canal, MENSAGEM);

        assertThat(resultado).isEqualTo(ResultadoDoEnvio.sucesso(3));
        assertThat(esperas).containsExactly(Duration.ofSeconds(2), Duration.ofSeconds(4));
    }

    @Test
    void falhaPermanenteNaoGastaTentativas() {
        CanalRoteirizado canal = new CanalRoteirizado(FalhaNoEnvioException.permanente("chat not found"));

        ResultadoDoEnvio resultado = envio.enviar(canal, MENSAGEM);

        assertThat(resultado).isEqualTo(ResultadoDoEnvio.falha(1, "chat not found"));
        assertThat(esperas).isEmpty();
    }

    @Test
    void esgotarAsTentativasDevolveFalhaSemLancarExcecao() {
        CanalRoteirizado canal = new CanalRoteirizado(FalhaNoEnvioException.temporaria("fora do ar"),
            FalhaNoEnvioException.temporaria("fora do ar"), FalhaNoEnvioException.temporaria("ainda fora"));

        ResultadoDoEnvio resultado = envio.enviar(canal, MENSAGEM);

        assertThat(resultado).isEqualTo(ResultadoDoEnvio.falha(3, "ainda fora"));
        assertThat(canal.chamadas).isEqualTo(3);
    }

    @Test
    void respeitaOTempoPedidoPeloServicoComTeto() {
        CanalRoteirizado canal = new CanalRoteirizado(
            FalhaNoEnvioException.temporariaComEspera("429", Duration.ofSeconds(7)),
            FalhaNoEnvioException.temporariaComEspera("429", Duration.ofHours(1)));

        envio.enviar(canal, MENSAGEM);

        assertThat(esperas).containsExactly(Duration.ofSeconds(7), Duration.ofSeconds(30));
    }

    @Test
    void bugNoAdaptadorViraFalhaENaoEscapa() {
        CanalRoteirizado canal = new CanalRoteirizado(new NullPointerException("ops"));

        ResultadoDoEnvio resultado = envio.enviar(canal, MENSAGEM);

        assertThat(resultado.sucesso()).isFalse();
        assertThat(resultado.erro()).isEqualTo("Erro inesperado: NullPointerException");
    }

    /** Canal que lança, em ordem, as exceções do roteiro e depois passa a funcionar. */
    private static final class CanalRoteirizado implements CanalDeNotificacao {

        private final Deque<RuntimeException> roteiro;
        private int chamadas;

        CanalRoteirizado(RuntimeException... falhas) {
            this.roteiro = new ArrayDeque<>(List.of(falhas));
        }

        @Override
        public String nome() {
            return "ROTEIRIZADO";
        }

        @Override
        public void enviar(MensagemDeAlerta mensagem) {
            chamadas++;
            if (!roteiro.isEmpty()) {
                throw roteiro.poll();
            }
        }
    }
}
