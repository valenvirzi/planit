package com.valhalla.infrastructure.email;

import com.valhalla.domain.user.PasswordResetNotifier;
import java.time.Duration;
import java.util.logging.Logger;

/**
 * [AUT] La recuperación sin SMTP. En desarrollo deja el link en el log, para poder seguir el flujo;
 * en cualquier otro despliegue solo avisa que falta configurar el correo.
 */
public class LoggingPasswordResetNotifier implements PasswordResetNotifier {

  private static final Logger LOGGER = Logger.getLogger(
    LoggingPasswordResetNotifier.class.getName()
  );

  private final String origin;
  private final boolean development;

  public LoggingPasswordResetNotifier(String origin, boolean development) {
    this.origin = origin;
    this.development = development;
  }

  @Override
  public void sendResetLink(String recipient, String token, Duration validity) {
    if (development) {
      LOGGER.info(() ->
        "SMTP no configurado. Link para elegir una contraseña nueva (solo en desarrollo): " +
        SmtpPasswordResetNotifier.resetLink(origin, token)
      );
    } else {
      LOGGER.warning(
        "SMTP no configurado: no se mandó un link de recuperación de contraseña. " +
        "Falta SMTP_HOST (docs/setup.md, sección Email)."
      );
    }
  }

  @Override
  public void sendPasswordChanged(String recipient) {
    LOGGER.info("SMTP no configurado: no se mandó el aviso de contraseña cambiada");
  }
}
