package br.com.acoesfiis.carteira;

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
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Quanto a carteira tem de um ativo e a que preço médio.
 *
 * <p>Esta é uma entidade "rica": ela mesma calcula o preço médio. Não existe
 * {@code setQuantidade} nem {@code setPrecoMedio}; a única forma de mudar o estado é
 * comprar ou vender, e cada operação mantém a posição coerente. É a ideia de
 * <b>invariante</b>: uma regra que nunca pode ser quebrada.
 *
 * <p>Só é alterada através da {@link Carteira} (raiz do agregado).
 */
@Entity
@Table(name = "posicao")
class Posicao {

    /** Escala do preço médio: igual à coluna NUMERIC(19, 6). */
    static final int ESCALA_PRECO = 6;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "carteira_id", nullable = false, updatable = false)
    private Carteira carteira;

    /** Só o id: o módulo carteira não depende da entidade Ativo (fronteira do módulo). */
    @Column(name = "ativo_id", nullable = false, updatable = false)
    private Long ativoId;

    @Column(nullable = false)
    private long quantidade;

    @Column(name = "preco_medio", nullable = false)
    private BigDecimal precoMedio;

    protected Posicao() {
    }

    Posicao(Carteira carteira, Long ativoId, long quantidade, BigDecimal preco) {
        this.carteira = Objects.requireNonNull(carteira, "carteira");
        this.ativoId = Objects.requireNonNull(ativoId, "ativoId");
        validarQuantidade(quantidade);
        validarPreco(preco);
        this.quantidade = quantidade;
        this.precoMedio = preco.setScale(ESCALA_PRECO, RoundingMode.HALF_EVEN);
    }

    /**
     * Preço médio ponderado:
     * <pre>
     *   novoPM = (qtdAtual * pmAtual + qtdComprada * preco) / (qtdAtual + qtdComprada)
     * </pre>
     * Exemplo: 100 cotas a R$ 10 + 100 cotas a R$ 12 = 200 cotas a R$ 11.
     *
     * <p>Arredondamos com HALF_EVEN ("arredondamento bancário"), que não puxa
     * sistematicamente para cima como o HALF_UP, e por isso não acumula viés em
     * milhares de operações.
     */
    void comprar(long quantidadeComprada, BigDecimal preco) {
        validarQuantidade(quantidadeComprada);
        validarPreco(preco);
        long novaQuantidade = Math.addExact(quantidade, quantidadeComprada);
        BigDecimal custoTotal = custoTotal().add(preco.multiply(BigDecimal.valueOf(quantidadeComprada)));
        this.precoMedio = custoTotal.divide(BigDecimal.valueOf(novaQuantidade), ESCALA_PRECO, RoundingMode.HALF_EVEN);
        this.quantidade = novaQuantidade;
    }

    /**
     * Vender reduz a quantidade, mas <b>não muda o preço médio</b> (é assim que a Receita
     * Federal calcula o ganho de capital: lucro = (preço de venda - PM) * quantidade).
     */
    void vender(long quantidadeVendida) {
        validarQuantidade(quantidadeVendida);
        if (quantidadeVendida > quantidade) {
            throw new RegraDeNegocioException(
                "Não é possível vender %d; a posição tem %d.".formatted(quantidadeVendida, quantidade));
        }
        this.quantidade -= quantidadeVendida;
    }

    boolean estaZerada() {
        return quantidade == 0;
    }

    BigDecimal custoTotal() {
        return precoMedio.multiply(BigDecimal.valueOf(quantidade));
    }

    Long getAtivoId() {
        return ativoId;
    }

    long getQuantidade() {
        return quantidade;
    }

    BigDecimal getPrecoMedio() {
        return precoMedio;
    }

    private static void validarQuantidade(long quantidade) {
        if (quantidade <= 0) {
            throw new RegraDeNegocioException("A quantidade deve ser positiva.");
        }
    }

    private static void validarPreco(BigDecimal preco) {
        if (preco == null || preco.signum() <= 0) {
            throw new RegraDeNegocioException("O preço deve ser positivo.");
        }
    }
}
