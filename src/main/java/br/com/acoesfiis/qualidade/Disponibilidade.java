package br.com.acoesfiis.qualidade;

import java.util.Objects;

/**
 * Um dado que pode estar disponível ou não, e, quando não está, <b>por quê</b>.
 *
 * <p>Parece um {@code Optional}, mas o {@code Optional} vazio não diz o motivo. Aqui o
 * motivo ("só há 3 anos de demonstrativos; o mínimo é 5") vai direto para a
 * explicação que o usuário lê.
 *
 * <p>É uma interface {@code sealed}: só {@link Disponivel} e {@link Indisponivel} podem
 * implementá-la. Com isso o {@code switch} com <i>record patterns</i> do Java 21 sabe
 * que os dois casos são todos os casos, e o compilador reclama se alguém esquecer um:
 *
 * <pre>{@code
 *   return switch (dados.historicoAnual(regras)) {
 *       case Disponivel(var anos) -> avaliar(anos);
 *       case Indisponivel(var motivo) -> insuficiente(motivo);
 *   };
 * }</pre>
 */
sealed interface Disponibilidade<T> {

    record Disponivel<T>(T valor) implements Disponibilidade<T> {
        public Disponivel {
            Objects.requireNonNull(valor, "valor");
        }
    }

    record Indisponivel<T>(String motivo) implements Disponibilidade<T> {
        public Indisponivel {
            Objects.requireNonNull(motivo, "motivo");
        }
    }
}
