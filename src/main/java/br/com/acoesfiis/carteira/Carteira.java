package br.com.acoesfiis.carteira;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Carteira de investimentos: a <b>raiz do agregado</b> (conceito de DDD).
 *
 * <p>Toda mudança em uma {@link Posicao} passa por aqui. Por quê? Porque a carteira é
 * a fronteira de consistência: regras como "um ativo aparece uma única vez" ou, no
 * futuro, "nenhum ativo passa de 20% da carteira" envolvem todas as posições ao mesmo
 * tempo. Se cada posição fosse salva de forma independente, ninguém garantiria essas
 * regras.
 *
 * <p>{@code @Version} ativa o bloqueio otimista: se duas requisições lerem a carteira
 * na versão 3 e ambas tentarem salvar, só a primeira consegue; a segunda recebe erro em
 * vez de sobrescrever a primeira sem perceber (o famoso "lost update").
 */
@Entity
@Table(name = "carteira")
class Carteira {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nome;

    @Column(name = "criada_em", nullable = false, updatable = false)
    private Instant criadaEm;

    @Version
    @Column(nullable = false)
    private long versao;

    // cascade ALL: salvar a carteira salva as posições.
    // orphanRemoval: tirar uma posição da lista apaga a linha no banco (venda total).
    @OneToMany(mappedBy = "carteira", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Posicao> posicoes = new ArrayList<>();

    protected Carteira() {
    }

    Carteira(String nome) {
        this.nome = Objects.requireNonNull(nome, "nome");
        this.criadaEm = Instant.now();
    }

    void registrarCompra(Long ativoId, long quantidade, BigDecimal preco) {
        buscarPosicao(ativoId).ifPresentOrElse(
            posicao -> posicao.comprar(quantidade, preco),
            () -> posicoes.add(new Posicao(this, ativoId, quantidade, preco)));
    }

    /** @return {@code false} se a carteira não tem esse ativo */
    boolean registrarVenda(Long ativoId, long quantidade) {
        Optional<Posicao> encontrada = buscarPosicao(ativoId);
        encontrada.ifPresent(posicao -> {
            posicao.vender(quantidade);
            if (posicao.estaZerada()) {
                posicoes.remove(posicao);
            }
        });
        return encontrada.isPresent();
    }

    BigDecimal custoTotal() {
        return posicoes.stream().map(Posicao::custoTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Optional<Posicao> buscarPosicao(Long ativoId) {
        return posicoes.stream().filter(p -> p.getAtivoId().equals(ativoId)).findFirst();
    }

    Long getId() {
        return id;
    }

    String getNome() {
        return nome;
    }

    Instant getCriadaEm() {
        return criadaEm;
    }

    /** Lista somente leitura: quem está fora não consegue burlar as regras da carteira. */
    List<Posicao> getPosicoes() {
        return Collections.unmodifiableList(posicoes);
    }
}
