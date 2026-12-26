package com.valhalla.presentation.shared;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Que la sesión de este navegador se cerró desde afuera: la cuenta se abrió en otro lado, cambió su
 * contraseña o se desactivó. La próxima página de login lo explica, una sola vez.
 *
 * <p>Va por la sesión y no por la dirección, como {@link LoginEmail}: así llega aunque en el medio
 * se haya pasado por páginas públicas, y recargar el login no lo repite.
 */
public final class ClosedSession {

  private static final String ATTRIBUTE = "closedSession";

  private ClosedSession() {}

  /** Lo deja para la próxima página de login. */
  public static void remember(HttpServletRequest request) {
    request.getSession().setAttribute(ATTRIBUTE, true);
  }

  /** Si quedó pendiente explicarlo. Leerlo lo olvida. */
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
