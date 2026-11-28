package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.qualidade.Disponibilidade.Disponivel;
import br.com.acoesfiis.qualidade.Disponibilidade.Indisponivel;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Empresa boa dá lucro todo ano, não só nos anos bons do ciclo. */
@Component
@Order(10)
class CriterioLucroConsistente implements CriterioDeQualidade {

    private final RegrasDeQualidade regras;

    CriterioLucroConsistente(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "LUCRO_CONSISTENTE";
    }

    @Override
    public String descricao() {
        return "Lucro líquido positivo em todos os anos do histórico";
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
        List<DemonstrativoAnual> comPrejuizo = anos.stream().filter(ano -> !ano.teveLucro()).toList();
        int tolerados = regras.acoes().anosComPrejuizoTolerados();
        String periodo = "%d a %d".formatted(anos.getLast().getAno(), anos.getFirst().getAno());
        if (comPrejuizo.size() > tolerados) {
            String quais = comPrejuizo.stream()
                .map(ano -> String.valueOf(ano.getAno()))
                .collect(Collectors.joining(", "));
            return reprovado("Prejuízo (ou lucro zero) em %d de %d anos (%s): %s. Tolerância: %d ano(s)."
                .formatted(comPrejuizo.size(), anos.size(), periodo, quais, tolerados));
        }
        return aprovado("Lucro positivo em %d de %d anos (%s)."
            .formatted(anos.size() - comPrejuizo.size(), anos.size(), periodo));
    }
}
