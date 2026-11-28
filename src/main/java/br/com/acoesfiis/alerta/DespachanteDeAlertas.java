package br.com.acoesfiis.alerta;

import br.com.acoesfiis.alerta.AlertaEnviado.DadosDoAlerta;
import br.com.acoesfiis.precoteto.OportunidadeDetectada;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Orquestra a entrega de uma oportunidade por todos os canais ligados.
 *
 * <p>Para cada canal, <b>isoladamente</b>: reserva (deduplicação + intervalo mínimo),
 * envia com retentativa e registra o resultado. "Isoladamente" é a palavra-chave: uma
 * falha no Telegram não impede o e-mail, e nenhuma exceção sai deste método. Quem
 * publicou o evento (o job de oportunidades) nunca fica sabendo que um alerta falhou,
 * e é assim que deve ser: o job já cumpriu a parte dele.
 *
 * <p>Não é um {@code @Component}: é montado no {@link AlertaConfig} com a lista de canais
 * habilitados. Sem nenhum canal ligado, simplesmente não faz nada.
 */
class DespachanteDeAlertas {

    private static final Logger log = LoggerFactory.getLogger(DespachanteDeAlertas.class);

    private final List<CanalDeNotificacao> canais;
    private final RedatorDeAlerta redator;
    private final RegistroDeAlertas registro;
    private final EnvioComRetentativa envio;

    DespachanteDeAlertas(List<CanalDeNotificacao> canais, RedatorDeAlerta redator, RegistroDeAlertas registro,
                         EnvioComRetentativa envio) {
        this.canais = List.copyOf(canais);
        this.redator = redator;
        this.registro = registro;
        this.envio = envio;
    }

    void despachar(OportunidadeDetectada evento) {
        if (canais.isEmpty()) {
            log.debug("Nenhum canal de alerta ligado; oportunidade de {} só fica registrada.", evento.ticker());
            return;
        }
        MensagemDeAlerta mensagem = redator.redigir(evento);
        for (CanalDeNotificacao canal : canais) {
            try {
                despacharPor(canal, evento, mensagem);
            } catch (RuntimeException e) {
                // Ex.: banco fora do ar ao registrar. Logamos e seguimos para o próximo canal.
                log.error("Erro ao despachar o alerta de {} pelo {}", evento.ticker(), canal.nome(), e);
            }
        }
    }

    private void despacharPor(CanalDeNotificacao canal, OportunidadeDetectada evento, MensagemDeAlerta mensagem) {
        DadosDoAlerta dados = new DadosDoAlerta(evento.ticker(), evento.dataPregao(), canal.nome(),
            evento.margemPercentual(), mensagem);
        Optional<Long> reserva;
        try {
            reserva = registro.reservar(dados);
        } catch (DataIntegrityViolationException corrida) {
            log.info("Alerta de {} pelo {} reservado por outra execução ao mesmo tempo.", evento.ticker(),
                canal.nome());
            return;
        }
        reserva.ifPresent(id -> {
            ResultadoDoEnvio resultado = envio.enviar(canal, mensagem);
            registro.concluir(id, resultado);
            if (resultado.sucesso()) {
                log.info("Alerta de {} enviado pelo {}.", evento.ticker(), canal.nome());
            }
        });
    }

    /** Manda uma mensagem de teste por cada canal, sem deduplicação nem registro. */
    List<ResultadoDoTeste> testarCanais() {
        MensagemDeAlerta teste = new MensagemDeAlerta("Teste de alertas do acoes-fiis-agent",
            "✅ Se você recebeu esta mensagem, o canal está configurado corretamente.");
        return canais.stream()
            .map(canal -> ResultadoDoTeste.de(canal.nome(), envio.enviar(canal, teste)))
            .toList();
    }

    List<String> nomesDosCanais() {
        return canais.stream().map(CanalDeNotificacao::nome).toList();
    }

    record ResultadoDoTeste(String canal, boolean sucesso, int tentativas, String erro) {

        static ResultadoDoTeste de(String canal, ResultadoDoEnvio resultado) {
            return new ResultadoDoTeste(canal, resultado.sucesso(), resultado.tentativas(), resultado.erro());
        }
    }
}
