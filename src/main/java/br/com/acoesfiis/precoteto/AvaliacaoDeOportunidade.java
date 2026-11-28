package br.com.acoesfiis.precoteto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * O que a verificação concluiu sobre um ativo, com os números e o motivo.
 *
 * <p>Os campos numéricos ficam nulos quando o veredito é {@code SEM_PRECO_TETO} ou
 * {@code SEM_COTACAO}: aí não há conta a mostrar, só o motivo.
 *
 * @param margemPercentual (teto - preço) / teto, em %; negativa quando acima do teto
 * @param alertas          riscos que o filtro de qualidade apontou (ex.: estatal)
 */
public record AvaliacaoDeOportunidade(String ticker, Veredito veredito, BigDecimal preco, LocalDate dataPregao,
                                      String origemDaCotacao, BigDecimal precoTeto, MetodoDeValuation metodo,
                                      BigDecimal margemPercentual, BigDecimal margemMinimaPercentual, String motivo,
                                      List<String> alertas) {

    public AvaliacaoDeOportunidade {
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(veredito, "veredito");
        Objects.requireNonNull(motivo, "motivo");
        alertas = List.copyOf(alertas);
    }

    public boolean oportunidade() {
        return veredito == Veredito.OPORTUNIDADE;
    }
}
