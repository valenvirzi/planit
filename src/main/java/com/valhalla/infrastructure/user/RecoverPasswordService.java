package com.valhalla.infrastructure.user;

import com.valhalla.domain.user.PasswordReset;
import com.valhalla.domain.user.PasswordResetNotifier;
import com.valhalla.infrastructure.security.UserSessions;
import com.valhalla.language.Languages;
import java.util.Locale;
import java.util.Optional;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;

/**
 * Recuperación de contraseña por correo.
 *
 * <p>Todo lo que depende de si el correo tiene cuenta corre en {@code mailExecutor}, fuera de la
 * request: la respuesta es la misma, y tarda lo mismo, haya cuenta o no.
 *
 * <p>Lives in infrastructure, not domain: the domain package must not depend on the framework.
 */
@Service
public class RecoverPasswordService {

  private static final Logger LOGGER = Logger.getLogger(RecoverPasswordService.class.getName());

  private final PasswordResetTokens tokens;
  private final PasswordResetNotifier notifier;
  private final UserSessions userSessions;
  private final TaskExecutor mailExecutor;

  @Autowired
  public RecoverPasswordService(
    PasswordResetTokens tokens,
    PasswordResetNotifier notifier,
    UserSessions userSessions,
    TaskExecutor mailExecutor
  ) {
    this.tokens = tokens;
    this.notifier = notifier;
    this.userSessions = userSessions;
    this.mailExecutor = mailExecutor;
  }

  /** Manda el link si {@code email} es de una cuenta activa. No dice si lo mandó. */
  public void requestLink(String email) {
    inBackground(() -> {
      Optional<String> issued = tokens.issue(email);
      if (issued.isPresent()) {
        String token = issued.get();
        send(() -> notifier.sendResetLink(email, token, PasswordReset.VALIDITY), email, token);
      }
    });
  }

  /** El correo de la cuenta a la que corresponde el link, si todavía sirve. */
  public Optional<String> accountOf(String token) {
    return tokens.accountOf(token);
  }

  /**
   * Cambia la contraseña con el link y cierra todas las sesiones de la cuenta. Devuelve
   * {@code false}, sin cambiar nada, si el link ya no sirve.
   */
  public boolean resetPassword(String token, String newRawPassword) {
    Optional<String> account = tokens.redeem(token, newRawPassword);
    if (account.isEmpty()) {
      return false;
    }
    String email = account.get();
    userSessions.closeAllOf(email);
    inBackground(() -> send(() -> notifier.sendPasswordChanged(email), email, token));
    return true;
  }

  /** El correo sale en otro hilo: el idioma se toma del pedido antes de encolarlo. */
  private void inBackground(Runnable task) {
    Locale language = Languages.current();
    try {
      mailExecutor.execute(() -> {
        LocaleContextHolder.setLocale(language);
        try {
          task.run();
        } catch (RuntimeException e) {
          LOGGER.warning(() -> "Falló un pedido de recuperación: " + e.getClass().getName());
        } finally {
          LocaleContextHolder.resetLocaleContext();
        }
      });
    } catch (TaskRejectedException e) {
      LOGGER.warning("Hay demasiados correos en cola: se descartó uno de recuperación");
    }
  }

  /** El error de un servidor de correo puede citar el mensaje: se anota sin destinatario ni link. */
  private static void send(Runnable mail, String recipient, String token) {
    try {
      mail.run();
    } catch (RuntimeException e) {
      String reason = String
        .valueOf(e.getMessage())
        .replace(token, "<link>")
        .replace(recipient, "<correo>");
      LOGGER.warning(() -> "No se pudo mandar un correo de recuperación: " + reason);
    }
  }
}
