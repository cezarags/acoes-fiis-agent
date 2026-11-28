package br.com.acoesfiis.ativo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.acoesfiis.shared.exception.DadoInvalidoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Teste unitário puro: sem Spring e sem banco, roda em milissegundos. */
class TickerTest {

    @Test
    void normalizaEspacosEMinusculas() {
        assertThat(Ticker.of("  hglg11 ").valor()).isEqualTo("HGLG11");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PETR4", "ITUB4", "TAEE11", "HGLG11"})
    void aceitaFormatoDaB3(String ticker) {
        assertThat(Ticker.of(ticker).valor()).isEqualTo(ticker);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"PETR", "PETR123", "PET4", "1234A", "PETR-4"})
    void recusaFormatoInvalido(String ticker) {
        assertThatThrownBy(() -> Ticker.of(ticker)).isInstanceOf(DadoInvalidoException.class);
    }
}
