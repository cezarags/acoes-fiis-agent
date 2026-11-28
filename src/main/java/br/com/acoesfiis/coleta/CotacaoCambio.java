package br.com.acoesfiis.coleta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** Cotação de um par de moedas (ex.: USD-BRL), como a fonte publicou. */
@Entity
@Table(name = "cotacao_cambio")
class CotacaoCambio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private String par;

    @Column(nullable = false, updatable = false)
    private BigDecimal compra;

    @Column(nullable = false, updatable = false)
    private BigDecimal venda;

    @Column(name = "momento_cotacao", nullable = false, updatable = false)
    private Instant momentoCotacao;

    @Column(name = "coletada_em", nullable = false, updatable = false)
    private Instant coletadaEm;

    @Column(nullable = false, updatable = false)
    private String fonte;

    protected CotacaoCambio() {
    }

    CotacaoCambio(String par, BigDecimal compra, BigDecimal venda, Instant momentoCotacao, Instant coletadaEm,
                  String fonte) {
        this.par = Objects.requireNonNull(par, "par");
        this.compra = Objects.requireNonNull(compra, "compra");
        this.venda = Objects.requireNonNull(venda, "venda");
        this.momentoCotacao = Objects.requireNonNull(momentoCotacao, "momentoCotacao");
        this.coletadaEm = Objects.requireNonNull(coletadaEm, "coletadaEm");
        this.fonte = Objects.requireNonNull(fonte, "fonte");
    }

    String getPar() {
        return par;
    }

    BigDecimal getCompra() {
        return compra;
    }

    BigDecimal getVenda() {
        return venda;
    }

    Instant getMomentoCotacao() {
        return momentoCotacao;
    }

    String getFonte() {
        return fonte;
    }
}
