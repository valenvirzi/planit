package com.valhalla.presentation.shared;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.util.WebUtils;

/**
 * Que en este navegador se inició sesión y todavía no se salió. Es la única forma de distinguir a
 * quien se le terminó la sesión de quien nunca la inició: a los invitados también se les vence la
 * suya, y al navegador no le queda nada que las diferencie.
 *
 * <p>Es una cookie que no dice de quién era la sesión ni permite entrar. Dura lo mismo que la de la
 * sesión: hasta que se cierra el navegador, se sale con "Cerrar sesión" o se explica que terminó.
 */
public final class OpenSessionMark {

  public static final String COOKIE = "planit_open_session";

  private OpenSessionMark() {}

  /** Al iniciar sesión, por cualquiera de los caminos. */
  public static void leave(HttpServletRequest request, HttpServletResponse response) {
    response.addCookie(build(request, "1", -1));
  }

  /** Al salir, o cuando la persona ya se enteró de que la sesión terminó. */
  public static void clear(HttpServletRequest request, HttpServletResponse response) {
    if (WebUtils.getCookie(request, COOKIE) != null) {
      response.addCookie(build(request, "", 0));
    }
  }

  /** Si quedó de una sesión que terminó sola. Vale para un invitado; leerlo lo olvida. */
  public static boolean take(HttpServletRequest request, HttpServletResponse response) {
    boolean left = WebUtils.getCookie(request, COOKIE) != null;
    clear(request, response);
    return left;
  }

  private static Cookie build(HttpServletRequest request, String value, int maxAge) {
    Cookie cookie = new Cookie(COOKIE, value);
    cookie.setPath(request.getContextPath() + "/");
    cookie.setHttpOnly(true);
    cookie.setSecure(request.isSecure());
    cookie.setAttribute("SameSite", "Lax");
    cookie.setMaxAge(maxAge);
    return cookie;
  }
}
