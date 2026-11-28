package br.com.acoesfiis.precoteto;

import br.com.acoesfiis.ativo.TipoAtivo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Compara a cotação com o teto e decide se há oportunidade.
 *
 * <pre>
 *   margem de segurança = (teto - preço) / teto
 * </pre>
 *
 * <p>Exemplo: teto R$ 20,00 e preço R$ 17,00 dão margem de 3 / 20 = 15%. Com margem
 * mínima de 10%, é oportunidade. A R$ 18,50 a margem é 7,5%: está abaixo do teto, mas
 * sem folga suficiente para absorver um erro na estimativa. É essa folga que Graham
 * chamava de margem de segurança: o teto é uma estimativa, não uma verdade.
 *
 * <p>Por que dividir pelo teto, e não pelo preço? Porque a pergunta é "quanto o preço
 * pode cair em relação ao valor que estimei?". Dividindo pelo preço, a mesma diferença
 * de R$ 3 viraria 17,6%, um número mais bonito e menos conservador.
 *
 * <p>Função pura: não sabe nada de banco, filtro de qualidade ou relógio. Quem garante
 * que só ativos aprovados chegam aqui é o {@link OportunidadeService}, que exige um
 * {@code AtivoAprovado}.
 */
@Component
class AvaliadorDeOportunidade {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final RegrasDePrecoTeto regras;

    AvaliadorDeOportunidade(RegrasDePrecoTeto regras) {
        this.regras = regras;
    }

    AvaliacaoDeOportunidade avaliar(String ticker, TipoAtivo tipo, List<String> alertas, Optional<TetoVigente> teto,
                                    Optional<CotacaoAtual> cotacao, LocalDate hoje) {
        BigDecimal margemMinima = margemMinima(tipo);
        int idadeMaximaDoTeto = regras.oportunidade().idadeMaximaDoPrecoTetoEmDias();
        if (teto.isEmpty() || idade(teto.get().dataCalculo(), hoje) > idadeMaximaDoTeto) {
            String motivo = teto.map(t -> "O preço-teto mais recente é de %s (máximo %d dias)."
                    .formatted(t.dataCalculo(), idadeMaximaDoTeto))
                .orElse("Preço-teto ainda não calculado (ou nenhum método se aplicou).");
            return semConta(ticker, Veredito.SEM_PRECO_TETO, margemMinima, motivo, alertas);
        }
        int idadeMaximaDaCotacao = regras.oportunidade().idadeMaximaDaCotacaoEmDias();
        if (cotacao.isEmpty() || idade(cotacao.get().dataPregao(), hoje) > idadeMaximaDaCotacao) {
            String motivo = cotacao.map(c -> "A cotação mais recente é de %s (máximo %d dias)."
                    .formatted(c.dataPregao(), idadeMaximaDaCotacao))
                .orElse("Nenhuma cotação registrada.");
            return semConta(ticker, Veredito.SEM_COTACAO, margemMinima, motivo, alertas);
        }

        BigDecimal valorTeto = teto.get().valor();
        BigDecimal preco = cotacao.get().preco();
        // Arredondamos a margem PARA BAIXO: 9,999% vira 9,99% e não passa num mínimo de 10%.
        BigDecimal margem = valorTeto.subtract(preco).multiply(CEM).divide(valorTeto, 2, RoundingMode.DOWN);

        Veredito veredito;
        if (preco.compareTo(valorTeto) >= 0) {
            veredito = Veredito.ACIMA_DO_TETO;
        } else if (margem.compareTo(margemMinima) < 0) {
            veredito = Veredito.MARGEM_INSUFICIENTE;
        } else {
            veredito = Veredito.OPORTUNIDADE;
        }
        String motivo = "Preço %s (%s) contra teto %s (%s): margem de %s; mínimo %s.".formatted(
            Formato.reais(preco), cotacao.get().origem(), Formato.reais(valorTeto), teto.get().metodo(),
            Formato.percentual(margem), Formato.percentual(margemMinima));
        return new AvaliacaoDeOportunidade(ticker, veredito, preco, cotacao.get().dataPregao(), cotacao.get().origem(),
            valorTeto, teto.get().metodo(), margem, margemMinima, motivo, alertas);
    }

    BigDecimal margemMinima(TipoAtivo tipo) {
        return switch (tipo) {
            case ACAO -> regras.acoes().margemMinimaPercentual();
            case FII -> regras.fiis().margemMinimaPercentual();
        };
    }

    private static long idade(LocalDate data, LocalDate hoje) {
        return ChronoUnit.DAYS.between(data, hoje);
    }

    private static AvaliacaoDeOportunidade semConta(String ticker, Veredito veredito, BigDecimal margemMinima,
                                                    String motivo, List<String> alertas) {
        return new AvaliacaoDeOportunidade(ticker, veredito, null, null, null, null, null, null, margemMinima, motivo,
            alertas);
    }
}
