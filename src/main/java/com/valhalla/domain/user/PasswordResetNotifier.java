package com.valhalla.domain.user;

import java.time.Duration;

/** [AUT] Los correos de la recuperación de contraseña. */
public interface PasswordResetNotifier {
  /** Manda el link para elegir una contraseña nueva, que sirve durante {@code validity}. */
  void sendResetLink(String recipient, String token, Duration validity);

  /** Avisa que la contraseña ya cambió. */
  void sendPasswordChanged(String recipient);
}
