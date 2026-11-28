package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.qualidade.Disponibilidade.Disponivel;
import br.com.acoesfiis.qualidade.Disponibilidade.Indisponivel;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Índice de Basileia: capital próprio do banco em relação aos ativos ponderados pelo
 * risco. Quanto maior, mais perdas o banco aguenta antes de quebrar. O Banco Central
 * exige um mínimo regulatório; o limite padrão daqui fica acima dele, para ter folga.
 */
@Component
@Order(50)
class CriterioIndiceDeBasileia implements CriterioDeQualidade {

    private final RegrasDeQualidade regras;

    CriterioIndiceDeBasileia(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "INDICE_DE_BASILEIA";
    }

    @Override
    public String descricao() {
        return "Índice de Basileia acima do mínimo (só bancos)";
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
        if (!perfil.get().ehBanco()) {
            return naoAplicavel("Só se aplica a bancos.");
        }
        return switch (dados.demonstrativoMaisRecente(regras.historico())) {
            case Indisponivel<DemonstrativoAnual>(var motivo) -> insuficiente(motivo);
            case Disponivel<DemonstrativoAnual>(var ano) -> avaliar(ano);
        };
    }

    private ResultadoDoCriterio avaliar(DemonstrativoAnual ano) {
        Optional<BigDecimal> basileia = ano.getIndiceBasileia();
        if (basileia.isEmpty()) {
            return insuficiente("Índice de Basileia de %d não informado.".formatted(ano.getAno()));
        }
        BigDecimal minimo = regras.acoes().indiceDeBasileiaMinimoPercentual();
        String detalhe = "Índice de Basileia de %s em %d (mínimo %s)."
            .formatted(Formato.percentual(basileia.get()), ano.getAno(), Formato.percentual(minimo));
        return basileia.get().compareTo(minimo) >= 0 ? aprovado(detalhe) : reprovado(detalhe);
    }
}
