package br.com.acoesfiis.ativo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Provento anunciado por um ativo (dividendo, JCP, rendimento ou amortização). */
@Entity
@Table(name = "provento")
class Provento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ativo_id", nullable = false, updatable = false)
    private Ativo ativo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TipoProvento tipo;

    @Column(name = "valor_por_cota", nullable = false, updatable = false)
    private BigDecimal valorPorCota;

    @Column(name = "data_com", nullable = false, updatable = false)
    private LocalDate dataCom;

    @Column(name = "data_pagamento")
    private LocalDate dataPagamento;

    @Column(nullable = false, updatable = false)
    private String fonte;

    protected Provento() {
    }

    Provento(Ativo ativo, TipoProvento tipo, BigDecimal valorPorCota, LocalDate dataCom,
             LocalDate dataPagamento, String fonte) {
        this.ativo = Objects.requireNonNull(ativo, "ativo");
        this.tipo = Objects.requireNonNull(tipo, "tipo");
        this.valorPorCota = Objects.requireNonNull(valorPorCota, "valorPorCota");
        this.dataCom = Objects.requireNonNull(dataCom, "dataCom");
        this.dataPagamento = dataPagamento;
        this.fonte = Objects.requireNonNull(fonte, "fonte");
    }

    TipoProvento getTipo() {
        return tipo;
    }

    BigDecimal getValorPorCota() {
        return valorPorCota;
    }

    LocalDate getDataCom() {
        return dataCom;
    }

    LocalDate getDataPagamento() {
        return dataPagamento;
    }

    String getFonte() {
        return fonte;
    }
}
