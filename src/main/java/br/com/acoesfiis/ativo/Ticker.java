package br.com.acoesfiis.ativo;

import br.com.acoesfiis.shared.exception.DadoInvalidoException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Código de negociação na B3 (PETR4, HGLG11...). É um <b>Value Object</b>: não tem
 * identidade própria, é imutável e só existe se for válido.
 *
 * <p>Por que não usar {@code String}? Porque uma {@code String} aceita "petr4 ",
 * "" ou "XPTO". Com um tipo próprio, a validação e a normalização acontecem em um
 * único lugar e qualquer {@code Ticker} que circula pelo sistema já é garantidamente
 * válido.
 *
 * <p>Note que o formato não diz se é ação ou FII: units como TAEE11 também terminam
 * em 11. Por isso o tipo é informado no cadastro.
 */
public record Ticker(String valor) {

    private static final Pattern FORMATO_B3 = Pattern.compile("^[A-Z]{4}[0-9]{1,2}$");

    public Ticker {
        if (valor == null || !FORMATO_B3.matcher(valor).matches()) {
            throw new DadoInvalidoException(
                "Ticker inválido: '%s'. Use 4 letras seguidas de 1 ou 2 dígitos, como PETR4 ou HGLG11.".formatted(valor));
        }
    }

    /** Aceita entrada do usuário com espaços ou minúsculas: " petr4" vira "PETR4". */
    public static Ticker of(String bruto) {
        if (bruto == null) {
            throw new DadoInvalidoException("Ticker é obrigatório.");
        }
        return new Ticker(bruto.strip().toUpperCase(Locale.ROOT));
    }

    @Override
    public String toString() {
        return valor;
    }
}
