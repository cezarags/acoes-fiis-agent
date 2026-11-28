package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.ativo.TipoProvento;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * FII bom distribui rendimento todo mês. Contamos os meses <b>fechados</b> (o mês
 * corrente fica de fora, porque o anúncio pode ainda não ter saído) com pelo menos um
 * rendimento, pela data-com.
 */
@Component
@Order(110)
class CriterioRendimentosRecorrentes implements CriterioDeQualidade {

    private final RegrasDeQualidade regras;

    CriterioRendimentosRecorrentes(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "RENDIMENTOS_RECORRENTES";
    }

    @Override
    public String descricao() {
        return "Rendimentos distribuídos na maior parte dos últimos meses";
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.FII;
    }

    @Override
    public ResultadoDoCriterio avaliar(DadosDoAtivo dados) {
        int janela = regras.fiis().janelaDeRendimentosEmMeses();
        int minimo = regras.fiis().mesesComRendimentoMinimos();
        YearMonth ultimoMesFechado = YearMonth.from(dados.hoje()).minusMonths(1);
        YearMonth primeiroMes = ultimoMesFechado.minusMonths(janela - 1L);

        Set<YearMonth> mesesComRendimento = dados.proventos().stream()
            .filter(provento -> provento.tipo() == TipoProvento.RENDIMENTO)
            .map(provento -> YearMonth.from(provento.dataCom()))
            .collect(Collectors.toSet());
        List<YearMonth> mesesSemRendimento = Stream.iterate(primeiroMes, mes -> !mes.isAfter(ultimoMesFechado),
                mes -> mes.plusMonths(1))
            .filter(mes -> !mesesComRendimento.contains(mes))
            .toList();
        int mesesPagos = janela - mesesSemRendimento.size();

        String periodo = "%s a %s".formatted(primeiroMes, ultimoMesFechado);
        if (mesesPagos == 0) {
            return insuficiente("Nenhum rendimento registrado de %s.".formatted(periodo));
        }
        String detalhe = "Rendimento em %d de %d meses (%s; mínimo %d).".formatted(mesesPagos, janela, periodo, minimo);
        if (mesesPagos < minimo) {
            return reprovado(detalhe + " Sem rendimento em: " + mesesSemRendimento + ".");
        }
        return aprovado(detalhe);
    }
}
