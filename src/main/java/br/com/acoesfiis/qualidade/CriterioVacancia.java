package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.qualidade.Disponibilidade.Disponivel;
import br.com.acoesfiis.qualidade.Disponibilidade.Indisponivel;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Vacância física: área vaga não paga aluguel, e o rendimento cai. Só para FII com imóveis. */
@Component
@Order(120)
class CriterioVacancia implements CriterioDeQualidade {

    private final RegrasDeQualidade regras;

    CriterioVacancia(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "VACANCIA";
    }

    @Override
    public String descricao() {
        return "Vacância física abaixo do limite (FII com imóveis)";
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.FII;
    }

    @Override
    public ResultadoDoCriterio avaliar(DadosDoAtivo dados) {
        Optional<TipoFii> tipoFii = dados.perfil().flatMap(PerfilDeAnalise::getTipoFii);
        if (tipoFii.isEmpty()) {
            return insuficiente(DadosDoAtivo.SEM_PERFIL);
        }
        if (!tipoFii.get().temImoveisFisicos()) {
            return naoAplicavel("FII do tipo %s não tem imóveis físicos.".formatted(tipoFii.get()));
        }
        int idadeMaxima = regras.fiis().idadeMaximaDosIndicadoresEmDias();
        return switch (dados.indicadorFiiRecenteCom(idadeMaxima, i -> i.getVacanciaFisicaPercentual().isPresent(),
                "dado de vacância física do FII")) {
            case Indisponivel<IndicadorFii>(var motivo) -> insuficiente(motivo);
            case Disponivel<IndicadorFii>(var indicador) -> avaliar(indicador);
        };
    }

    private ResultadoDoCriterio avaliar(IndicadorFii indicador) {
        Optional<BigDecimal> vacancia = indicador.getVacanciaFisicaPercentual();
        if (vacancia.isEmpty()) {
            return insuficiente("Vacância física não informada em %s.".formatted(indicador.getDataReferencia()));
        }
        BigDecimal maxima = regras.fiis().vacanciaMaximaPercentual();
        String detalhe = "Vacância física de %s em %s (máximo %s)."
            .formatted(Formato.percentual(vacancia.get()), indicador.getDataReferencia(), Formato.percentual(maxima));
        return vacancia.get().compareTo(maxima) <= 0 ? aprovado(detalhe) : reprovado(detalhe);
    }
}
