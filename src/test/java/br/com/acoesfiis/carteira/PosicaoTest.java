package br.com.acoesfiis.carteira;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.acoesfiis.shared.exception.RegraDeNegocioException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * A regra do preço médio é a mais importante deste módulo, então ela tem testes
 * unitários próprios, independentes do banco e da API.
 */
class PosicaoTest {

    private static final Long ATIVO = 1L;

    private final Carteira carteira = new Carteira("Teste");

    @Test
    void compraInicialDefineOPrecoMedio() {
        Posicao posicao = new Posicao(carteira, ATIVO, 100, new BigDecimal("10.50"));

        assertThat(posicao.getQuantidade()).isEqualTo(100);
        assertThat(posicao.getPrecoMedio()).isEqualByComparingTo("10.50");
    }

    @Test
    void novaCompraRecalculaPrecoMedioPonderado() {
        Posicao posicao = new Posicao(carteira, ATIVO, 100, new BigDecimal("10"));

        posicao.comprar(300, new BigDecimal("14"));

        // (100 * 10 + 300 * 14) / 400 = 5200 / 400 = 13
        assertThat(posicao.getQuantidade()).isEqualTo(400);
        assertThat(posicao.getPrecoMedio()).isEqualByComparingTo("13");
    }

    @Test
    void dizimaPeriodicaEhArredondadaEmSeisCasas() {
        Posicao posicao = new Posicao(carteira, ATIVO, 1, new BigDecimal("10"));

        posicao.comprar(2, new BigDecimal("11"));

        // 32 / 3 = 10,666666... -> 10,666667
        assertThat(posicao.getPrecoMedio()).isEqualByComparingTo("10.666667");
    }

    @Test
    void vendaReduzQuantidadeSemAlterarPrecoMedio() {
        Posicao posicao = new Posicao(carteira, ATIVO, 100, new BigDecimal("10"));
        posicao.comprar(100, new BigDecimal("12"));

        posicao.vender(150);

        assertThat(posicao.getQuantidade()).isEqualTo(50);
        assertThat(posicao.getPrecoMedio()).isEqualByComparingTo("11");
    }

    @Test
    void naoVendeMaisDoQueAPosicaoTem() {
        Posicao posicao = new Posicao(carteira, ATIVO, 10, new BigDecimal("10"));

        assertThatThrownBy(() -> posicao.vender(11))
            .isInstanceOf(RegraDeNegocioException.class)
            .hasMessageContaining("posição tem 10");
        assertThat(posicao.getQuantidade()).isEqualTo(10);
    }

    @Test
    void recusaQuantidadeOuPrecoNaoPositivos() {
        assertThatThrownBy(() -> new Posicao(carteira, ATIVO, 0, BigDecimal.TEN))
            .isInstanceOf(RegraDeNegocioException.class);
        assertThatThrownBy(() -> new Posicao(carteira, ATIVO, 10, BigDecimal.ZERO))
            .isInstanceOf(RegraDeNegocioException.class);
    }

    @Test
    void carteiraRemovePosicaoZerada() {
        carteira.registrarCompra(ATIVO, 10, BigDecimal.TEN);

        carteira.registrarVenda(ATIVO, 10);

        assertThat(carteira.getPosicoes()).isEmpty();
    }
}
