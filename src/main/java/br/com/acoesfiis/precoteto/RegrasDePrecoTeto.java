package br.com.acoesfiis.precoteto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Parâmetros do preço-teto e das oportunidades, lidos de {@code application.yml}
 * (prefixo {@code preco-teto}). Percentuais em pontos: {@code 6} = 6%.
 *
 * <p>Assim como no filtro de qualidade, são <b>política de investimento</b>: o yield
 * mínimo de 6% do Bazin foi pensado para a Selic e a inflação de outra época. Quem
 * quiser ser mais exigente muda a configuração, não o código. {@code @Validated} faz a
 * aplicação não subir com um valor faltando ou absurdo (um yield de 0% daria teto
 * infinito).
 */
@Validated
@ConfigurationProperties(prefix = "preco-teto")
public record RegrasDePrecoTeto(
    @Valid @NotNull Acoes acoes,
    @Valid @NotNull Fiis fiis,
    @Valid @NotNull Oportunidade oportunidade,
    @Valid @NotNull Agendamento agendamento) {

    public record Acoes(
        /** Yield mínimo do Bazin: o teto é o preço em que o dividendo médio rende isto. */
        @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal yieldMinimoPercentual,
        /** Quantos anos fechados entram na média de dividendos (ex.: 5). */
        @Min(1) @Max(10) int anosNaMediaDeDividendos,
        /** O 22,5 de Graham = P/L máximo 15 x P/VP máximo 1,5. */
        @NotNull @DecimalMin(value = "0", inclusive = false) BigDecimal multiplicadorDeGraham,
        /** Idade máxima do LPA/VPA (indicadores coletados toda semana). */
        @Min(1) int idadeMaximaDosIndicadoresEmDias,
        /** Margem de segurança mínima para virar oportunidade. */
        @NotNull @DecimalMin("0") @DecimalMax("99") BigDecimal margemMinimaPercentual) {
    }

    public record Fiis(
        /** P/VP máximo que aceitamos pagar: 1,00 = pagar no máximo o patrimônio. */
        @NotNull @DecimalMin(value = "0", inclusive = false) BigDecimal precoSobreValorPatrimonialMaximo,
        @Min(1) int idadeMaximaDoValorPatrimonialEmDias,
        @NotNull @DecimalMin("0") @DecimalMax("99") BigDecimal margemMinimaPercentual) {
    }

    public record Oportunidade(
        /** Cotação mais velha que isto não gera sinal (um preço de semana passada não é "agora"). */
        @Min(0) int idadeMaximaDaCotacaoEmDias,
        /** Teto mais velho que isto não é usado (o job pode ter falhado). */
        @Min(0) int idadeMaximaDoPrecoTetoEmDias) {
    }

    public record Agendamento(
        /** false desliga os dois jobs (usado nos testes). */
        boolean habilitado,
        /** Recalcula os tetos fora do pregão. Formato cron do Spring (com segundos). */
        @NotBlank String recalculoCron,
        /** Compara cotação e teto durante o pregão. */
        @NotBlank String verificacaoCron) {
    }
}
