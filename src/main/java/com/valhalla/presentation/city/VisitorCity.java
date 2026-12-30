package com.valhalla.presentation.city;

import com.valhalla.domain.place.City;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseCookie;
import org.springframework.web.util.WebUtils;

/**
 * La ciudad de quien visita: la que eligió, y si no eligió ninguna la de la zona horaria de su
 * navegador. A quien está en otra parte le toca Nueva York.
 *
 * <p>La elección va en una cookie y no en la cuenta, igual que el idioma: también vale sin sesión.
 */
public final class VisitorCity {

  static final String CHOSEN_COOKIE = "planit-city";
  /** La escribe layouts/base.html: el navegador no manda su zona horaria por su cuenta. */
  static final String TIME_ZONE_COOKIE = "planit-time-zone";
  static final City FALLBACK = City.NEW_YORK;

  private static final Duration REMEMBERED_FOR = Duration.ofDays(365);
  private static final String ZONES_ELSEWHERE = City
    .perTimeZone()
    .entrySet()
    .stream()
    .filter(zone -> zone.getValue() != FALLBACK)
    .map(Map.Entry::getKey)
    .collect(Collectors.joining(" "));

  private VisitorCity() {}

  public static City of(HttpServletRequest request) {
    return chosen(request).or(() -> guessed(request)).orElse(FALLBACK);
  }

  /** La zona horaria del navegador; hasta que se sepa, la de la ciudad que se le muestra. */
  public static ZoneId zoneOf(HttpServletRequest request) {
    return cookie(request, TIME_ZONE_COOKIE)
      .filter(ZoneId.getAvailableZoneIds()::contains)
      .map(ZoneId::of)
      .orElseGet(() -> of(request).getZone());
  }

  /** Recuerda la elección por un año. */
  static void remember(City city, HttpServletRequest request, HttpServletResponse response) {
    ResponseCookie cookie = ResponseCookie
      .from(CHOSEN_COOKIE, city.getSlug())
      .path("/")
      .maxAge(REMEMBERED_FOR)
      .httpOnly(true)
      .secure(request.isSecure())
      .sameSite("Lax")
      .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }

  /**
   * En la primera visita la página sale con {@link #FALLBACK} porque la zona horaria todavía no se
   * sabe. Estas son las zonas en las que hay que volver a pedirla, separadas por espacios; null si
   * la ciudad ya se sabe, o si repetir el pedido mandaría un formulario otra vez.
   */
  public static String zonesToReload(HttpServletRequest request) {
    boolean firstVisit =
      chosen(request).isEmpty() && WebUtils.getCookie(request, TIME_ZONE_COOKIE) == null;
    return firstVisit && HttpMethod.GET.matches(request.getMethod()) ? ZONES_ELSEWHERE : null;
  }

  private static Optional<City> chosen(HttpServletRequest request) {
    return cookie(request, CHOSEN_COOKIE).flatMap(City::ofSlug);
  }

  private static Optional<City> guessed(HttpServletRequest request) {
    return cookie(request, TIME_ZONE_COOKIE).map(City.perTimeZone()::get);
  }

  private static Optional<String> cookie(HttpServletRequest request, String name) {
    return Optional.ofNullable(WebUtils.getCookie(request, name)).map(Cookie::getValue);
  }
}
