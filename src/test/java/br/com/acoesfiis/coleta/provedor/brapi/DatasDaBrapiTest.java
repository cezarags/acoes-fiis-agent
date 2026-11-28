package br.com.acoesfiis.coleta.provedor.brapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DatasDaBrapiTest {

    @Test
    void isoEmUtcEhConvertidoParaODiaEmBrasilia() {
        // 03:00Z = 00:00 em Brasília.
        assertThat(DatasDaBrapi.paraData("2026-10-01T03:00:00.000Z")).isEqualTo(LocalDate.of(2026, 10, 1));
        // 02:00Z ainda é dia 30/09 em Brasília (23:00). Cortar o texto daria a data errada.
        assertThat(DatasDaBrapi.paraData("2026-10-01T02:00:00.000Z")).isEqualTo(LocalDate.of(2026, 9, 30));
    }

    @Test
    void formatoDosFiisUsaAParteDeData() {
        assertThat(DatasDaBrapi.paraData("2025-12-01 00:00:00+00")).isEqualTo(LocalDate.of(2025, 12, 1));
    }

    @Test
    void ausenteViraNulo() {
        assertThat(DatasDaBrapi.paraData(null)).isNull();
        assertThat(DatasDaBrapi.paraData(" ")).isNull();
    }

    @Test
    void rotulosComESemAcentoSaoReconhecidos() {
        assertThat(BrapiProvedor.paraTipo("AMORTIZAÇÃO")).contains(br.com.acoesfiis.ativo.TipoProvento.AMORTIZACAO);
        assertThat(BrapiProvedor.paraTipo(" jcp ")).contains(br.com.acoesfiis.ativo.TipoProvento.JCP);
        assertThat(BrapiProvedor.paraTipo("BONIFICACAO")).isEmpty();
    }
}
