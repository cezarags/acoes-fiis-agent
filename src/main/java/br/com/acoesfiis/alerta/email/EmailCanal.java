package br.com.acoesfiis.alerta.email;

import br.com.acoesfiis.alerta.CanalDeNotificacao;
import br.com.acoesfiis.alerta.FalhaNoEnvioException;
import br.com.acoesfiis.alerta.MensagemDeAlerta;
import java.util.List;
import java.util.Objects;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * <b>Adaptador</b> da porta {@link CanalDeNotificacao} para e-mail via SMTP.
 *
 * <p>Quem fala SMTP é o {@link JavaMailSender} do Spring, configurado pelas propriedades
 * {@code spring.mail.*} (host, porta, usuário, senha). Este adaptador só monta a mensagem
 * e traduz as exceções do Spring Mail para as da porta:
 * <ul>
 *   <li>{@link MailAuthenticationException}: usuário ou senha errados. Permanente.</li>
 *   <li>{@link MailParseException} / {@link MailPreparationException}: endereço inválido,
 *       mensagem mal formada. Permanente.</li>
 *   <li>qualquer outra {@link MailException} (servidor fora, timeout): temporária.</li>
 * </ul>
 */
public class EmailCanal implements CanalDeNotificacao {

    public static final String NOME = "EMAIL";

    private final JavaMailSender remetenteSmtp;
    private final String remetente;
    private final List<String> destinatarios;

    public EmailCanal(JavaMailSender remetenteSmtp, String remetente, List<String> destinatarios) {
        this.remetenteSmtp = Objects.requireNonNull(remetenteSmtp, "remetenteSmtp");
        this.remetente = Objects.requireNonNull(remetente, "remetente");
        this.destinatarios = List.copyOf(destinatarios);
        if (this.destinatarios.isEmpty()) {
            throw new IllegalArgumentException("Informe ao menos um destinatário.");
        }
    }

    @Override
    public String nome() {
        return NOME;
    }

    @Override
    public void enviar(MensagemDeAlerta mensagem) {
        SimpleMailMessage email = new SimpleMailMessage();
        email.setFrom(remetente);
        email.setTo(destinatarios.toArray(String[]::new));
        email.setSubject(mensagem.assunto());
        email.setText(mensagem.corpo());
        try {
            remetenteSmtp.send(email);
        } catch (MailAuthenticationException e) {
            throw FalhaNoEnvioException.permanente("SMTP recusou o login: confira usuário e senha.", e);
        } catch (MailParseException | MailPreparationException e) {
            throw FalhaNoEnvioException.permanente("E-mail inválido: " + e.getMessage(), e);
        } catch (MailException e) {
            throw FalhaNoEnvioException.temporaria("Falha ao enviar e-mail: " + e.getMessage(), e);
        }
    }
}
