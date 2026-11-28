package br.com.acoesfiis.precoteto;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Roda os métodos que se aplicam ao tipo do ativo e junta as estimativas.
 *
 * <p>É pura (sem banco e sem relógio): recebe {@link InsumosDoAtivo} já carregados.
 * Uma exceção dentro de um método vira "não calculado", nunca um teto: é o mesmo
 * <i>fail-closed</i> do filtro de qualidade. Um bug no Graham não pode gerar um teto
 * inventado, nem derrubar o cálculo do Bazin.
 */
@Component
class CalculadoraDePrecoTeto {

    private static final Logger log = LoggerFactory.getLogger(CalculadoraDePrecoTeto.class);

    private final List<MetodoDePrecoTeto> metodos;

    CalculadoraDePrecoTeto(List<MetodoDePrecoTeto> metodos) {
        this.metodos = List.copyOf(metodos);
    }

    PrecoTetoCalculado calcular(InsumosDoAtivo insumos) {
        List<Estimativa> estimativas = metodos.stream()
            .filter(m -> m.aplicaA(insumos.tipo()))
            .map(m -> estimarComSeguranca(m, insumos))
            .toList();
        return new PrecoTetoCalculado(insumos.ativoId(), insumos.ticker(), insumos.tipo(), insumos.hoje(), estimativas);
    }

    private Estimativa estimarComSeguranca(MetodoDePrecoTeto metodo, InsumosDoAtivo insumos) {
        try {
            return metodo.estimar(insumos);
        } catch (RuntimeException e) {
            log.error("Erro ao calcular {} de {}", metodo.metodo(), insumos.ticker(), e);
            return new Estimativa.NaoCalculada(metodo.metodo(), "Erro interno no cálculo; teto não considerado.");
        }
    }
}
