package com.valhalla.presentation.shared;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

/**
 * A dónde va alguien que ya tiene sesión.
 *
 * <p>Las dos páginas de login la usan para no mostrarle un formulario a quien ya está adentro, y el
 * handler de login exitoso la usa para el mismo destino. La regla estaba escrita una vez por página
 * en vez de una vez por lugar, así que un cambio de home tenía que acordarse de los tres.
 *
 * <p>Sin proxy de scope y sin estado: son dos preguntas sobre el principal de la request.
 */
public final class LoginRedirects {

  /**
   * El parámetro que lleva la página de vuelta por login y registro. Lo arman los links de la app y,
   * al abrir sin sesión una página protegida, {@code ReturningLoginEntryPoint}.
   */
  public static final String DESTINATION_PARAM = "redirect";

  private static final String ADMIN_LANDING = "/admin/home";

  /**
   * La home del sitio, tal como la arma el navbar en la landing: {@code currentPath} es "/"
   * cuando el link de login nace en {@code /}.
   */
  private static final String HOME_PATH = "/";
  /**
   * [PPV] Destino de un usuario sin rol admin: el feed "Para vos" es el home del usuario, se loguea
   * y lo primero que ve son los planes que armaron otros, tipo muro. Desde ahi se usa, edita o crea
   * uno nuevo. La ruta es visible con y sin sesion, pero el landing post-login la resuelve ya
   * autenticada.
   *
   * <p>Es publico porque los tests de aterrizaje (unitarios y E2E) afirman contra esta constante
   * en vez de contra un literal: cuando el landing cambie las pruebas lo siguen sin editarse.
   */
  public static final String USER_LANDING = "/for-you";

  private LoginRedirects() {}

  /**
   * Si la request ya trae una sesión. El filtro de Spring Security devuelve null desde
   * {@code getUserPrincipal()} cuando el principal es anónimo, así que null es exactamente "no hay
   * nadie adentro" y alcanza con esto. Si alguna vez esa respuesta fuera un
   * {@code AnonymousAuthenticationToken} en vez de null, esta es la línea que hay que endurecer.
   *
   * @param authentication el principal de la request, o null si no hay sesión
   * @return true solo con una sesión real
   */
  public static boolean isSignedIn(Authentication authentication) {
    return authentication != null;
  }

  /**
   * El mismo destino que devuelve un login exitoso, para que la página de login no difiera de lo
   * que pasa después de loguearse.
   *
   * @param authentication un principal ya autenticado
   * @return {@code /admin/home} para un ADMIN, el feed "Para vos" (/for-you) para el resto
   */
  public static String landingFor(Authentication authentication) {
    return isAdmin(authentication) ? ADMIN_LANDING : USER_LANDING;
  }

  /**
   * El destino que sigue un login exitoso: la ruta de vuelta pedida si es interna y no es la home
   * del sitio, si no la landing común. {@code redirect=/} (lo que arma el navbar en la landing)
   * significa "empecé en el home", no "vuelvo al home": seguirlo dejaría a un USER en {@code /}
   * en vez del feed "Para vos". Los redirects profundos ({@code /plans/{id}/public},
   * {@code /explore}, {@code /for-you}, ...) se conservan tal cual.
   *
   * <p>Tampoco se sigue una ruta que a esa persona la devolvería a su home: las de {@code /auth} y
   * el login de admin para cualquiera, y todo {@code /admin} para quien no es ADMIN.
   *
   * @param requested el valor del parámetro redirect, tal como llegó (o null si no venía)
   * @param authentication un principal ya autenticado
   * @return la ruta pedida si hay que seguirla, si no {@code landingFor(authentication)}
   */
  public static String afterLogin(String requested, Authentication authentication) {
    if (
      isSafeInternalPath(requested) &&
      !HOME_PATH.equals(requested) &&
      canStay(requested, authentication)
    ) {
      return requested;
    }
    return landingFor(authentication);
  }

  /**
   * El nombre de vista que redirige a una ruta. Las llaves van escapadas: en una vista "redirect:"
   * Spring las leería como variables.
   */
  public static String viewOf(String path) {
    return "redirect:" + path.replace("{", "%7B").replace("}", "%7D");
  }

  private static boolean canStay(String requested, Authentication authentication) {
    String path = requested.split("[?#]", 2)[0];
    if (isUnder("/auth", path) || isUnder("/admin/login", path)) {
      return false;
    }
    return !isUnder("/admin", path) || isAdmin(authentication);
  }

  private static boolean isUnder(String area, String path) {
    return path.equals(area) || path.startsWith(area + "/");
  }

  /**
   * Una página de login con la vuelta agregada, o la misma URL si el destino no es seguro.
   *
   * @param loginUrl la página de login, con o sin query string
   * @param destination la ruta de vuelta, tal como llegó
   */
  public static String withDestination(String loginUrl, String destination) {
    if (!isSafeInternalPath(destination)) {
      return loginUrl;
    }
    String separator = loginUrl.contains("?") ? "&" : "?";
    return (
      loginUrl +
      separator +
      DESTINATION_PARAM +
      "=" +
      URLEncoder.encode(destination, StandardCharsets.UTF_8)
    );
  }

  /**
   * Si la principal es de rol ADMIN. La regla única que comparten el destino de login y el
   * navbar: acepta {@code ROLE_ADMIN} (como arma Spring Security los roles) y {@code ADMIN} crudo.
   *
   * @param authentication un principal, o null si no hay sesión
   * @return true sólo si las autoridades dicen ADMIN
   */
  public static boolean isAdmin(Authentication authentication) {
    if (authentication == null) {
      return false;
    }
    return authentication
      .getAuthorities()
      .stream()
      .map(GrantedAuthority::getAuthority)
      .anyMatch(role -> "ROLE_ADMIN".equals(role) || "ADMIN".equals(role));
  }

  /**
   * Si una URL de retorno es una ruta interna segura. El {@code redirect} viaja en la URL, así que
   * lo controla cualquiera: solo se aceptan rutas relativas que empiezan con {@code /} y no con
   * {@code //} (protocol-relative), sin {@code ://}, backslashes ni caracteres de control (CR/LF
   * incluidos). Sin este corte, un POST con {@code redirect=https://otro-sitio} desviaría el login
   * a un origen externo (open redirect).
   *
   * <p>La comparten los handlers de login exitoso y fallido y las páginas de login y registro:
   * todos reenvían el mismo parámetro.
   *
   * @param value la ruta candidata, tal como llegó en el parámetro
   * @return true solo para una ruta interna de la app
   */
  public static boolean isSafeInternalPath(String value) {
    if (value == null || value.isBlank() || !value.startsWith("/") || value.startsWith("//")) {
      return false;
    }
    return (
      !value.contains("://") &&
      !value.contains("\\") &&
      value.chars().noneMatch(Character::isISOControl)
    );
  }
}
