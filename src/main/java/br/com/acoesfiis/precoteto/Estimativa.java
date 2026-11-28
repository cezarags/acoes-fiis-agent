package br.com.acoesfiis.precoteto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Resultado de um método de preço-teto: ou um valor com a memória de cálculo, ou o
 * motivo de não ter sido possível calcular.
 *
 * <p>Mesma ideia da {@code Disponibilidade} do filtro de qualidade: um {@code Optional}
 * vazio não diz <b>por que</b> o Graham não saiu ("a empresa teve prejuízo"). Como a
 * interface é {@code sealed}, o {@code switch} sabe que só existem esses dois casos.
 */
public sealed interface Estimativa {

    MetodoDeValuation metodo();

    /** Texto para o usuário: a conta feita ou o motivo de não ter feito. */
    String explicacao();

    /**
     * @param valor      preço-teto em reais por ação/cota, já arredondado para baixo
     * @param explicacao fórmula com os números usados, para o usuário conferir
     */
    record Calculada(MetodoDeValuation metodo, BigDecimal valor, String explicacao) implements Estimativa {
        public Calculada {
            Objects.requireNonNull(metodo, "metodo");
            Objects.requireNonNull(valor, "valor");
            Objects.requireNonNull(explicacao, "explicacao");
            if (valor.signum() <= 0) {
                throw new IllegalArgumentException("Preço-teto precisa ser positivo: " + valor);
            }
        }
    }

    record NaoCalculada(MetodoDeValuation metodo, String explicacao) implements Estimativa {
        public NaoCalculada {
            Objects.requireNonNull(metodo, "metodo");
            Objects.requireNonNull(explicacao, "explicacao");
        }
    }
}
