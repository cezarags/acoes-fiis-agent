package br.com.acoesfiis.qualidade;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Limites dos critérios de qualidade, lidos de {@code application.yml} (prefixo
 * {@code qualidade}).
 *
 * <p>Por que configurável? Porque limites como "ROE mínimo de 12%" são <b>política de
 * investimento</b>, não verdade universal. Mudar a política não deve exigir mudar
 * código, só configuração (e o teste de cada critério continua valendo).
 *
 * <p>{@code @Validated} faz a aplicação <b>falhar ao subir</b> se um limite estiver
 * faltando ou fora da faixa. É melhor do que descobrir em produção que o ROE mínimo
 * ficou nulo e todo mundo passou no filtro.
 *
 * <p>Todos os percentuais estão em "pontos percentuais": {@code 12} significa 12%.
 */
@Validated
@ConfigurationProperties(prefix = "qualidade")
public record RegrasDeQualidade(
    @Valid @NotNull Historico historico,
    @Valid @NotNull Acoes acoes,
    @Valid @NotNull Fiis fiis,
    /** Se true, ativo com CONTROLE_ESTATAL é reprovado; se false, só gera alerta. */
    boolean bloquearControleEstatal) {

    /** Quanto histórico anual exigimos de uma empresa. */
    public record Historico(
        /** Anos consecutivos mínimos de demonstrativos (ex.: 5). */
        @Min(1) int anosMinimos,
        /** Até quantos anos olhamos para trás (ex.: 10). */
        @Min(1) int anosMaximos,
        /**
         * Quantos anos o demonstrativo mais recente pode estar atrasado em relação ao
         * último ano fechado. Com 1, em 2026 aceitamos 2025 ou 2024 (o balanço de 2025
         * só sai em março de 2026).
         */
        @Min(0) @Max(3) int defasagemMaximaEmAnos) {
    }

    public record Acoes(
        @NotNull @DecimalMin("0") BigDecimal roeMinimoPercentual,
        /** Em quantos % dos anos o ROE precisa ficar acima do mínimo (ex.: 80). */
        @NotNull @DecimalMin("1") @DecimalMax("100") BigDecimal proporcaoMinimaDeAnosComRoePercentual,
        @Min(0) int anosComPrejuizoTolerados,
        @NotNull @DecimalMin("0") BigDecimal dividaLiquidaSobreEbitdaMaxima,
        @NotNull @DecimalMin("0") BigDecimal indiceDeBasileiaMinimoPercentual,
        /** A pior margem do período precisa ser pelo menos este % da margem média. */
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal margemMinimaSobreMediaPercentual,
        /** Últimos N anos fechados que precisam ter pago dividendo ou JCP. */
        @Min(1) int anosComDividendosMinimos,
        @NotEmpty Set<SegmentoDeListagem> segmentosAceitos) {
    }

    public record Fiis(
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal vacanciaMaximaPercentual,
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal concentracaoMaximaPercentual,
        @NotNull @DecimalMin("0") BigDecimal precoSobreValorPatrimonialMinimo,
        @NotNull @DecimalMin("0") BigDecimal precoSobreValorPatrimonialMaximo,
        /** Janela, em meses fechados, para contar os rendimentos pagos (ex.: 12). */
        @Min(1) int janelaDeRendimentosEmMeses,
        /** Quantos meses da janela precisam ter rendimento (ex.: 11 de 12). */
        @Min(1) int mesesComRendimentoMinimos,
        @Min(1) int idadeMaximaDosIndicadoresEmDias,
        @Min(1) int idadeMaximaDaCotacaoEmDias) {
    }
}
