package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.ativo.TipoProvento;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * A empresa pagou dividendo ou JCP em cada um dos últimos N anos fechados.
 *
 * <p>Usamos a data-com para decidir o ano do provento, porque é ela que define quem tem
 * direito. Amortização não conta: é devolução de capital, não distribuição de lucro.
 *
 * <p>Atenção: um ano sem proventos registrados pode ser "não pagou" ou "ninguém
 * cadastrou". Para o filtro tanto faz: nos dois casos não temos evidência de pagamento,
 * e na dúvida reprovamos.
 */
@Component
@Order(60)
class CriterioDividendosConstantes implements CriterioDeQualidade {

    private static final Set<TipoProvento> DISTRIBUICAO_DE_LUCRO = EnumSet.of(TipoProvento.DIVIDENDO, TipoProvento.JCP);

    private final RegrasDeQualidade regras;

    CriterioDividendosConstantes(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "DIVIDENDOS_CONSTANTES";
    }

    @Override
    public String descricao() {
        return "Dividendos ou JCP pagos em todos os últimos anos fechados";
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.ACAO;
    }

    @Override
    public ResultadoDoCriterio avaliar(DadosDoAtivo dados) {
        int ultimoAnoFechado = dados.hoje().getYear() - 1;
        int quantidade = regras.acoes().anosComDividendosMinimos();
        int primeiroAno = ultimoAnoFechado - quantidade + 1;

        Set<Integer> anosComPagamento = dados.proventos().stream()
            .filter(provento -> DISTRIBUICAO_DE_LUCRO.contains(provento.tipo()))
            .map(provento -> provento.dataCom().getYear())
            .collect(Collectors.toSet());
        List<Integer> anosSemPagamento = IntStream.rangeClosed(primeiroAno, ultimoAnoFechado)
            .boxed()
            .filter(ano -> !anosComPagamento.contains(ano))
            .toList();

        String periodo = "%d a %d".formatted(primeiroAno, ultimoAnoFechado);
        if (anosSemPagamento.size() == quantidade) {
            return insuficiente("Nenhum dividendo ou JCP registrado de %s.".formatted(periodo));
        }
        if (!anosSemPagamento.isEmpty()) {
            return reprovado("Sem dividendo ou JCP registrado em %s (período avaliado: %s)."
                .formatted(juntar(anosSemPagamento), periodo));
        }
        return aprovado("Pagou dividendo ou JCP em todos os %d anos de %s.".formatted(quantidade, periodo));
    }

    private static String juntar(List<Integer> anos) {
        return anos.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }
}
