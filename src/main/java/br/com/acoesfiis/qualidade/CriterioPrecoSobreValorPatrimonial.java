package br.com.acoesfiis.qualidade;

import br.com.acoesfiis.ativo.CotacaoResumo;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.qualidade.Disponibilidade.Disponivel;
import br.com.acoesfiis.qualidade.Disponibilidade.Indisponivel;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * P/VP (preço da cota / valor patrimonial por cota) dentro de uma faixa saudável.
 *
 * <p>Por que isso está num filtro de <b>qualidade</b>, e não só no valuation? Porque os
 * extremos são sinais de risco:
 * <ul>
 *   <li>P/VP muito baixo (ex.: 0,60): o mercado desconfia do patrimônio (calote em CRI,
 *       imóvel que vai ficar vago, laudo otimista). Barato demais costuma ter motivo.</li>
 *   <li>P/VP muito alto (ex.: 1,50): paga-se bem mais que o patrimônio vale.</li>
 * </ul>
 * O "está barato o suficiente para comprar" é trabalho do futuro módulo de preço-teto.
 */
@Component
@Order(140)
class CriterioPrecoSobreValorPatrimonial implements CriterioDeQualidade {

    private final RegrasDeQualidade regras;

    CriterioPrecoSobreValorPatrimonial(RegrasDeQualidade regras) {
        this.regras = regras;
    }

    @Override
    public String codigo() {
        return "PRECO_SOBRE_VALOR_PATRIMONIAL";
    }

    @Override
    public String descricao() {
        return "P/VP dentro da faixa saudável";
    }

    @Override
    public boolean aplicaA(TipoAtivo tipo) {
        return tipo == TipoAtivo.FII;
    }

    @Override
    public ResultadoDoCriterio avaliar(DadosDoAtivo dados) {
        RegrasDeQualidade.Fiis fiis = regras.fiis();
        return switch (dados.indicadorFiiRecente(fiis.idadeMaximaDosIndicadoresEmDias())) {
            case Indisponivel<IndicadorFii>(var motivo) -> insuficiente(motivo);
            case Disponivel<IndicadorFii>(var indicador) -> switch (dados.cotacaoRecente(fiis.idadeMaximaDaCotacaoEmDias())) {
                case Indisponivel<CotacaoResumo>(var motivo) -> insuficiente(motivo);
                case Disponivel<CotacaoResumo>(var cotacao) -> avaliar(indicador, cotacao);
            };
        };
    }

    private ResultadoDoCriterio avaliar(IndicadorFii indicador, CotacaoResumo cotacao) {
        BigDecimal pvp = cotacao.fechamento().divide(indicador.getValorPatrimonialPorCota(), 2, RoundingMode.HALF_EVEN);
        BigDecimal minimo = regras.fiis().precoSobreValorPatrimonialMinimo();
        BigDecimal maximo = regras.fiis().precoSobreValorPatrimonialMaximo();
        String detalhe = "P/VP de %s (cotação de R$ %s em %s / VP de R$ %s em %s). Faixa aceita: %s a %s."
            .formatted(Formato.numero(pvp), Formato.numero(cotacao.fechamento()), cotacao.dataPregao(),
                Formato.numero(indicador.getValorPatrimonialPorCota()), indicador.getDataReferencia(),
                Formato.numero(minimo), Formato.numero(maximo));
        if (pvp.compareTo(minimo) < 0) {
            return reprovado(detalhe + " Muito abaixo do patrimônio: o mercado pode estar precificando um problema.");
        }
        if (pvp.compareTo(maximo) > 0) {
            return reprovado(detalhe + " Muito acima do patrimônio.");
        }
        return aprovado(detalhe);
    }
}
