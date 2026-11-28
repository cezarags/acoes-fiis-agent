package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.qualidade.Disponibilidade.Disponivel;
import br.com.acoesfiis.qualidade.Disponibilidade.Indisponivel;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * ROE alto e <b>recorrente</b>: sinal de vantagem competitiva. Um ano bom isolado não
 * basta, por isso exigimos o mínimo em uma proporção dos anos (ex.: 80%), e não na
 * média; uma média pode esconder anos ruins atrás de um ano excepcional.
 *
 * <p>Vale também para bancos: para eles, ROE é o principal indicador de rentabilidade.
 */
@Component
@Order(20)
class CriterioRoeConsistente implements CriterioDeQualidade {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final RegrasDeQualidade regras;

    CriterioRoeConsistente(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "ROE_CONSISTENTE";
    }

    @Override
    public String descricao() {
        return "Retorno sobre o patrimônio (ROE) acima do mínimo na maior parte dos anos";
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.ACAO;
    }

    @Override
    public ResultadoDoCriterio avaliar(DadosDoAtivo dados) {
        return switch (dados.historicoAnual(regras.historico())) {
            case Indisponivel<List<DemonstrativoAnual>>(var motivo) -> insuficiente(motivo);
            case Disponivel<List<DemonstrativoAnual>>(var anos) -> avaliar(anos);
        };
    }

    private ResultadoDoCriterio avaliar(List<DemonstrativoAnual> anos) {
        BigDecimal minimo = regras.acoes().roeMinimoPercentual();
        // Patrimônio negativo não tem ROE: conta como ano abaixo do mínimo.
        long anosAcima = anos.stream()
            .filter(ano -> ano.roePercentual().map(roe -> roe.compareTo(minimo) >= 0).orElse(false))
            .count();
        BigDecimal proporcao = BigDecimal.valueOf(anosAcima).multiply(CEM)
            .divide(BigDecimal.valueOf(anos.size()), 2, RoundingMode.HALF_EVEN);
        BigDecimal proporcaoMinima = regras.acoes().proporcaoMinimaDeAnosComRoePercentual();

        String detalhe = "ROE ≥ %s em %d de %d anos (%s dos anos; mínimo %s). Por ano: %s."
            .formatted(Formato.percentual(minimo), anosAcima, anos.size(), Formato.percentual(proporcao),
                Formato.percentual(proporcaoMinima), roePorAno(anos));
        return proporcao.compareTo(proporcaoMinima) >= 0 ? aprovado(detalhe) : reprovado(detalhe);
    }

    private static String roePorAno(List<DemonstrativoAnual> anos) {
        return anos.stream()
            .map(ano -> ano.getAno() + ": " + ano.roePercentual().map(Formato::percentual)
                .orElse("patrimônio líquido negativo"))
            .collect(Collectors.joining("; "));
    }
}
