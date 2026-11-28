package br.com.acoesfiis.ativo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

/**
 * Ação ou FII negociado na B3.
 *
 * <p>A classe é package-private: nenhum outro módulo enxerga esta entidade. Quem está
 * fora do pacote {@code ativo} usa {@link AtivoResumo}, através do {@link AtivoService}.
 * Assim podemos mudar o mapeamento JPA sem quebrar outros módulos.
 */
@Entity
@Table(name = "ativo")
class Ativo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Ticker ticker;

    @Column(nullable = false)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TipoAtivo tipo;

    private String cnpj;

    @Enumerated(EnumType.STRING)
    @Column(name = "controle_estatal", nullable = false)
    private ControleEstatal controleEstatal;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    /** Exigido pelo JPA, que instancia a entidade por reflexão. Não use no código. */
    protected Ativo() {
    }

    Ativo(Ticker ticker, String nome, TipoAtivo tipo, String cnpj, ControleEstatal controleEstatal) {
        this.ticker = Objects.requireNonNull(ticker, "ticker");
        this.nome = Objects.requireNonNull(nome, "nome");
        this.tipo = Objects.requireNonNull(tipo, "tipo");
        this.cnpj = cnpj;
        this.controleEstatal = Objects.requireNonNull(controleEstatal, "controleEstatal");
        this.criadoEm = Instant.now();
    }

    AtivoResumo resumo() {
        return new AtivoResumo(id, ticker.valor(), nome, tipo, controleEstatal);
    }

    Long getId() {
        return id;
    }

    Ticker getTicker() {
        return ticker;
    }

    String getNome() {
        return nome;
    }

    TipoAtivo getTipo() {
        return tipo;
    }

    String getCnpj() {
        return cnpj;
    }

    ControleEstatal getControleEstatal() {
        return controleEstatal;
    }

    Instant getCriadoEm() {
        return criadoEm;
    }
}
