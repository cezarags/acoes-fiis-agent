package br.com.acoesfiis.alerta;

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
import java.util.Objects;

/**
 * Registro de cada alerta: enviado, falho ou suprimido.
 *
 * <p>Serve a três coisas: <b>deduplicação</b> (a chave única ticker + pregão + canal),
 * <b>intervalo mínimo</b> (quando foi o último ENVIADO deste ativo neste canal) e
 * <b>auditoria</b> ("por que não recebi o alerta da WEGE3?" tem resposta no banco).
 *
 * <p>As transições de estado são métodos com nome de negócio, e não setters: um alerta
 * só sai de PENDENTE, e só uma vez.
 */
@Entity
@Table(name = "alerta_enviado")
class AlertaEnviado {

    private static final int TAMANHO_MAXIMO_DO_ERRO = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private String ticker;

    @Column(name = "data_pregao", nullable = false, updatable = false)
    private LocalDate dataPregao;

    @Column(nullable = false, updatable = false)
    private String canal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusDoAlerta status;

    @Column(name = "margem_percentual", nullable = false, updatable = false)
    private BigDecimal margemPercentual;

    @Column(nullable = false, updatable = false)
    private String assunto;

    @Column(nullable = false, updatable = false)
    private String mensagem;

    @Column(nullable = false)
    private int tentativas;

    private String erro;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "concluido_em")
    private Instant concluidoEm;

    protected AlertaEnviado() {
    }

    private AlertaEnviado(DadosDoAlerta dados, StatusDoAlerta status, Instant agora) {
        Objects.requireNonNull(dados, "dados");
        this.ticker = dados.ticker();
        this.dataPregao = dados.dataPregao();
        this.canal = dados.canal();
        this.margemPercentual = dados.margemPercentual();
        this.assunto = dados.mensagem().assunto();
        this.mensagem = dados.mensagem().corpo();
        this.status = status;
        this.criadoEm = Objects.requireNonNull(agora, "agora");
    }

    static AlertaEnviado pendente(DadosDoAlerta dados, Instant agora) {
        return new AlertaEnviado(dados, StatusDoAlerta.PENDENTE, agora);
    }

    static AlertaEnviado suprimido(DadosDoAlerta dados, String motivo, Instant agora) {
        AlertaEnviado alerta = new AlertaEnviado(dados, StatusDoAlerta.SUPRIMIDO, agora);
        alerta.erro = motivo;
        alerta.concluidoEm = agora;
        return alerta;
    }

    void concluir(ResultadoDoEnvio resultado, Instant agora) {
        if (status != StatusDoAlerta.PENDENTE) {
            throw new IllegalStateException("O alerta %d já foi concluído (%s).".formatted(id, status));
        }
        this.status = resultado.sucesso() ? StatusDoAlerta.ENVIADO : StatusDoAlerta.FALHOU;
        this.tentativas = resultado.tentativas();
        this.erro = resultado.erro() == null ? null : truncar(resultado.erro());
        this.concluidoEm = Objects.requireNonNull(agora, "agora");
    }

    private static String truncar(String texto) {
        return texto.length() <= TAMANHO_MAXIMO_DO_ERRO ? texto : texto.substring(0, TAMANHO_MAXIMO_DO_ERRO);
    }

    Long getId() {
        return id;
    }

    String getTicker() {
        return ticker;
    }

    LocalDate getDataPregao() {
        return dataPregao;
    }

    String getCanal() {
        return canal;
    }

    StatusDoAlerta getStatus() {
        return status;
    }

    BigDecimal getMargemPercentual() {
        return margemPercentual;
    }

    String getAssunto() {
        return assunto;
    }

    int getTentativas() {
        return tentativas;
    }

    String getErro() {
        return erro;
    }

    Instant getCriadoEm() {
        return criadoEm;
    }

    Instant getConcluidoEm() {
        return concluidoEm;
    }

    /** O que identifica e descreve um alerta, antes de ele existir no banco. */
    record DadosDoAlerta(String ticker, LocalDate dataPregao, String canal, BigDecimal margemPercentual,
                         MensagemDeAlerta mensagem) {

        DadosDoAlerta {
            Objects.requireNonNull(ticker, "ticker");
            Objects.requireNonNull(dataPregao, "dataPregao");
            Objects.requireNonNull(canal, "canal");
            Objects.requireNonNull(margemPercentual, "margemPercentual");
            Objects.requireNonNull(mensagem, "mensagem");
        }
    }
}
