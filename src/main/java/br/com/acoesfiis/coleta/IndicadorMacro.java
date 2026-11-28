package br.com.acoesfiis.coleta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Valor de uma série macroeconômica (Selic, IPCA...) numa data, com a unidade da fonte. */
@Entity
@Table(name = "indicador_macro")
class IndicadorMacro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private String serie;

    @Column(name = "data_referencia", nullable = false, updatable = false)
    private LocalDate dataReferencia;

    @Column(nullable = false, updatable = false)
    private BigDecimal valor;

    @Column(updatable = false)
    private String unidade;

    @Column(nullable = false, updatable = false)
    private String fonte;

    protected IndicadorMacro() {
    }

    IndicadorMacro(String serie, LocalDate dataReferencia, BigDecimal valor, String unidade, String fonte) {
        this.serie = Objects.requireNonNull(serie, "serie");
        this.dataReferencia = Objects.requireNonNull(dataReferencia, "dataReferencia");
        this.valor = Objects.requireNonNull(valor, "valor");
        this.unidade = unidade;
        this.fonte = Objects.requireNonNull(fonte, "fonte");
    }

    String getSerie() {
        return serie;
    }

    LocalDate getDataReferencia() {
        return dataReferencia;
    }

    BigDecimal getValor() {
        return valor;
    }

    String getUnidade() {
        return unidade;
    }

    String getFonte() {
        return fonte;
    }
}
