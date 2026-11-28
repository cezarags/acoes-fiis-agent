package br.com.acoesfiis.precoteto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * Fotografia diária do preço-teto de um ativo, gravada pelo job fora do pregão.
 *
 * <p>Por que gravar, se dá para calcular na hora? Por três motivos:
 * <ol>
 *   <li><b>Custo no lugar certo:</b> o teto muda pouco (dividendos e balanços são
 *       anuais/trimestrais), mas a cotação é verificada a cada 15 minutos. Calcular uma
 *       vez por dia e só comparar durante o pregão é mais barato.</li>
 *   <li><b>Estabilidade:</b> durante o pregão o teto não "pula" porque chegou um dado
 *       novo às 11h; o usuário vê o mesmo número o dia todo.</li>
 *   <li><b>Auditoria:</b> dá para responder "qual era o teto quando o sistema disse que
 *       VALE3 estava barata?".</li>
 * </ol>
 */
@Entity
@Table(name = "preco_teto")
class PrecoTeto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ativo_id", nullable = false, updatable = false)
    private Long ativoId;

    @Column(name = "data_calculo", nullable = false, updatable = false)
    private LocalDate dataCalculo;

    @Column(name = "preco_teto")
    private BigDecimal precoTeto;

    @Enumerated(EnumType.STRING)
    private MetodoDeValuation metodo;

    @Column(name = "teto_bazin")
    private BigDecimal tetoBazin;

    @Column(name = "teto_graham")
    private BigDecimal tetoGraham;

    @Column(name = "teto_pvp")
    private BigDecimal tetoPvp;

    @Column(nullable = false)
    private String memoria;

    @Column(name = "calculado_em", nullable = false)
    private Instant calculadoEm;

    protected PrecoTeto() {
    }

    PrecoTeto(PrecoTetoCalculado calculo, Instant agora) {
        this.ativoId = Objects.requireNonNull(calculo.ativoId(), "ativoId");
        this.dataCalculo = calculo.dataCalculo();
        atualizarCom(calculo, agora);
    }

    /** Recalcular no mesmo dia substitui os valores (a UNIQUE é por ativo e dia). */
    void atualizarCom(PrecoTetoCalculado calculo, Instant agora) {
        if (!calculo.ativoId().equals(ativoId) || !calculo.dataCalculo().equals(dataCalculo)) {
            throw new IllegalArgumentException("O cálculo é de outro ativo ou de outro dia.");
        }
        Optional<Estimativa.Calculada> adotada = calculo.adotada();
        this.precoTeto = adotada.map(Estimativa.Calculada::valor).orElse(null);
        this.metodo = adotada.map(Estimativa.Calculada::metodo).orElse(null);
        this.tetoBazin = valor(calculo, MetodoDeValuation.BAZIN);
        this.tetoGraham = valor(calculo, MetodoDeValuation.GRAHAM);
        this.tetoPvp = valor(calculo, MetodoDeValuation.PRECO_SOBRE_VALOR_PATRIMONIAL);
        this.memoria = calculo.memoria();
        this.calculadoEm = Objects.requireNonNull(agora, "agora");
    }

    /** O teto que a verificação usa, se algum método tiver sido calculado. */
    Optional<TetoVigente> vigente() {
        return Optional.ofNullable(precoTeto).map(valor -> new TetoVigente(valor, metodo, dataCalculo));
    }

    private static BigDecimal valor(PrecoTetoCalculado calculo, MetodoDeValuation metodo) {
        return calculo.estimativa(metodo).map(Estimativa.Calculada::valor).orElse(null);
    }

    Long getAtivoId() {
        return ativoId;
    }

    LocalDate getDataCalculo() {
        return dataCalculo;
    }

    Optional<BigDecimal> getPrecoTeto() {
        return Optional.ofNullable(precoTeto);
    }

    Optional<MetodoDeValuation> getMetodo() {
        return Optional.ofNullable(metodo);
    }

    Optional<BigDecimal> getTetoBazin() {
        return Optional.ofNullable(tetoBazin);
    }

    Optional<BigDecimal> getTetoGraham() {
        return Optional.ofNullable(tetoGraham);
    }

    Optional<BigDecimal> getTetoPvp() {
        return Optional.ofNullable(tetoPvp);
    }

    String getMemoria() {
        return memoria;
    }

    Instant getCalculadoEm() {
        return calculadoEm;
    }
}
