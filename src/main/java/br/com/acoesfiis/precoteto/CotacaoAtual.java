package br.com.acoesfiis.precoteto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * O preço que vamos comparar com o teto.
 *
 * @param dataPregao pregão a que o preço pertence (no fuso da B3)
 * @param origem     de onde veio, para o usuário saber o que está vendo
 *                   (ex.: "intradiário brapi às 14:30" ou "fechamento de 27/11")
 */
record CotacaoAtual(BigDecimal preco, LocalDate dataPregao, String origem) {

    CotacaoAtual {
        Objects.requireNonNull(preco, "preco");
        Objects.requireNonNull(dataPregao, "dataPregao");
        Objects.requireNonNull(origem, "origem");
    }
}
