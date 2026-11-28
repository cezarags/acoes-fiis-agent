package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.qualidade.Disponibilidade.Disponivel;
import br.com.acoesfiis.qualidade.Disponibilidade.Indisponivel;
import java.math.BigDecimal;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Concentração da carteira do FII: o peso do maior imóvel, inquilino ou devedor.
 *
 * <p>"Qualidade dos ativos" tem uma parte subjetiva (localização, padrão construtivo,
 * qualidade de crédito do inquilino) que não dá para medir com um número confiável.
 * A parte objetiva é a diversificação: se um único inquilino é 60% da receita e ele
 * sai, o rendimento despenca. Vale tanto para tijolo quanto para papel (maior CRI).
 *
 * <p>A brapi não informa esse dado nos planos atuais; ele vem do relatório gerencial,
 * cadastrado à mão. Sem ele, o critério fica com dados insuficientes e o FII não é
 * aprovado: o filtro prefere perder uma oportunidade a aprovar um risco que não mediu.
 */
@Component
@Order(130)
class CriterioConcentracao implements CriterioDeQualidade {

    private final RegrasDeQualidade regras;

    CriterioConcentracao(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "CONCENTRACAO";
    }

    @Override
    public String descricao() {
        return "Nenhum imóvel, inquilino ou devedor concentra peso excessivo";
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.FII;
    }

    @Override
    public ResultadoDoCriterio avaliar(DadosDoAtivo dados) {
        int idadeMaxima = regras.fiis().idadeMaximaDosIndicadoresEmDias();
        return switch (dados.indicadorFiiRecenteCom(idadeMaxima, i -> i.getMaiorExposicaoPercentual().isPresent(),
                "dado de concentração do FII (maior imóvel, inquilino ou devedor)")) {
            case Indisponivel<IndicadorFii>(var motivo) -> insuficiente(motivo);
            case Disponivel<IndicadorFii>(var indicador) -> avaliar(indicador);
        };
    }

    private ResultadoDoCriterio avaliar(IndicadorFii indicador) {
        BigDecimal exposicao = indicador.getMaiorExposicaoPercentual().orElseThrow();
        BigDecimal maxima = regras.fiis().concentracaoMaximaPercentual();
        String detalhe = "Maior exposição individual de %s em %s (máximo %s)."
            .formatted(Formato.percentual(exposicao), indicador.getDataReferencia(), Formato.percentual(maxima));
        return exposicao.compareTo(maxima) <= 0 ? aprovado(detalhe) : reprovado(detalhe);
    }
}
