package com.valhalla.infrastructure.email;

import com.valhalla.domain.user.PasswordResetNotifier;
import java.time.Duration;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;

/** [AUT] Los correos de la recuperación. {@code origin} sale de APP_BASE_URL, no de la request. */
public class SmtpPasswordResetNotifier implements PasswordResetNotifier {

  private static final String LINK_TEXT =
    """
    Recibimos un pedido para cambiar la contraseña de tu cuenta de PlanIt. Elegí la nueva en este link:

    %s

    Vence en %d minutos y sirve una sola vez. Si pediste más de uno, usá el último.

    Si no lo pediste, ignorá este correo: tu contraseña sigue siendo la misma.
    """;

  private static final String CHANGED_TEXT =
    """
    La contraseña de tu cuenta de PlanIt cambió y cerramos las sesiones que estaban abiertas.

    Si no fuiste vos, elegí otra ahora: %s/auth/forgot-password
    """;

  private final MailSender sender;
  private final String from;
  private final String origin;

  public SmtpPasswordResetNotifier(MailSender sender, String from, String origin) {
    this.sender = sender;
    this.from = from;
    this.origin = origin;
  }

  static String resetLink(String origin, String token) {
    return origin + "/auth/reset-password?token=" + token;
  }

  @Override
  public void sendResetLink(String recipient, String token, Duration validity) {
    send(
      recipient,
      "Elegí una contraseña nueva para PlanIt",
      LINK_TEXT.formatted(resetLink(origin, token), validity.toMinutes())
    );
  }

  @Override
  public void sendPasswordChanged(String recipient) {
    send(recipient, "Tu contraseña de PlanIt cambió", CHANGED_TEXT.formatted(origin));
  }

  private void send(String recipient, String subject, String text) {
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(from);
    message.setTo(recipient);
    message.setSubject(subject);
    message.setText(text);
    sender.send(message);
  }
}
