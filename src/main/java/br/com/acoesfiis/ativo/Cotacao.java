package br.com.acoesfiis.ativo;

import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/**
 * Preços de um ativo em um pregão (abertura, máxima, mínima, fechamento e volume).
 *
 * <p>É imutável depois de criada: uma cotação histórica não "muda". Se a fonte publicar
 * uma correção, ela entra como um novo registro de outra fonte ou por um processo
 * explícito de correção, nunca por um setter solto.
 */
@Entity
@Table(name = "cotacao")
class Cotacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // LAZY: carregar uma cotação não precisa carregar o ativo junto. O padrão do JPA
    // para @ManyToOne é EAGER, que costuma gerar consultas extras sem ninguém perceber.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ativo_id", nullable = false, updatable = false)
    private Ativo ativo;

    @Column(name = "data_pregao", nullable = false, updatable = false)
    private LocalDate dataPregao;

    @Column(nullable = false, updatable = false)
    private BigDecimal abertura;

    @Column(nullable = false, updatable = false)
    private BigDecimal maxima;

    @Column(nullable = false, updatable = false)
    private BigDecimal minima;

    @Column(nullable = false, updatable = false)
    private BigDecimal fechamento;

    @Column(nullable = false, updatable = false)
    private long volume;

    @Column(nullable = false, updatable = false)
    private String fonte;

    protected Cotacao() {
    }

    Cotacao(Ativo ativo, LocalDate dataPregao, BigDecimal abertura, BigDecimal maxima,
            BigDecimal minima, BigDecimal fechamento, long volume, String fonte) {
        this.ativo = Objects.requireNonNull(ativo, "ativo");
        this.dataPregao = Objects.requireNonNull(dataPregao, "dataPregao");
        this.abertura = Objects.requireNonNull(abertura, "abertura");
        this.maxima = Objects.requireNonNull(maxima, "maxima");
        this.minima = Objects.requireNonNull(minima, "minima");
        this.fechamento = Objects.requireNonNull(fechamento, "fechamento");
        this.volume = volume;
        this.fonte = Objects.requireNonNull(fonte, "fonte");
        validarCoerencia();
    }

    /**
     * Uma cotação incoerente (mínima acima da máxima, por exemplo) indica erro na fonte.
     * Recusar aqui evita que um dado errado contamine indicadores calculados depois.
     */
    private void validarCoerencia() {
        boolean coerente = minima.compareTo(maxima) <= 0
            && dentroDoIntervalo(abertura)
            && dentroDoIntervalo(fechamento);
        if (!coerente) {
            throw new RegraDeNegocioException(
                "Cotação incoerente: abertura e fechamento devem estar entre a mínima e a máxima.");
        }
    }

    // compareTo, e não equals: para BigDecimal, 10.0 e 10.00 NÃO são "equals" (escalas
    // diferentes), mas compareTo os considera iguais.
    private boolean dentroDoIntervalo(BigDecimal preco) {
        return preco.compareTo(minima) >= 0 && preco.compareTo(maxima) <= 0;
    }

    LocalDate getDataPregao() {
        return dataPregao;
    }

    BigDecimal getAbertura() {
        return abertura;
    }

    BigDecimal getMaxima() {
        return maxima;
    }

    BigDecimal getMinima() {
        return minima;
    }

    BigDecimal getFechamento() {
        return fechamento;
    }

    long getVolume() {
        return volume;
    }

    String getFonte() {
        return fonte;
    }
}
