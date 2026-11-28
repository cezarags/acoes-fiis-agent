package br.com.acoesfiis.alerta;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class RedatorDeAlertaTest {

    private static final LocalDate PREGAO = LocalDate.of(2026, 11, 27);

    private final RedatorDeAlerta redator = new RedatorDeAlerta();

    @Test
    void mostraCotacaoTetoMargemEResumoDoFiltro() {
        MensagemDeAlerta mensagem = redator.redigir(EventosDeTeste.wege3(PREGAO));

        assertThat(mensagem.assunto()).isEqualTo("Oportunidade: WEGE3 a R$ 15,00 (margem de 18,16%)");
        assertThat(mensagem.corpo())
            .contains("🟢 Oportunidade de compra: WEGE3 (ação)")
            .contains("Cotação: R$ 15,00")
            .contains("Preço-teto (Bazin): R$ 18,33")
            .contains("Margem de segurança: 18,16%")
            .contains("Pregão: 27/11/2026")
            .contains("✅ Aprovado no filtro de qualidade (2 critério(s)):")
            .contains("• ROE consistente acima do mínimo")
            .contains("não é recomendação de investimento")
            .doesNotContain("ATENÇÃO");
    }

    @Test
    void estatalSempreTrazOAlertaAntesDoResumoDoFiltro() {
        MensagemDeAlerta mensagem = redator.redigir(EventosDeTeste.bbas3Estatal(PREGAO));

        assertThat(mensagem.assunto()).endsWith(" - com alertas");
        assertThat(mensagem.corpo()).contains("⚠️ ATENÇÃO\n• " + EventosDeTeste.ALERTA_ESTATAL);
        assertThat(mensagem.corpo().indexOf("ATENÇÃO")).isLessThan(mensagem.corpo().indexOf("Aprovado no filtro"));
    }

    @Test
    void formataMilharEmPortuguesEMetodoLegivel() {
        MensagemDeAlerta mensagem = redator.redigir(EventosDeTeste.bbas3Estatal(PREGAO));

        assertThat(mensagem.corpo())
            .contains("Cotação: R$ 1.234,50")
            .contains("Preço-teto (Graham): R$ 1.500,00");
    }

    @Test
    void fiiUsaPrecoSobreValorPatrimonial() {
        MensagemDeAlerta mensagem = redator.redigir(EventosDeTeste.fii(PREGAO));

        assertThat(mensagem.corpo())
            .contains("HGLG11 (FII)")
            .contains("Preço-teto (P/VP): R$ 160,00");
    }
}
