package com.valhalla.infrastructure.email;

import com.valhalla.domain.user.PasswordResetNotifier;
import com.valhalla.language.Texts;
import java.time.Duration;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;

/** Los correos de la recuperación. {@code origin} sale de APP_BASE_URL, no de la request. */
public class SmtpPasswordResetNotifier implements PasswordResetNotifier {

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
      Texts.get("email.reset.subject"),
      Texts.get("email.reset.body", resetLink(origin, token), validity.toMinutes())
    );
  }

  @Override
  public void sendPasswordChanged(String recipient) {
    send(
      recipient,
      Texts.get("email.password-changed.subject"),
      Texts.get("email.password-changed.body", origin + "/auth/forgot-password")
    );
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
