package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.qualidade.AtivoAprovado;
import br.com.acoesfiis.qualidade.FiltroDeQualidade;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * As duas rotinas do módulo, usadas pelos jobs agendados e pelos endpoints manuais.
 *
 * <p>Fluxo, sempre nesta ordem:
 * <pre>
 *   todos os ativos -> FiltroDeQualidade.aprovados() -> preço-teto / oportunidade
 * </pre>
 * O filtro roda <b>de novo a cada execução</b>: se um ativo foi reprovado entre o
 * cálculo do teto (20h) e a verificação (11h do dia seguinte), ele não gera sinal.
 *
 * <p>De propósito, esta classe <b>não</b> é {@code @Transactional}. Cada ativo é
 * processado na sua própria transação (dentro dos serviços), então um erro em um ativo
 * faz rollback só dele e os outros seguem. É o mesmo desenho do {@code ColetaService}.
 */
@Component
class RotinasDePrecoTeto {

    private static final Logger log = LoggerFactory.getLogger(RotinasDePrecoTeto.class);

    private final FiltroDeQualidade filtro;
    private final PrecoTetoService precoTetoService;
    private final OportunidadeService oportunidadeService;

    RotinasDePrecoTeto(FiltroDeQualidade filtro, PrecoTetoService precoTetoService,
                       OportunidadeService oportunidadeService) {
        this.filtro = filtro;
        this.precoTetoService = precoTetoService;
        this.oportunidadeService = oportunidadeService;
    }

    /** Fora do pregão: recalcula e grava o teto de cada ativo aprovado. */
    ResumoDaRotina recalcularPrecosTeto() {
        Execucao<PrecoTetoCalculado> execucao = paraCadaAprovado("recálculo de preços-teto",
            precoTetoService::calcularEGravar);
        return execucao.resumo();
    }

    /** Durante o pregão: compara cotação e teto e registra as oportunidades. */
    List<AvaliacaoDeOportunidade> verificarOportunidades() {
        Execucao<AvaliacaoDeOportunidade> execucao = paraCadaAprovado("verificação de oportunidades",
            oportunidadeService::verificar);
        long oportunidades = execucao.resultados().stream().filter(AvaliacaoDeOportunidade::oportunidade).count();
        log.info("{} oportunidade(s) entre {} ativo(s) aprovado(s).", oportunidades, execucao.resumo().aprovados());
        return execucao.resultados();
    }

    private <T> Execucao<T> paraCadaAprovado(String rotina, Function<AtivoAprovado, T> tarefa) {
        List<AtivoAprovado> aprovados = filtro.aprovados();
        List<T> resultados = new ArrayList<>();
        int falhas = 0;
        for (AtivoAprovado ativo : aprovados) {
            try {
                resultados.add(tarefa.apply(ativo));
            } catch (RuntimeException e) {
                falhas++;
                log.error("Rotina '{}': erro em {}", rotina, ativo.ticker(), e);
            }
        }
        ResumoDaRotina resumo = new ResumoDaRotina(rotina, aprovados.size(), resultados.size(), falhas);
        log.info("{}", resumo);
        return new Execucao<>(resumo, List.copyOf(resultados));
    }

    private record Execucao<T>(ResumoDaRotina resumo, List<T> resultados) {
    }
}
