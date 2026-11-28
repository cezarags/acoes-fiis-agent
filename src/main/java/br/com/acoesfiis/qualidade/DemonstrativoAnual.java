package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.Optional;

/**
 * Números anuais de uma empresa (DRE e balanço), base dos critérios de ações.
 *
 * <p>Guardamos os números <b>brutos</b> (lucro, patrimônio, receita) e calculamos os
 * indicadores (ROE, margem, dívida/EBITDA) em Java. Assim o cálculo é determinístico,
 * testável e igual para todos os ativos, como pede a especificação, em vez de
 * confiar num "ROE" pronto que cada fonte calcula de um jeito.
 *
 * <p>Os valores devem estar numa mesma unidade para o mesmo ativo (ex.: R$ mil); como
 * só usamos razões entre eles, a unidade em si não importa.
 */
@Entity
@Table(name = "demonstrativo_anual")
class DemonstrativoAnual {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final int ESCALA_INDICADOR = 4;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ativo_id", nullable = false, updatable = false)
    private Long ativoId;

    @Column(nullable = false, updatable = false)
    private int ano;

    /** Opcional para bancos: "receita" de banco não é comparável à de uma indústria. */
    @Column(name = "receita_liquida", updatable = false)
    private BigDecimal receitaLiquida;

    @Column(name = "lucro_liquido", nullable = false, updatable = false)
    private BigDecimal lucroLiquido;

    @Column(name = "patrimonio_liquido", nullable = false, updatable = false)
    private BigDecimal patrimonioLiquido;

    @Column(updatable = false)
    private BigDecimal ebitda;

    /** Dívida bruta menos caixa. Negativa quando a empresa tem mais caixa que dívida. */
    @Column(name = "divida_liquida", updatable = false)
    private BigDecimal dividaLiquida;

    /** Só para bancos, em percentual (ex.: 15.2 = 15,2%). */
    @Column(name = "indice_basileia", updatable = false)
    private BigDecimal indiceBasileia;

    @Column(nullable = false, updatable = false)
    private String fonte;

    protected DemonstrativoAnual() {
    }

    DemonstrativoAnual(Long ativoId, int ano, BigDecimal receitaLiquida, BigDecimal lucroLiquido,
                       BigDecimal patrimonioLiquido, BigDecimal ebitda, BigDecimal dividaLiquida,
                       BigDecimal indiceBasileia, String fonte) {
        this.ativoId = Objects.requireNonNull(ativoId, "ativoId");
        this.ano = ano;
        this.receitaLiquida = receitaLiquida;
        this.lucroLiquido = Objects.requireNonNull(lucroLiquido, "lucroLiquido");
        this.patrimonioLiquido = Objects.requireNonNull(patrimonioLiquido, "patrimonioLiquido");
        this.ebitda = ebitda;
        this.dividaLiquida = dividaLiquida;
        this.indiceBasileia = indiceBasileia;
        this.fonte = Objects.requireNonNull(fonte, "fonte");
        if (receitaLiquida != null && receitaLiquida.signum() <= 0) {
            throw new RegraDeNegocioException("A receita líquida deve ser positiva.");
        }
    }

    boolean teveLucro() {
        return lucroLiquido.signum() > 0;
    }

    /**
     * ROE (retorno sobre o patrimônio) = lucro líquido / patrimônio líquido, em %.
     * Vazio quando o patrimônio é zero ou negativo: nesse caso a razão não tem
     * significado (a empresa deve mais do que tem), e quem chama trata como reprovação.
     */
    Optional<BigDecimal> roePercentual() {
        if (patrimonioLiquido.signum() <= 0) {
            return Optional.empty();
        }
        return Optional.of(percentual(lucroLiquido, patrimonioLiquido));
    }

    /** Margem líquida = lucro líquido / receita líquida, em %. */
    Optional<BigDecimal> margemLiquidaPercentual() {
        return Optional.ofNullable(receitaLiquida).map(receita -> percentual(lucroLiquido, receita));
    }

    int getAno() {
        return ano;
    }

    Optional<BigDecimal> getReceitaLiquida() {
        return Optional.ofNullable(receitaLiquida);
    }

    BigDecimal getLucroLiquido() {
        return lucroLiquido;
    }

    BigDecimal getPatrimonioLiquido() {
        return patrimonioLiquido;
    }

    Optional<BigDecimal> getEbitda() {
        return Optional.ofNullable(ebitda);
    }

    Optional<BigDecimal> getDividaLiquida() {
        return Optional.ofNullable(dividaLiquida);
    }

    Optional<BigDecimal> getIndiceBasileia() {
        return Optional.ofNullable(indiceBasileia);
    }

    String getFonte() {
        return fonte;
    }

    private static BigDecimal percentual(BigDecimal numerador, BigDecimal denominador) {
        return numerador.multiply(CEM).divide(denominador, ESCALA_INDICADOR, RoundingMode.HALF_EVEN);
    }
}
