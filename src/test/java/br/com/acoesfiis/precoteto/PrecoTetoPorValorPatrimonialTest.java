package br.com.acoesfiis.precoteto;

import static br.com.acoesfiis.precoteto.Cenarios.HOJE;
import static br.com.acoesfiis.precoteto.Cenarios.bd;
import static br.com.acoesfiis.precoteto.Cenarios.fii;
import static br.com.acoesfiis.precoteto.Cenarios.regrasPadrao;
import static br.com.acoesfiis.precoteto.Cenarios.vp;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.acoesfiis.ativo.TipoAtivo;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PrecoTetoPorValorPatrimonialTest {

    private final PrecoTetoPorValorPatrimonial pvp = new PrecoTetoPorValorPatrimonial(regrasPadrao());

    @Test
    void tetoEhOValorPatrimonialVezesPvpMaximo() {
        // VP 100,00 x 1,00 = 100,00
        Estimativa estimativa = pvp.estimar(fii(Optional.of(vp("100.00", HOJE.minusDays(20)))));

        assertThat(estimativa).isInstanceOfSatisfying(Estimativa.Calculada.class,
            c -> assertThat(c.valor()).isEqualByComparingTo("100.00"));
    }

    @Test
    void pvpMaximoMenorDaDescontoSobreOPatrimonio() {
        RegrasDePrecoTeto regras = regrasPadrao();
        RegrasDePrecoTeto exigente = new RegrasDePrecoTeto(regras.acoes(),
            new RegrasDePrecoTeto.Fiis(bd("0.95"), 120, bd("5")), regras.oportunidade(), regras.agendamento());

        // VP 98,765 x 0,95 = 93,82675 -> 93,82
        Estimativa estimativa = new PrecoTetoPorValorPatrimonial(exigente)
            .estimar(fii(Optional.of(vp("98.765", HOJE))));

        assertThat(estimativa).isInstanceOfSatisfying(Estimativa.Calculada.class,
            c -> assertThat(c.valor()).isEqualByComparingTo("93.82"));
    }

    @Test
    void valorPatrimonialVelhoOuAusenteNaoCalcula() {
        assertThat(pvp.estimar(fii(Optional.of(vp("100.00", HOJE.minusDays(121))))))
            .isInstanceOf(Estimativa.NaoCalculada.class);
        assertThat(pvp.estimar(fii(Optional.empty()))).isInstanceOf(Estimativa.NaoCalculada.class);
    }

    @Test
    void soSeAplicaAFii() {
        assertThat(pvp.aplicaA(TipoAtivo.FII)).isTrue();
        assertThat(pvp.aplicaA(TipoAtivo.ACAO)).isFalse();
    }
}
