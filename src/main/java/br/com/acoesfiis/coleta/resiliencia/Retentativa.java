package br.com.acoesfiis.coleta.resiliencia;

import br.com.acoesfiis.coleta.provedor.FalhaNoProvedorException;
import br.com.acoesfiis.coleta.provedor.LimiteDeRequisicoesException;
import java.time.Duration;
import java.util.Objects;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Executa uma chamada e, se ela falhar de forma <b>temporária</b>, tenta de novo com
 * <b>backoff exponencial com jitter</b>.
 *
 * <ul>
 *   <li><b>Exponencial</b> (1s, 2s, 4s...): se a fonte está sobrecarregada, insistir no
 *       mesmo ritmo piora a sobrecarga. Esperar cada vez mais dá tempo de ela se recuperar.</li>
 *   <li><b>Jitter</b> (um pouco de aleatoriedade): sem ele, vários clientes que falharam
 *       juntos voltam juntos, todos no mesmo segundo ("thundering herd").</li>
 *   <li><b>Retry-After</b>: se a fonte disse quanto esperar (HTTP 429), obedecemos. Se ela
 *       pedir mais do que a nossa espera máxima, desistimos na hora em vez de travar a
 *       coleta inteira dormindo.</li>
 * </ul>
 *
 * <p>Falhas permanentes são relançadas na hora, sem gastar tentativas.
 *
 * <p>Poderíamos usar Resilience4j ou Spring Retry. Optamos por ~60 linhas próprias porque
 * o comportamento fica visível e testável, e a necessidade ainda é pequena. Se o projeto
 * precisar de circuit breaker, bulkhead e métricas, vale migrar para o Resilience4j.
 */
public class Retentativa {

    private static final Logger log = LoggerFactory.getLogger(Retentativa.class);

    private final int maximoDeTentativas;
    private final Duration esperaInicial;
    private final Duration esperaMaxima;
    private final Espera espera;
    private final DoubleSupplier aleatorio;

    public Retentativa(int maximoDeTentativas, Duration esperaInicial, Duration esperaMaxima,
                       Espera espera, DoubleSupplier aleatorio) {
        if (maximoDeTentativas < 1) {
            throw new IllegalArgumentException("É preciso ao menos 1 tentativa.");
        }
        this.maximoDeTentativas = maximoDeTentativas;
        this.esperaInicial = Objects.requireNonNull(esperaInicial);
        this.esperaMaxima = Objects.requireNonNull(esperaMaxima);
        this.espera = Objects.requireNonNull(espera);
        this.aleatorio = Objects.requireNonNull(aleatorio);
    }

    public <T> T executar(String descricao, Supplier<T> chamada) {
        for (int tentativa = 1; ; tentativa++) {
            try {
                return chamada.get();
            } catch (FalhaNoProvedorException falha) {
                if (!falha.temporaria() || tentativa >= maximoDeTentativas || pedeEsperaLongaDemais(falha)) {
                    throw falha;
                }
                Duration pausa = pausaAntesDaTentativa(tentativa + 1, falha);
                log.warn("{} falhou (tentativa {}/{}): {}. Nova tentativa em {} ms.",
                    descricao, tentativa, maximoDeTentativas, falha.getMessage(), pausa.toMillis());
                espera.esperar(pausa);
            }
        }
    }

    /**
     * Um 429 com {@code Retry-After} maior que a nossa espera máxima (ex.: "volte em 1
     * hora", porque a cota do mês acabou) não deve ser repetido daqui a 30 s: a fonte já
     * avisou que vai recusar. Desistimos na hora e quem chama decide (a coleta interrompe
     * o job, em vez de gastar mais requisições recusadas nos outros ativos).
     */
    private boolean pedeEsperaLongaDemais(FalhaNoProvedorException falha) {
        return falha instanceof LimiteDeRequisicoesException limite
            && limite.aguardar().map(aguardar -> aguardar.compareTo(esperaMaxima) > 0).orElse(false);
    }

    /** Pausa antes da tentativa {@code proxima} (2, 3, ...). */
    Duration pausaAntesDaTentativa(int proxima, FalhaNoProvedorException falha) {
        if (falha instanceof LimiteDeRequisicoesException limite && limite.aguardar().isPresent()) {
            return menor(limite.aguardar().get(), esperaMaxima);
        }
        // 2^(proxima-2) * inicial: 1x, 2x, 4x... com jitter de até +50%.
        long base = esperaInicial.toMillis() << Math.min(proxima - 2, 20);
        long comJitter = base + (long) (base * 0.5 * aleatorio.getAsDouble());
        return menor(Duration.ofMillis(comJitter), esperaMaxima);
    }

    private static Duration menor(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }
}
