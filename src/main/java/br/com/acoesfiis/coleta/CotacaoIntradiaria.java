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

/**
 * Preço de um ativo durante o pregão, coletado a cada 15 minutos.
 *
 * <p>Fica separado da tabela {@code cotacao} (candle diário) porque são coisas
 * diferentes: o candle é o resumo oficial do dia; a cotação intradiária é uma
 * "fotografia" usada para alertas ("caiu abaixo do preço-teto agora?"). Misturar as
 * duas numa tabela obrigaria a ter OHLC parcial, que não é um candle de verdade.
 *
 * <p>Guarda só o {@code ativoId}, como a {@code Posicao} da carteira: o módulo coleta
 * não navega para a entidade {@code Ativo}, que pertence a outro módulo.
 */
@Entity
@Table(name = "cotacao_intradiaria")
class CotacaoIntradiaria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ativo_id", nullable = false, updatable = false)
    private Long ativoId;

    @Column(nullable = false, updatable = false)
    private BigDecimal preco;

    /** Instante do negócio segundo a fonte. */
    @Column(name = "momento_cotacao", nullable = false, updatable = false)
    private Instant momentoCotacao;

    /** Instante em que nós lemos o dado. A diferença entre os dois é o atraso da fonte. */
    @Column(name = "coletada_em", nullable = false, updatable = false)
    private Instant coletadaEm;

    @Column(nullable = false, updatable = false)
    private String fonte;

    protected CotacaoIntradiaria() {
    }

    CotacaoIntradiaria(Long ativoId, BigDecimal preco, Instant momentoCotacao, Instant coletadaEm, String fonte) {
        this.ativoId = Objects.requireNonNull(ativoId, "ativoId");
        this.preco = Objects.requireNonNull(preco, "preco");
        this.momentoCotacao = Objects.requireNonNull(momentoCotacao, "momentoCotacao");
        this.coletadaEm = Objects.requireNonNull(coletadaEm, "coletadaEm");
        this.fonte = Objects.requireNonNull(fonte, "fonte");
    }

    Long getAtivoId() {
        return ativoId;
    }

    BigDecimal getPreco() {
        return preco;
    }

    Instant getMomentoCotacao() {
        return momentoCotacao;
    }

    String getFonte() {
        return fonte;
    }
}
