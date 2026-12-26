package com.valhalla.presentation.shared;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Que la sesión de este navegador se cerró desde afuera: la cuenta cambió su contraseña, su correo o
 * su rol, o se desactivó. La próxima página de login lo explica, una sola vez.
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

  /**
   * Si quedó pendiente explicarlo. Leerlo lo olvida, también para las páginas públicas ({@link
   * OpenSessionMark}). Un script que terminó en el login porque su pedido fue redirigido no lo
   * gasta: esa página no la ve nadie.
   */
  public static boolean take(HttpServletRequest request, HttpServletResponse response) {
    HttpSession session = request.getSession(false);
    String mode = request.getHeader("Sec-Fetch-Mode");
    boolean seen = mode == null || "navigate".equals(mode);
    if (session == null || !seen || session.getAttribute(ATTRIBUTE) == null) {
      return false;
    }
    session.removeAttribute(ATTRIBUTE);
    OpenSessionMark.clear(request, response);
    return true;
  }
}
