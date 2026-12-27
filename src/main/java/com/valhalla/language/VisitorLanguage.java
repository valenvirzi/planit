package com.valhalla.language;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.util.WebUtils;

/**
 * El idioma de quien visita: el que eligió en el menú, y si no eligió ninguno el primero de los
 * nuestros que pide su navegador. A quien no habla ninguno de los dos le toca el inglés.
 *
 * <p>La elección va en una cookie y no en la cuenta: también vale sin sesión.
 */
public class VisitorLanguage implements LocaleResolver {

  static final String COOKIE = "planit-language";
  private static final Duration REMEMBERED_FOR = Duration.ofDays(365);

  @Override
  public Locale resolveLocale(HttpServletRequest request) {
    return chosen(request).orElseGet(() -> preferredByBrowser(request));
  }

  @Override
  public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
    ResponseCookie cookie = ResponseCookie
      .from(COOKIE, locale.getLanguage())
      .path("/")
      .maxAge(REMEMBERED_FOR)
      .httpOnly(true)
      .secure(request.isSecure())
      .sameSite("Lax")
      .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }

  private static Optional<Locale> chosen(HttpServletRequest request) {
    Cookie cookie = WebUtils.getCookie(request, COOKIE);
    return cookie == null ? Optional.empty() : Languages.ofCode(cookie.getValue());
  }

  private static Locale preferredByBrowser(HttpServletRequest request) {
    // Sin el encabezado, getLocales() devuelve el idioma del servidor.
    if (request.getHeader(HttpHeaders.ACCEPT_LANGUAGE) == null) {
      return Languages.FALLBACK;
    }
    return Collections
      .list(request.getLocales())
      .stream()
      .flatMap(locale -> Languages.ofCode(locale.getLanguage()).stream())
      .findFirst()
      .orElse(Languages.ENGLISH);
  }
}
