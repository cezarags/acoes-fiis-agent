package br.com.acoesfiis.coleta;

import br.com.acoesfiis.coleta.provedor.IndicadoresColetados;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Fotografia semanal dos indicadores de um ativo, como a fonte os publicou.
 *
 * <p>Guardamos o histórico (uma linha por semana) em vez de sobrescrever: assim dá para
 * ver a evolução do P/L e saber qual número estava valendo quando um sinal foi gerado.
 * Isso é o que torna uma decisão auditável depois.
 */
@Entity
@Table(name = "indicador_fundamentalista")
class IndicadorFundamentalista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ativo_id", nullable = false, updatable = false)
    private Long ativoId;

    @Column(name = "data_referencia", nullable = false, updatable = false)
    private LocalDate dataReferencia;

    @Column(name = "preco_lucro", updatable = false)
    private BigDecimal precoLucro;

    @Column(name = "preco_valor_patrimonial", updatable = false)
    private BigDecimal precoValorPatrimonial;

    @Column(name = "valor_patrimonial_por_acao", updatable = false)
    private BigDecimal valorPatrimonialPorAcao;

    @Column(name = "lucro_por_acao", updatable = false)
    private BigDecimal lucroPorAcao;

    @Column(name = "dividend_yield", updatable = false)
    private BigDecimal dividendYield;

    @Column(name = "margem_liquida", updatable = false)
    private BigDecimal margemLiquida;

    @Column(name = "ev_ebitda", updatable = false)
    private BigDecimal evEbitda;

    @Column(name = "valor_de_mercado", updatable = false)
    private BigDecimal valorDeMercado;

    @Column(nullable = false, updatable = false)
    private String fonte;

    protected IndicadorFundamentalista() {
    }

    IndicadorFundamentalista(Long ativoId, LocalDate dataReferencia, IndicadoresColetados valores, String fonte) {
        this.ativoId = Objects.requireNonNull(ativoId, "ativoId");
        this.dataReferencia = Objects.requireNonNull(dataReferencia, "dataReferencia");
        this.fonte = Objects.requireNonNull(fonte, "fonte");
        this.precoLucro = valores.precoLucro();
        this.precoValorPatrimonial = valores.precoValorPatrimonial();
        this.valorPatrimonialPorAcao = valores.valorPatrimonialPorAcao();
        this.lucroPorAcao = valores.lucroPorAcao();
        this.dividendYield = valores.dividendYield();
        this.margemLiquida = valores.margemLiquida();
        this.evEbitda = valores.evEbitda();
        this.valorDeMercado = valores.valorDeMercado();
    }

    Long getAtivoId() {
        return ativoId;
    }

    LocalDate getDataReferencia() {
        return dataReferencia;
    }

    BigDecimal getPrecoLucro() {
        return precoLucro;
    }

    BigDecimal getValorPatrimonialPorAcao() {
        return valorPatrimonialPorAcao;
    }

    BigDecimal getLucroPorAcao() {
        return lucroPorAcao;
    }

    BigDecimal getDividendYield() {
        return dividendYield;
    }

    String getFonte() {
        return fonte;
    }
}
