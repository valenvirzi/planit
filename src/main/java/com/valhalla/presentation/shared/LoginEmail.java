package com.valhalla.presentation.shared;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * El correo que ya se escribió en un form de acceso, para que la página de login que sigue lo traiga
 * puesto: después de un intento fallido y al pasar del registro al login con un correo que ya tiene
 * cuenta.
 *
 * <p>Va por la sesión porque en la dirección quedaría en el historial y en los logs. Se lee una sola
 * vez, así no aparece más tarde frente a otra persona que use el mismo navegador.
 */
public final class LoginEmail {

  private static final String ATTRIBUTE = "loginEmail";

  private LoginEmail() {}

  /** Lo deja para la próxima página de login. Se guarda tal como se escribió, tenga cuenta o no. */
  public static void remember(HttpServletRequest request, String email) {
    if (email != null && !email.isBlank()) {
      request.getSession().setAttribute(ATTRIBUTE, email);
    }
  }

  /** El correo que quedó pendiente, o null. Leerlo lo olvida. */
  public static String take(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session == null) {
      return null;
    }
    String email = (String) session.getAttribute(ATTRIBUTE);
    session.removeAttribute(ATTRIBUTE);
    return email;
  }
}
