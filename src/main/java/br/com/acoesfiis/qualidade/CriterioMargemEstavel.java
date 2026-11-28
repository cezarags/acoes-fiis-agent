package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.qualidade.Disponibilidade.Disponivel;
import br.com.acoesfiis.qualidade.Disponibilidade.Indisponivel;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Margem líquida estável: a empresa consegue repassar custos e não depende de um
 * único ano bom. A regra: a <b>pior</b> margem do período precisa ser pelo menos
 * X% da margem média (padrão 50%). Margem de 20% na média que caiu para 4% num ano
 * reprova; oscilar entre 15% e 22% passa.
 *
 * <p>Escolhemos essa regra, e não o desvio padrão, porque ela é fácil de explicar numa
 * frase e pega exatamente o que nos preocupa: um ano de colapso.
 */
@Component
@Order(30)
class CriterioMargemEstavel implements CriterioDeQualidade {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final RegrasDeQualidade regras;

    CriterioMargemEstavel(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "MARGEM_ESTAVEL";
    }

    @Override
    public String descricao() {
        return "Margem líquida sem colapso em nenhum ano do histórico";
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.ACAO;
    }

    @Override
    public ResultadoDoCriterio avaliar(DadosDoAtivo dados) {
        Optional<PerfilDeAnalise> perfil = dados.perfil();
        if (perfil.isEmpty()) {
            return insuficiente(DadosDoAtivo.SEM_PERFIL);
        }
        if (perfil.get().ehBanco()) {
            return naoAplicavel("Bancos não têm receita líquida comparável à de outras empresas.");
        }
        return switch (dados.historicoAnual(regras.historico())) {
            case Indisponivel<List<DemonstrativoAnual>>(var motivo) -> insuficiente(motivo);
            case Disponivel<List<DemonstrativoAnual>>(var anos) -> avaliar(anos);
        };
    }

    private ResultadoDoCriterio avaliar(List<DemonstrativoAnual> anos) {
        List<Integer> semReceita = anos.stream()
            .filter(ano -> ano.margemLiquidaPercentual().isEmpty())
            .map(DemonstrativoAnual::getAno)
            .toList();
        if (!semReceita.isEmpty()) {
            return insuficiente("Receita líquida não informada em: %s.".formatted(semReceita));
        }

        List<BigDecimal> margens = anos.stream().map(ano -> ano.margemLiquidaPercentual().orElseThrow()).toList();
        BigDecimal media = margens.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
            .divide(BigDecimal.valueOf(margens.size()), 4, RoundingMode.HALF_EVEN);
        DemonstrativoAnual pior = anos.stream()
            .min(Comparator.comparing(ano -> ano.margemLiquidaPercentual().orElseThrow()))
            .orElseThrow();
        BigDecimal piorMargem = pior.margemLiquidaPercentual().orElseThrow();

        if (media.signum() <= 0) {
            return reprovado("Margem líquida média de %s: a empresa não gera lucro de forma sustentável."
                .formatted(Formato.percentual(media)));
        }
        BigDecimal pisoPercentual = regras.acoes().margemMinimaSobreMediaPercentual();
        BigDecimal piso = media.multiply(pisoPercentual).divide(CEM, 4, RoundingMode.HALF_EVEN);
        String detalhe = "Margem média de %s; pior ano %d com %s (piso: %s da média = %s)."
            .formatted(Formato.percentual(media), pior.getAno(), Formato.percentual(piorMargem),
                Formato.percentual(pisoPercentual), Formato.percentual(piso));
        return piorMargem.compareTo(piso) >= 0 ? aprovado(detalhe) : reprovado(detalhe);
    }
}
