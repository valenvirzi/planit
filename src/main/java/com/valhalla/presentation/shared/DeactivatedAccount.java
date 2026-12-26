package com.valhalla.presentation.shared;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Que alguien puso la contraseña correcta de una cuenta desactivada: la página de login que sigue le
 * dice por qué no entró, una sola vez (01-LOG AC-05).
 *
 * <p>Va por la sesión y no por la dirección, como {@link LoginEmail}.
 */
public final class DeactivatedAccount {

  public static final String MESSAGE =
    "Tu cuenta está desactivada: mientras siga así no podés ingresar.";

  private static final String ATTRIBUTE = "deactivatedAccount";

  private DeactivatedAccount() {}

  /** Lo deja para la próxima página de login. */
  public static void remember(HttpServletRequest request) {
    request.getSession().setAttribute(ATTRIBUTE, true);
  }

  /** Si quedó pendiente decirlo. Leerlo lo olvida. */
  public static boolean take(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session == null) {
      return false;
    }
    boolean pending = session.getAttribute(ATTRIBUTE) != null;
    session.removeAttribute(ATTRIBUTE);
    return pending;
  }
}
