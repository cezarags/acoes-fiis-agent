package br.com.acoesfiis.alerta;

import br.com.acoesfiis.precoteto.OportunidadeDetectada;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * A ponte entre o módulo de preço-teto e o de alertas.
 *
 * <p>Duas decisões aqui:
 * <ol>
 *   <li><b>{@code AFTER_COMMIT}</b>: só reagimos depois que a oportunidade foi gravada de
 *       verdade. Se a transação do preço-teto sofrer rollback, o evento é descartado e
 *       ninguém recebe um alerta de algo que não existe no banco.</li>
 *   <li><b>Fila separada (executor)</b>: o envio roda em outra thread. O job de
 *       oportunidades verifica dezenas de ativos; se cada alerta segurasse a thread do job
 *       por até 30 segundos de retentativas, a verificação inteira atrasaria.</li>
 * </ol>
 *
 * <p>O preço da fila em memória: se a aplicação cair com alertas na fila, eles se perdem
 * (e os que estavam no meio do envio ficam PENDENTE no banco). Para um uso pessoal é
 * aceitável. A evolução natural é o padrão <i>Transactional Outbox</i>: gravar o alerta
 * na mesma transação da oportunidade e ter um job que envia o que estiver pendente.
 */
class OuvinteDeOportunidades implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(OuvinteDeOportunidades.class);
    private static final long SEGUNDOS_PARA_ESVAZIAR_A_FILA = 30;

    private final DespachanteDeAlertas despachante;
    private final Executor executor;

    OuvinteDeOportunidades(DespachanteDeAlertas despachante, Executor executor) {
        this.despachante = despachante;
        this.executor = executor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void aoDetectarOportunidade(OportunidadeDetectada evento) {
        try {
            executor.execute(() -> despachante.despachar(evento));
        } catch (RejectedExecutionException filaCheia) {
            log.error("Fila de alertas cheia; o alerta de {} ({}) não será enviado.", evento.ticker(),
                evento.dataPregao());
        }
    }

    /** Ao desligar, dá um tempo para a fila esvaziar (o Spring chama {@code close} sozinho). */
    @Override
    public void close() throws InterruptedException {
        if (executor instanceof ExecutorService servico) {
            servico.shutdown();
            if (!servico.awaitTermination(SEGUNDOS_PARA_ESVAZIAR_A_FILA, TimeUnit.SECONDS)) {
                log.warn("Desligando com alertas ainda na fila: {} descartado(s).", servico.shutdownNow().size());
            }
        }
    }
}
