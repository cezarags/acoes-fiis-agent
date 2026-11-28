package br.com.acoesfiis.alerta;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.precoteto.MetodoDeValuation;
import br.com.acoesfiis.precoteto.OportunidadeDetectada;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Eventos prontos para os testes do módulo, com números fáceis de conferir. */
final class EventosDeTeste {

    static final String ALERTA_ESTATAL = "Ativo controlado pelo governo. Há risco de interferência direta na gestão, "
        + "em preços, investimentos e distribuição de dividendos.";

    private EventosDeTeste() {
    }

    static OportunidadeDetectada wege3(LocalDate pregao) {
        return new OportunidadeDetectada("WEGE3", TipoAtivo.ACAO, pregao, new BigDecimal("15.000000"),
            new BigDecimal("18.33"), MetodoDeValuation.BAZIN, new BigDecimal("18.16"), List.of(),
            List.of("ROE consistente acima do mínimo", "Lucro em todos os anos"));
    }

    static OportunidadeDetectada bbas3Estatal(LocalDate pregao) {
        return new OportunidadeDetectada("BBAS3", TipoAtivo.ACAO, pregao, new BigDecimal("1234.5"),
            new BigDecimal("1500.00"), MetodoDeValuation.GRAHAM, new BigDecimal("17.70"), List.of(ALERTA_ESTATAL),
            List.of("Índice de Basileia acima do mínimo"));
    }

    static OportunidadeDetectada fii(LocalDate pregao) {
        return new OportunidadeDetectada("HGLG11", TipoAtivo.FII, pregao, new BigDecimal("150.10"),
            new BigDecimal("160.00"), MetodoDeValuation.PRECO_SOBRE_VALOR_PATRIMONIAL, new BigDecimal("6.18"),
            List.of(), List.of("Vacância abaixo do máximo"));
    }
}
