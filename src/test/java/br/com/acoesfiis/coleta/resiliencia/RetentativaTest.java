package br.com.acoesfiis.coleta.resiliencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.acoesfiis.coleta.provedor.FalhaNoProvedorException;
import br.com.acoesfiis.coleta.provedor.LimiteDeRequisicoesException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class RetentativaTest {

    private final List<Duration> esperas = new ArrayList<>();

    private Retentativa retentativa(int tentativas, double jitter) {
        return new Retentativa(tentativas, Duration.ofSeconds(1), Duration.ofSeconds(10), esperas::add, () -> jitter);
    }

    @Test
    void sucessoNaPrimeiraNaoEspera() {
        assertThat(retentativa(3, 0).executar("x", () -> "ok")).isEqualTo("ok");
        assertThat(esperas).isEmpty();
    }

    @Test
    void falhaTemporariaEhRepetidaComBackoffExponencial() {
        AtomicInteger chamadas = new AtomicInteger();

        String resultado = retentativa(4, 0).executar("x", () -> {
            if (chamadas.incrementAndGet() < 4) {
                throw new FalhaNoProvedorException("timeout", true);
            }
            return "ok";
        });

        assertThat(resultado).isEqualTo("ok");
        assertThat(esperas).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(4));
    }

    @Test
    void falhaPermanenteNaoEhRepetida() {
        AtomicInteger chamadas = new AtomicInteger();

        assertThatThrownBy(() -> retentativa(5, 0).executar("x", () -> {
            chamadas.incrementAndGet();
            throw new FalhaNoProvedorException("token inválido", false);
        })).hasMessage("token inválido");

        assertThat(chamadas).hasValue(1);
        assertThat(esperas).isEmpty();
    }

    @Test
    void desisteDepoisDoMaximoDeTentativas() {
        AtomicInteger chamadas = new AtomicInteger();

        assertThatThrownBy(() -> retentativa(3, 0).executar("x", () -> {
            chamadas.incrementAndGet();
            throw new FalhaNoProvedorException("503", true);
        })).isInstanceOf(FalhaNoProvedorException.class);

        assertThat(chamadas).hasValue(3);
        assertThat(esperas).hasSize(2);
    }

    @Test
    void jitterAcrescentaAteMetadeDaEspera() {
        Retentativa comJitterMaximo = retentativa(2, 1.0);

        assertThat(comJitterMaximo.pausaAntesDaTentativa(2, new FalhaNoProvedorException("x", true)))
            .isEqualTo(Duration.ofMillis(1500));
    }

    @Test
    void esperaNuncaPassaDoTeto() {
        assertThat(retentativa(30, 0).pausaAntesDaTentativa(10, new FalhaNoProvedorException("x", true)))
            .isEqualTo(Duration.ofSeconds(10));
    }

    @Test
    void retryAfterDaFonteTemPrioridadeMasRespeitaOTeto() {
        Retentativa r = retentativa(3, 0);

        assertThat(r.pausaAntesDaTentativa(2, new LimiteDeRequisicoesException("429", Duration.ofSeconds(3))))
            .isEqualTo(Duration.ofSeconds(3));
        assertThat(r.pausaAntesDaTentativa(2, new LimiteDeRequisicoesException("429", Duration.ofHours(1))))
            .isEqualTo(Duration.ofSeconds(10));
    }

    @Test
    void retryAfterMaiorQueOTetoDesisteNaHora() {
        AtomicInteger chamadas = new AtomicInteger();

        // "Volte em 1 hora" (cota do mês esgotada): esperar 10 s e tentar de novo só gasta
        // mais uma requisição recusada. Desistimos e deixamos a coleta interromper o job.
        assertThatThrownBy(() -> retentativa(3, 0).executar("x", () -> {
            chamadas.incrementAndGet();
            throw new LimiteDeRequisicoesException("429", Duration.ofHours(1));
        })).isInstanceOf(LimiteDeRequisicoesException.class);

        assertThat(chamadas).hasValue(1);
        assertThat(esperas).isEmpty();
    }
}
