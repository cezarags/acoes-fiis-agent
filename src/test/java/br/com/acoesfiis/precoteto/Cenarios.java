package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.ProventoResumo;
import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.ativo.TipoProvento;
import br.com.acoesfiis.coleta.LeituraDeMercado.IndicadoresPorAcao;
import br.com.acoesfiis.qualidade.ValorPatrimonialPorCota;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Dados de teste do preço-teto, com data fixa e as regras do application.yml. */
final class Cenarios {

    static final LocalDate HOJE = LocalDate.of(2026, 6, 15);

    private Cenarios() {
    }

    /** Mesmos valores do application.yml (o RegrasDePrecoTetoBindingTest garante). */
    static RegrasDePrecoTeto regrasPadrao() {
        return new RegrasDePrecoTeto(
            new RegrasDePrecoTeto.Acoes(bd("6"), 5, bd("22.5"), 30, bd("10")),
            new RegrasDePrecoTeto.Fiis(bd("1.00"), 120, bd("5")),
            new RegrasDePrecoTeto.Oportunidade(4, 4),
            new RegrasDePrecoTeto.Agendamento(false, "0 0 20 * * MON-FRI", "0 5/15 10-18 * * MON-FRI"));
    }

    static BigDecimal bd(String valor) {
        return new BigDecimal(valor);
    }

    static ProventoResumo provento(TipoProvento tipo, String valor, LocalDate dataCom) {
        return new ProventoResumo(tipo, bd(valor), dataCom, dataCom.plusDays(20));
    }

    static ProventoResumo dividendo(String valor, int ano) {
        return provento(TipoProvento.DIVIDENDO, valor, LocalDate.of(ano, 4, 10));
    }

    static IndicadoresPorAcao lpaVpa(String lpa, String vpa, LocalDate data) {
        return new IndicadoresPorAcao(data, lpa == null ? null : bd(lpa), vpa == null ? null : bd(vpa), "brapi");
    }

    static InsumosDoAtivo acao(List<ProventoResumo> proventos, Optional<IndicadoresPorAcao> fundamentos) {
        return new InsumosDoAtivo(1L, "WEGE3", TipoAtivo.ACAO, proventos, fundamentos, Optional.empty(), HOJE);
    }

    static InsumosDoAtivo fii(Optional<ValorPatrimonialPorCota> vp) {
        return new InsumosDoAtivo(2L, "HGLG11", TipoAtivo.FII, List.of(), Optional.empty(), vp, HOJE);
    }

    static ValorPatrimonialPorCota vp(String valor, LocalDate data) {
        return new ValorPatrimonialPorCota(data, bd(valor), "relatorio-gerencial");
    }
}
