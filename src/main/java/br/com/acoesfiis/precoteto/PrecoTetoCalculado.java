package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.TipoAtivo;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * O preço-teto de um ativo num dia: todas as estimativas e a que foi adotada.
 *
 * <p>Regra de combinação: <b>o menor teto calculado vence</b>. Se o Bazin diz R$ 20 e o
 * Graham diz R$ 21,21, o teto é R$ 20. Para ser oportunidade, o preço precisa estar
 * barato pelos dois critérios. É a escolha conservadora (perde algumas oportunidades,
 * mas evita pagar caro porque um método só foi otimista).
 *
 * <p>Como no {@code ResultadoDaAvaliacao}, a escolha é <b>derivada</b> das estimativas,
 * não um campo solto: não dá para montar um objeto em que o teto adotado não seja o
 * menor.
 */
record PrecoTetoCalculado(Long ativoId, String ticker, TipoAtivo tipo, LocalDate dataCalculo,
                          List<Estimativa> estimativas) {

    PrecoTetoCalculado {
        Objects.requireNonNull(ativoId, "ativoId");
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(dataCalculo, "dataCalculo");
        estimativas = List.copyOf(estimativas);
    }

    /** A estimativa adotada (o menor teto calculado), ou vazio se nenhum método funcionou. */
    Optional<Estimativa.Calculada> adotada() {
        return estimativas.stream()
            .filter(Estimativa.Calculada.class::isInstance)
            .map(Estimativa.Calculada.class::cast)
            .min(Comparator.comparing(Estimativa.Calculada::valor));
    }

    Optional<Estimativa.Calculada> estimativa(MetodoDeValuation metodo) {
        return estimativas.stream()
            .filter(e -> e.metodo() == metodo)
            .filter(Estimativa.Calculada.class::isInstance)
            .map(Estimativa.Calculada.class::cast)
            .findFirst();
    }

    /** Memória de cálculo de todos os métodos, uma linha por método. */
    String memoria() {
        return String.join("\n", estimativas.stream().map(e -> e.metodo() + ": " + e.explicacao()).toList());
    }
}
