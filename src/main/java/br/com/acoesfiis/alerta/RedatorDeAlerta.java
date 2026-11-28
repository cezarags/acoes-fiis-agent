package br.com.acoesfiis.alerta;

import br.com.acoesfiis.ativo.TipoAtivo;
import br.com.acoesfiis.precoteto.MetodoDeValuation;
import br.com.acoesfiis.precoteto.OportunidadeDetectada;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.StringJoiner;
import org.springframework.stereotype.Component;

/**
 * Transforma o evento de oportunidade no texto que o usuário vai ler.
 *
 * <p>Fica separado dos canais (responsabilidade única): o texto é o mesmo no Telegram e
 * no e-mail, e dá para testar a redação sem rede, só comparando strings.
 *
 * <p>Os alertas do filtro de qualidade (ex.: controle estatal) aparecem <b>antes</b> do
 * resumo dos critérios, com destaque. É regra do projeto: todo ativo com interferência
 * direta do governo mostra o alerta, e ele não pode ficar escondido no fim da mensagem.
 */
@Component
class RedatorDeAlerta {

    private static final Locale PT_BR = Locale.of("pt", "BR");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    MensagemDeAlerta redigir(OportunidadeDetectada evento) {
        String assunto = "Oportunidade: %s a %s (margem de %s)%s".formatted(evento.ticker(),
            reais(evento.preco()), percentual(evento.margemPercentual()),
            evento.alertas().isEmpty() ? "" : " - com alertas");

        StringJoiner corpo = new StringJoiner("\n");
        corpo.add("🟢 Oportunidade de compra: %s (%s)".formatted(evento.ticker(), tipo(evento.tipo())));
        corpo.add("");
        corpo.add("Cotação: " + reais(evento.preco()));
        corpo.add("Preço-teto (%s): %s".formatted(metodo(evento.metodo()), reais(evento.precoTeto())));
        corpo.add("Margem de segurança: " + percentual(evento.margemPercentual()));
        corpo.add("Pregão: " + DATA.format(evento.dataPregao()));

        if (!evento.alertas().isEmpty()) {
            corpo.add("");
            corpo.add("⚠️ ATENÇÃO");
            evento.alertas().forEach(alerta -> corpo.add("• " + alerta));
        }

        corpo.add("");
        corpo.add("✅ Aprovado no filtro de qualidade (%d critério(s)):".formatted(evento.criteriosAprovados().size()));
        evento.criteriosAprovados().forEach(criterio -> corpo.add("• " + criterio));

        corpo.add("");
        corpo.add("Alerta informativo, não é recomendação de investimento. Confira os dados antes de decidir.");
        return new MensagemDeAlerta(assunto, corpo.toString());
    }

    private static String reais(BigDecimal valor) {
        return "R$ " + String.format(PT_BR, "%,.2f", valor);
    }

    private static String percentual(BigDecimal valor) {
        return String.format(PT_BR, "%.2f%%", valor);
    }

    private static String tipo(TipoAtivo tipo) {
        return switch (tipo) {
            case ACAO -> "ação";
            case FII -> "FII";
        };
    }

    private static String metodo(MetodoDeValuation metodo) {
        return switch (metodo) {
            case BAZIN -> "Bazin";
            case GRAHAM -> "Graham";
            case PRECO_SOBRE_VALOR_PATRIMONIAL -> "P/VP";
        };
    }
}
