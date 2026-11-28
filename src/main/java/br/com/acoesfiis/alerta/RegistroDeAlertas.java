package br.com.acoesfiis.alerta;

import br.com.acoesfiis.alerta.AlertaEnviado.DadosDoAlerta;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Decide se um alerta pode sair e registra o resultado.
 *
 * <p>Repare que o envio acontece <b>entre</b> duas transações curtas ({@link #reservar} e
 * {@link #concluir}), nunca dentro de uma. Segurar uma conexão do banco aberta enquanto
 * esperamos o Telegram responder (e às vezes tentar de novo por 30 segundos) esgotaria o
 * pool de conexões.
 *
 * <p>{@code REQUIRES_NEW}: o despachante pode rodar na fase {@code AFTER_COMMIT} da
 * transação de quem publicou o evento. Nessa fase a transação original já terminou, e
 * uma escrita que tentasse "participar" dela não seria gravada. Pedindo uma transação
 * nova, cada registro é gravado de forma independente.
 */
@Service
@Transactional(propagation = Propagation.REQUIRES_NEW)
class RegistroDeAlertas {

    private static final Logger log = LoggerFactory.getLogger(RegistroDeAlertas.class);

    private final AlertaEnviadoRepository repository;
    private final Duration intervaloMinimoPorAtivo;
    private final Clock relogio;

    RegistroDeAlertas(AlertaEnviadoRepository repository, AlertaProperties propriedades, Clock relogio) {
        this.repository = repository;
        this.intervaloMinimoPorAtivo = propriedades.intervaloMinimoPorAtivo();
        this.relogio = relogio;
    }

    /**
     * Reserva o envio, ou diz por que não enviar. Devolve o id do registro PENDENTE.
     *
     * <ol>
     *   <li><b>Duplicado</b> (mesmo ativo, pregão e canal): ignora sem gravar. Acontece se o
     *       evento for entregue duas vezes.</li>
     *   <li><b>Dentro do intervalo mínimo</b>: grava como SUPRIMIDO, para ficar a
     *       explicação, e não envia. Uma ação que continua barata por uma semana geraria
     *       um alerta por dia; o usuário pararia de ler (fadiga de alertas).</li>
     * </ol>
     *
     * <p>A chave única do banco é a última trava: se duas threads reservarem ao mesmo
     * tempo, uma delas recebe {@code DataIntegrityViolationException}.
     */
    Optional<Long> reservar(DadosDoAlerta dados) {
        if (repository.existsByTickerAndDataPregaoAndCanal(dados.ticker(), dados.dataPregao(), dados.canal())) {
            log.info("Alerta de {} ({}) pelo {} já registrado; ignorando o repetido.",
                dados.ticker(), dados.dataPregao(), dados.canal());
            return Optional.empty();
        }
        Instant agora = relogio.instant();
        if (repository.existsByTickerAndCanalAndStatusAndConcluidoEmAfter(dados.ticker(), dados.canal(),
            StatusDoAlerta.ENVIADO, agora.minus(intervaloMinimoPorAtivo))) {
            String motivo = "Já alertado pelo %s nas últimas %d hora(s).".formatted(dados.canal(),
                intervaloMinimoPorAtivo.toHours());
            repository.save(AlertaEnviado.suprimido(dados, motivo, agora));
            log.info("Alerta de {} suprimido: {}", dados.ticker(), motivo);
            return Optional.empty();
        }
        return Optional.of(repository.save(AlertaEnviado.pendente(dados, agora)).getId());
    }

    void concluir(Long id, ResultadoDoEnvio resultado) {
        AlertaEnviado alerta = repository.findById(id)
            .orElseThrow(() -> new IllegalStateException("Alerta %d não encontrado.".formatted(id)));
        alerta.concluir(resultado, relogio.instant());
    }

    @Transactional(readOnly = true)
    List<AlertaEnviado> recentes() {
        return repository.findTop50ByOrderByCriadoEmDescIdDesc();
    }
}
