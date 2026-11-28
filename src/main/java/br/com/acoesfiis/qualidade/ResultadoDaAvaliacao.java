package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Resultado completo do filtro de qualidade de um ativo.
 *
 * <p>Repare que {@code aprovado} <b>não é um campo</b>: é calculado a partir dos
 * critérios. Se fosse um campo, alguém poderia montar um resultado contraditório
 * ("aprovado = true" com um critério reprovado). Derivando, a contradição é impossível.
 * O {@code @JsonProperty} faz o Jackson incluir os valores derivados no JSON.
 */
public record ResultadoDaAvaliacao(Long ativoId, String ticker, TipoAtivo tipo, LocalDate dataDaAvaliacao,
                                   List<ResultadoDoCriterio> criterios) {

    public ResultadoDaAvaliacao {
        Objects.requireNonNull(ativoId, "ativoId");
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(dataDaAvaliacao, "dataDaAvaliacao");
        criterios = List.copyOf(criterios);
    }

    /** Aprovado só se houver critérios avaliados e nenhum deles bloquear (fail-closed). */
    @JsonProperty("aprovado")
    public boolean aprovado() {
        return !criterios.isEmpty() && criterios.stream().noneMatch(c -> c.situacao().bloqueia());
    }

    /** Riscos que não bloqueiam, mas o usuário precisa ver (ex.: controle estatal). */
    @JsonProperty("alertas")
    public List<String> alertas() {
        return criterios.stream()
            .filter(c -> c.situacao() == Situacao.ALERTA)
            .map(ResultadoDoCriterio::motivo)
            .toList();
    }

    /** Critérios que impediram a aprovação (vazio se aprovado). */
    @JsonProperty("bloqueios")
    public List<String> bloqueios() {
        return criterios.stream()
            .filter(c -> c.situacao().bloqueia())
            .map(c -> c.codigo() + ": " + c.motivo())
            .toList();
    }
}
