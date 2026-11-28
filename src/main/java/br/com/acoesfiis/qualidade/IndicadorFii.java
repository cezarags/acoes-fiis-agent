package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * Indicadores de um FII numa data de referência, tirados do relatório gerencial ou do
 * informe mensal da CVM.
 */
@Entity
@Table(name = "indicador_fii")
class IndicadorFii {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ativo_id", nullable = false, updatable = false)
    private Long ativoId;

    @Column(name = "data_referencia", nullable = false, updatable = false)
    private LocalDate dataReferencia;

    @Column(name = "valor_patrimonial_por_cota", nullable = false, updatable = false)
    private BigDecimal valorPatrimonialPorCota;

    /** Em % da área (ex.: 7.5 = 7,5%). Vazio para FII de papel. */
    @Column(name = "vacancia_fisica_percentual", updatable = false)
    private BigDecimal vacanciaFisicaPercentual;

    /**
     * Peso do maior imóvel, inquilino ou devedor, em % da receita ou do patrimônio.
     * É o nosso indicador objetivo de "qualidade/risco da carteira": quanto mais
     * concentrado, mais um único problema derruba o fundo inteiro.
     *
     * <p>Opcional desde a V7: a coleta automática (brapi) traz o VP por cota, mas não traz
     * esse dado. Nulo = "esta fonte não informou", e o critério procura outro relatório.
     */
    @Column(name = "maior_exposicao_percentual", updatable = false)
    private BigDecimal maiorExposicaoPercentual;

    @Column(nullable = false, updatable = false)
    private String fonte;

    protected IndicadorFii() {
    }

    IndicadorFii(Long ativoId, LocalDate dataReferencia, BigDecimal valorPatrimonialPorCota,
                 BigDecimal vacanciaFisicaPercentual, BigDecimal maiorExposicaoPercentual, String fonte) {
        this.ativoId = Objects.requireNonNull(ativoId, "ativoId");
        this.dataReferencia = Objects.requireNonNull(dataReferencia, "dataReferencia");
        this.valorPatrimonialPorCota = Objects.requireNonNull(valorPatrimonialPorCota, "valorPatrimonialPorCota");
        this.vacanciaFisicaPercentual = vacanciaFisicaPercentual;
        this.maiorExposicaoPercentual = maiorExposicaoPercentual;
        this.fonte = Objects.requireNonNull(fonte, "fonte");
        if (valorPatrimonialPorCota.signum() <= 0) {
            throw new RegraDeNegocioException("O valor patrimonial por cota deve ser positivo.");
        }
    }

    LocalDate getDataReferencia() {
        return dataReferencia;
    }

    BigDecimal getValorPatrimonialPorCota() {
        return valorPatrimonialPorCota;
    }

    Optional<BigDecimal> getVacanciaFisicaPercentual() {
        return Optional.ofNullable(vacanciaFisicaPercentual);
    }

    Optional<BigDecimal> getMaiorExposicaoPercentual() {
        return Optional.ofNullable(maiorExposicaoPercentual);
    }

    String getFonte() {
        return fonte;
    }
}
