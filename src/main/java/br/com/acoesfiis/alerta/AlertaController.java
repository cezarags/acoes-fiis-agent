package br.com.acoesfiis.alerta;

import br.com.acoesfiis.alerta.DespachanteDeAlertas.ResultadoDoTeste;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Consulta dos alertas registrados e teste dos canais configurados. */
@RestController
class AlertaController {

    private final RegistroDeAlertas registro;
    private final DespachanteDeAlertas despachante;

    AlertaController(RegistroDeAlertas registro, DespachanteDeAlertas despachante) {
        this.registro = registro;
        this.despachante = despachante;
    }

    /** Os 50 alertas mais recentes, inclusive os suprimidos e os que falharam (com o motivo). */
    @GetMapping("/api/alertas")
    List<AlertaResposta> listar() {
        return registro.recentes().stream().map(AlertaResposta::de).toList();
    }

    /** Canais ligados nesta instância. Lista vazia = nenhum alerta sairá. */
    @GetMapping("/api/alertas/canais")
    List<String> canais() {
        return despachante.nomesDosCanais();
    }

    /**
     * Manda uma mensagem de teste por cada canal ligado e diz se deu certo. É o jeito de
     * conferir o token e o chat id sem esperar uma oportunidade de verdade.
     */
    @PostMapping("/api/alertas/teste")
    List<ResultadoDoTeste> testar() {
        return despachante.testarCanais();
    }

    record AlertaResposta(String ticker, LocalDate dataPregao, String canal, StatusDoAlerta status,
                          BigDecimal margemPercentual, String assunto, int tentativas, String erro,
                          Instant criadoEm, Instant concluidoEm) {

        static AlertaResposta de(AlertaEnviado a) {
            return new AlertaResposta(a.getTicker(), a.getDataPregao(), a.getCanal(), a.getStatus(),
                a.getMargemPercentual(), a.getAssunto(), a.getTentativas(), a.getErro(), a.getCriadoEm(),
                a.getConcluidoEm());
        }
    }
}
