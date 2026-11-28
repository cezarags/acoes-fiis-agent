package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.qualidade.AtivoAprovado;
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
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Oportunidade de compra registrada: num pregão, o preço ficou abaixo do teto com a
 * margem mínima.
 *
 * <p>Repare no construtor: ele exige um {@link AtivoAprovado}. É a última trava da
 * regra "ativo reprovado nunca gera sinal de compra". Mesmo que alguém escreva um
 * serviço novo e esqueça do filtro, não há como criar uma {@code Oportunidade} sem o
 * passaporte, e só o {@code FiltroDeQualidade} emite passaportes.
 */
@Entity
@Table(name = "oportunidade")
class Oportunidade {

    private static final String SEPARADOR_DE_ALERTAS = "\n";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ativo_id", nullable = false, updatable = false)
    private Long ativoId;

    /** Copiado do ativo para a listagem não precisar de JOIN com outro módulo. */
    @Column(nullable = false, updatable = false)
    private String ticker;

    @Column(name = "data_pregao", nullable = false, updatable = false)
    private LocalDate dataPregao;

    @Column(nullable = false)
    private BigDecimal preco;

    @Column(name = "preco_teto", nullable = false)
    private BigDecimal precoTeto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MetodoDeValuation metodo;

    @Column(name = "margem_percentual", nullable = false)
    private BigDecimal margemPercentual;

    @Column(nullable = false)
    private String alertas;

    @Column(name = "registrada_em", nullable = false, updatable = false)
    private Instant registradaEm;

    @Column(name = "atualizada_em", nullable = false)
    private Instant atualizadaEm;

    protected Oportunidade() {
    }

    Oportunidade(AtivoAprovado ativo, AvaliacaoDeOportunidade avaliacao, Instant agora) {
        Objects.requireNonNull(ativo, "ativo");
        exigirOportunidade(avaliacao);
        if (!ativo.ticker().equals(avaliacao.ticker())) {
            throw new IllegalArgumentException("A avaliação é de outro ativo.");
        }
        this.ativoId = ativo.ativoId();
        this.ticker = ativo.ticker();
        this.dataPregao = avaliacao.dataPregao();
        this.registradaEm = Objects.requireNonNull(agora, "agora");
        atualizarCom(avaliacao, agora);
    }

    /** Nova verificação no mesmo pregão: guardamos o preço mais recente. */
    void atualizarCom(AvaliacaoDeOportunidade avaliacao, Instant agora) {
        exigirOportunidade(avaliacao);
        if (!avaliacao.dataPregao().equals(dataPregao)) {
            throw new IllegalArgumentException("A avaliação é de outro pregão.");
        }
        this.preco = avaliacao.preco();
        this.precoTeto = avaliacao.precoTeto();
        this.metodo = avaliacao.metodo();
        this.margemPercentual = avaliacao.margemPercentual();
        this.alertas = String.join(SEPARADOR_DE_ALERTAS, avaliacao.alertas());
        this.atualizadaEm = Objects.requireNonNull(agora, "agora");
    }

    private static void exigirOportunidade(AvaliacaoDeOportunidade avaliacao) {
        Objects.requireNonNull(avaliacao, "avaliacao");
        if (!avaliacao.oportunidade()) {
            throw new IllegalArgumentException(
                "%s não é oportunidade (%s).".formatted(avaliacao.ticker(), avaliacao.veredito()));
        }
    }

    Long getAtivoId() {
        return ativoId;
    }

    String getTicker() {
        return ticker;
    }

    LocalDate getDataPregao() {
        return dataPregao;
    }

    BigDecimal getPreco() {
        return preco;
    }

    BigDecimal getPrecoTeto() {
        return precoTeto;
    }

    MetodoDeValuation getMetodo() {
        return metodo;
    }

    BigDecimal getMargemPercentual() {
        return margemPercentual;
    }

    List<String> getAlertas() {
        return alertas.isEmpty() ? List.of() : Arrays.asList(alertas.split(SEPARADOR_DE_ALERTAS));
    }

    Instant getRegistradaEm() {
        return registradaEm;
    }

    Instant getAtualizadaEm() {
        return atualizadaEm;
    }
}
