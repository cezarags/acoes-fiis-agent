package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.qualidade.Disponibilidade.Disponivel;
import br.com.acoesfiis.qualidade.Disponibilidade.Indisponivel;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Dívida líquida / EBITDA: em quantos anos de geração de caixa operacional a empresa
 * pagaria a dívida. Acima de ~2,5x, uma crise ou juros altos podem forçar a empresa a
 * cortar dividendos, vender ativos ou emitir ações (diluindo o acionista).
 *
 * <p>Não vale para bancos: para eles, pegar dinheiro emprestado é o negócio. A solidez
 * de um banco é medida pelo {@link CriterioIndiceDeBasileia}.
 */
@Component
@Order(40)
class CriterioEndividamento implements CriterioDeQualidade {

    private final RegrasDeQualidade regras;

    CriterioEndividamento(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "ENDIVIDAMENTO";
    }

    @Override
    public String descricao() {
        return "Dívida líquida / EBITDA abaixo do limite no ano mais recente";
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
            return naoAplicavel("Bancos não são avaliados por dívida/EBITDA; ver o Índice de Basileia.");
        }
        return switch (dados.demonstrativoMaisRecente(regras.historico())) {
            case Indisponivel<DemonstrativoAnual>(var motivo) -> insuficiente(motivo);
            case Disponivel<DemonstrativoAnual>(var ano) -> avaliar(ano);
        };
    }

    private ResultadoDoCriterio avaliar(DemonstrativoAnual ano) {
        Optional<BigDecimal> dividaLiquida = ano.getDividaLiquida();
        if (dividaLiquida.isEmpty()) {
            return insuficiente("Dívida líquida de %d não informada.".formatted(ano.getAno()));
        }
        if (dividaLiquida.get().signum() <= 0) {
            return aprovado("Caixa líquido em %d: a empresa tem mais caixa do que dívida.".formatted(ano.getAno()));
        }
        Optional<BigDecimal> ebitda = ano.getEbitda();
        if (ebitda.isEmpty()) {
            return insuficiente("EBITDA de %d não informado.".formatted(ano.getAno()));
        }
        if (ebitda.get().signum() <= 0) {
            return reprovado("EBITDA negativo ou zero em %d com dívida líquida positiva: a operação não paga a dívida."
                .formatted(ano.getAno()));
        }
        BigDecimal alavancagem = dividaLiquida.get().divide(ebitda.get(), 2, RoundingMode.HALF_EVEN);
        BigDecimal maximo = regras.acoes().dividaLiquidaSobreEbitdaMaxima();
        String detalhe = "Dívida líquida / EBITDA de %sx em %d (máximo %sx)."
            .formatted(Formato.numero(alavancagem), ano.getAno(), Formato.numero(maximo));
        return alavancagem.compareTo(maximo) <= 0 ? aprovado(detalhe) : reprovado(detalhe);
    }
}
