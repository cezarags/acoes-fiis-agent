package br.com.acoesfiis.alerta;

import br.com.acoesfiis.coleta.resiliencia.Espera;
import java.time.Duration;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Envia por um canal tentando de novo nas falhas temporárias, com backoff exponencial
 * (2s, 4s, 8s... até o teto).
 *
 * <p>A regra mais importante: <b>este método nunca lança exceção</b>. Ele devolve um
 * {@link ResultadoDoEnvio}. Um Telegram fora do ar não pode derrubar o job de
 * oportunidades nem impedir que o e-mail seja enviado.
 *
 * <p>Por que não reaproveitar a {@code Retentativa} da coleta? Ela está amarrada às
 * exceções do provedor de dados de mercado. Reaproveitamos só a {@link Espera} (a
 * abstração de "dormir", que deixa o teste instantâneo). Se um terceiro módulo precisar
 * de retry, aí vale extrair uma retentativa genérica para {@code shared}: duplicar duas
 * vezes é tolerável, três já é um padrão pedindo para virar código comum.
 */
class EnvioComRetentativa {

    private static final Logger log = LoggerFactory.getLogger(EnvioComRetentativa.class);

    private final int maximoDeTentativas;
    private final Duration esperaInicial;
    private final Duration esperaMaxima;
    private final Espera espera;

    EnvioComRetentativa(int maximoDeTentativas, Duration esperaInicial, Duration esperaMaxima, Espera espera) {
        if (maximoDeTentativas < 1) {
            throw new IllegalArgumentException("É preciso ao menos 1 tentativa.");
        }
        this.maximoDeTentativas = maximoDeTentativas;
        this.esperaInicial = Objects.requireNonNull(esperaInicial);
        this.esperaMaxima = Objects.requireNonNull(esperaMaxima);
        this.espera = Objects.requireNonNull(espera);
    }

    ResultadoDoEnvio enviar(CanalDeNotificacao canal, MensagemDeAlerta mensagem) {
        for (int tentativa = 1; ; tentativa++) {
            try {
                canal.enviar(mensagem);
                return ResultadoDoEnvio.sucesso(tentativa);
            } catch (FalhaNoEnvioException falha) {
                if (!falha.temporaria() || tentativa >= maximoDeTentativas) {
                    log.warn("Alerta pelo {} não enviado após {} tentativa(s): {}",
                        canal.nome(), tentativa, falha.getMessage());
                    return ResultadoDoEnvio.falha(tentativa, falha.getMessage());
                }
                Duration pausa = pausaAntesDaTentativa(tentativa + 1, falha);
                log.info("Alerta pelo {} falhou (tentativa {}/{}): {}. Nova tentativa em {} ms.",
                    canal.nome(), tentativa, maximoDeTentativas, falha.getMessage(), pausa.toMillis());
                espera.esperar(pausa);
            } catch (RuntimeException inesperada) {
                // Um adaptador com bug (NullPointerException...) não deveria escapar daqui.
                // Tratamos como permanente: repetir um bug dá o mesmo bug.
                log.error("Erro inesperado no canal {}", canal.nome(), inesperada);
                return ResultadoDoEnvio.falha(tentativa,
                    "Erro inesperado: " + inesperada.getClass().getSimpleName());
            }
        }
    }

    /** Pausa antes da tentativa {@code proxima} (2, 3, ...). */
    Duration pausaAntesDaTentativa(int proxima, FalhaNoEnvioException falha) {
        Duration pausa = falha.aguardar()
            .orElseGet(() -> esperaInicial.multipliedBy(1L << Math.min(proxima - 2, 20)));
        return pausa.compareTo(esperaMaxima) <= 0 ? pausa : esperaMaxima;
    }
}
