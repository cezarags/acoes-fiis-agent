package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Classificação de um ativo que muda quais critérios de qualidade se aplicam.
 *
 * <ul>
 *   <li>Ação: {@link Setor} (banco ou não) e {@link SegmentoDeListagem} (governança).</li>
 *   <li>FII: {@link TipoFii} (tijolo, papel...).</li>
 * </ul>
 *
 * <p>Fica no módulo de qualidade, e não na entidade {@code Ativo}, porque hoje só a
 * análise de qualidade usa essas informações. Se o valuation também precisar (e vai:
 * banco se avalia por P/VP, não por EV/EBITDA), promovemos para o cadastro do ativo.
 *
 * <p>A chave primária é o próprio {@code ativo_id}: um ativo tem no máximo um perfil.
 */
@Entity
@Table(name = "perfil_de_analise")
class PerfilDeAnalise {

    @Id
    @Column(name = "ativo_id")
    private Long ativoId;

    @Enumerated(EnumType.STRING)
    private Setor setor;

    @Enumerated(EnumType.STRING)
    @Column(name = "segmento_listagem")
    private SegmentoDeListagem segmentoDeListagem;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_fii")
    private TipoFii tipoFii;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    protected PerfilDeAnalise() {
    }

    private PerfilDeAnalise(Long ativoId, Setor setor, SegmentoDeListagem segmento, TipoFii tipoFii) {
        this.ativoId = Objects.requireNonNull(ativoId, "ativoId");
        this.setor = setor;
        this.segmentoDeListagem = segmento;
        this.tipoFii = tipoFii;
        this.atualizadoEm = Instant.now();
    }

    static PerfilDeAnalise deAcao(Long ativoId, Setor setor, SegmentoDeListagem segmento) {
        return new PerfilDeAnalise(ativoId, exigir(setor, "setor"), exigir(segmento, "segmentoDeListagem"), null);
    }

    static PerfilDeAnalise deFii(Long ativoId, TipoFii tipoFii) {
        return new PerfilDeAnalise(ativoId, null, null, exigir(tipoFii, "tipoFii"));
    }

    /**
     * Cria o perfil validando que os campos batem com o tipo do ativo. É aqui (e não no
     * controller) que a regra mora, para valer qualquer que seja a porta de entrada.
     */
    static PerfilDeAnalise para(Long ativoId, TipoAtivo tipo, Setor setor, SegmentoDeListagem segmento,
                                TipoFii tipoFii) {
        return switch (tipo) {
            case ACAO -> {
                if (tipoFii != null) {
                    throw new RegraDeNegocioException("tipoFii só se aplica a FIIs.");
                }
                yield deAcao(ativoId, setor, segmento);
            }
            case FII -> {
                if (setor != null || segmento != null) {
                    throw new RegraDeNegocioException("setor e segmentoDeListagem só se aplicam a ações.");
                }
                yield deFii(ativoId, tipoFii);
            }
        };
    }

    /** Substitui a classificação (ex.: a empresa migrou para o Novo Mercado). */
    void atualizarCom(PerfilDeAnalise novo) {
        this.setor = novo.setor;
        this.segmentoDeListagem = novo.segmentoDeListagem;
        this.tipoFii = novo.tipoFii;
        this.atualizadoEm = Instant.now();
    }

    boolean ehBanco() {
        return setor == Setor.BANCO;
    }

    Long getAtivoId() {
        return ativoId;
    }

    Optional<Setor> getSetor() {
        return Optional.ofNullable(setor);
    }

    Optional<SegmentoDeListagem> getSegmentoDeListagem() {
        return Optional.ofNullable(segmentoDeListagem);
    }

    Optional<TipoFii> getTipoFii() {
        return Optional.ofNullable(tipoFii);
    }

    private static <T> T exigir(T valor, String campo) {
        if (valor == null) {
            throw new RegraDeNegocioException("O campo %s é obrigatório para este tipo de ativo.".formatted(campo));
        }
        return valor;
    }
}
