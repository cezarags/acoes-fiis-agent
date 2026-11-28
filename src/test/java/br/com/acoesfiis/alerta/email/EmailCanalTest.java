package br.com.acoesfiis.alerta.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.acoesfiis.alerta.FalhaNoEnvioException;
import br.com.acoesfiis.alerta.MensagemDeAlerta;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * O {@link JavaMailSender} é um mock: verificamos o que pediríamos ao SMTP sem abrir
 * conexão nenhuma. É seguro mockar aqui porque a interface é do Spring, estável, e o que
 * queremos testar é a nossa tradução (mensagem montada e exceções classificadas).
 */
class EmailCanalTest {

    private static final MensagemDeAlerta MENSAGEM = new MensagemDeAlerta("Oportunidade: WEGE3", "corpo");

    private final JavaMailSender smtp = mock(JavaMailSender.class);
    private final EmailCanal canal = new EmailCanal(smtp, "agente@exemplo.com",
        List.of("eu@exemplo.com", "outra@exemplo.com"));

    @Test
    void montaOEmailComRemetenteDestinatariosAssuntoECorpo() {
        canal.enviar(MENSAGEM);

        ArgumentCaptor<SimpleMailMessage> enviado = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp).send(enviado.capture());
        assertThat(enviado.getValue().getFrom()).isEqualTo("agente@exemplo.com");
        assertThat(enviado.getValue().getTo()).containsExactly("eu@exemplo.com", "outra@exemplo.com");
        assertThat(enviado.getValue().getSubject()).isEqualTo("Oportunidade: WEGE3");
        assertThat(enviado.getValue().getText()).isEqualTo("corpo");
    }

    @Test
    void loginRecusadoEPermanente() {
        doThrow(new MailAuthenticationException("535 bad credentials")).when(smtp).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> canal.enviar(MENSAGEM))
            .isInstanceOfSatisfying(FalhaNoEnvioException.class, f -> assertThat(f.temporaria()).isFalse());
    }

    @Test
    void servidorForaDoArETemporario() {
        doThrow(new MailSendException("Connection refused")).when(smtp).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> canal.enviar(MENSAGEM))
            .isInstanceOfSatisfying(FalhaNoEnvioException.class, f -> assertThat(f.temporaria()).isTrue());
    }

    @Test
    void exigeAoMenosUmDestinatario() {
        assertThatThrownBy(() -> new EmailCanal(smtp, "agente@exemplo.com", List.of()))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
