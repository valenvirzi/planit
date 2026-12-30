package com.valhalla.infrastructure.web;

import com.valhalla.domain.exception.UserNotFoundException;
import com.valhalla.domain.notification.NotificationService;
import com.valhalla.domain.place.City;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserService;
import com.valhalla.infrastructure.security.AppUserDetails;
import com.valhalla.presentation.city.VisitorCity;
import com.valhalla.presentation.shared.LoginRedirects;
import com.valhalla.presentation.shared.NavbarModel;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Exposes the signed-in identity to every view: the shared navbar renders an avatar with the
 * first initial of the real name ({@code userInitial}) and needs the full name for its
 * accessible label ({@code userDisplayName}).
 *
 * <p>Defensive by design: the principal is whatever the security layer placed there — an
 * {@link AppUserDetails} after a real form login, a plain Spring {@code User} (or any object
 * with a name) for synthetic MockMvc principals such as {@code SecurityMockMvcRequestPostProcessors.user(...)},
 * and null or an anonymous token when there is no session. Every one of those must render the
 * navbar without throwing or producing an empty avatar.
 *
 * <p>También expone {@code showAdminNav}, la variante del navbar: rol y área resueltos en una
 * sola cuenta, porque el template necesita el negado de esa combinación (usuario = no-admin o
 * no-área-admin) y ese OR no cae limpio repartido entre {@code sec:authorize} y {@code th:if}.
 */
@ControllerAdvice
public class CurrentUserControllerAdvice implements NavbarModel {

  /**
   * Prefijo de ruta → sección del navbar. Ningún prefijo contiene a otro. La vista pública
   * de un plan, dentro de {@code /plans}, no tiene sección: ver {@link #navSection}.
   */
  private static final List<Map.Entry<String, String>> NAV_SECTIONS = List.of(
    Map.entry("/for-you", "for-you"),
    Map.entry("/explore", "explore"),
    Map.entry("/places", "explore"),
    Map.entry("/plans", "plans"),
    Map.entry("/admin/users", "admin-users"),
    Map.entry("/admin/places", "admin-places"),
    Map.entry("/admin/plans", "admin-plans")
  );

  /** Las páginas abiertas sin sesión que muestran una ciudad u otra. */
  private static final Set<String> CITY_PAGES = Set.of("/", "/explore", "/for-you", "/city");

  private final UserService userService;
  private final NotificationService notificationService;

  public CurrentUserControllerAdvice(
    UserService userService,
    NotificationService notificationService
  ) {
    this.userService = userService;
    this.notificationService = notificationService;
  }

  /**
   * Los mismos valores para una página de error. No lleva {@link #currentPath}: esa página no es un
   * lugar al que convenga volver después del login.
   */
  @Override
  public Map<String, Object> of(Authentication authentication, HttpServletRequest request) {
    // LinkedHashMap y no Map.of: sin sesión casi todos los valores son null.
    Map<String, Object> model = new LinkedHashMap<>();
    model.put("userInitial", userInitial(authentication));
    model.put("userDisplayName", userDisplayName(authentication));
    model.put("userAvatarUrl", userAvatarUrl(authentication));
    model.put("unreadNotificationCount", unreadNotificationCount(authentication));
    model.put("userThemePreference", userThemePreference(authentication));
    model.put("showAdminNav", showAdminNav(authentication, request));
    model.put("visitorCity", visitorCity(request));
    return model;
  }

  @ModelAttribute("userInitial")
  public String userInitial(Principal principal) {
    String name = displayNameOf(principal);
    if (name == null) {
      return null;
    }
    return name.substring(0, 1).toUpperCase(Locale.ROOT);
  }

  @ModelAttribute("userDisplayName")
  public String userDisplayName(Principal principal) {
    return displayNameOf(principal);
  }

  /**
   * Avatar URL del usuario con sesion, o null para dejar el fallback de iniciales. La pide el
   * navbar (trigger del modal) y el header del modal, porque el avatar actualizado en el perfil
   * tiene que verse en ambas superficies en el render siguiente — la pagina se rinde por request,
   * asi que el redirect del Guardar Perfil alcanza, sin JS ni cache.
   *
   * <p>Defensiva como el resto del advice: sin sesion o un principal que no reside en la tabla
   * (nombres sinteticos de MockMvc, anonymous) devuelven null y el navbar sigue rindiendo
   * iniciales. La consulta es un lookup indexado por email; el session id real de
   * {@code AppUserDetails} no cambia ni se toca aqui.
   */
  @ModelAttribute("userAvatarUrl")
  public String userAvatarUrl(Principal principal) {
    if (principal == null || principal instanceof AnonymousAuthenticationToken) {
      return null;
    }
    try {
      User user = userService.getByEmail(principal.getName());
      String avatarUrl = user.getAvatarUrl();
      return avatarUrl == null || avatarUrl.isBlank() ? null : avatarUrl.trim();
    } catch (UserNotFoundException syntheticPrincipal) {
      return null;
    }
  }

  /**
   * Cantidad de notificaciones leidas-por-el-usuario para el badge de la campana.
   * Cero en las mismas tres defensas que {@link #userAvatarUrl} (anonimo, principal sintetico o
   * sin sesion), para que el navbar renda sin badge en vez de romper la pagina. La cuenta corre
   * por request, server-rendered: sin JS el badge del render siguiente ya descuenta lo marcado.
   */
  @ModelAttribute("unreadNotificationCount")
  public long unreadNotificationCount(Principal principal) {
    if (principal == null || principal instanceof AnonymousAuthenticationToken) {
      return 0;
    }
    try {
      User user = userService.getByEmail(principal.getName());
      return notificationService.unreadCount(user.getId());
    } catch (UserNotFoundException syntheticPrincipal) {
      return 0;
    }
  }

  /**
   * Preferencia de tema del usuario con sesion, o null para que el script temprano
   * caiga a localStorage/sistema. {@code headContent} la emite como {@code <meta
   * name="theme-preference">} antes de pintar, asi el modo elegido viaja server-side sin flash.
   *
   * <p>Defensiva igual que {@link #userAvatarUrl}: sin sesion, token anonimo o principal sintetico
   * (que no reside en la tabla) devuelven null.
   */
  @ModelAttribute("userThemePreference")
  public String userThemePreference(Principal principal) {
    if (principal == null || principal instanceof AnonymousAuthenticationToken) {
      return null;
    }
    try {
      return userService.getByEmail(principal.getName()).getThemePreference();
    } catch (UserNotFoundException syntheticPrincipal) {
      return null;
    }
  }

  /**
   * Si el navbar debe rendir su variante de admin (marca → /admin/home y link "Users"). Es rol
   * <em>y</em> área: un ADMIN navegando el área de usuario (/explore, /plans, /) ve el navbar de
   * usuario, y la variante admin queda para /admin/**. No es sólo una cuestión estética: el
   * navbar de usuario es el que ofrece las rutas que ese admin está visitando.
   *
   * <p>El logout no entra en esta cuenta y sigue siendo del rol: {@code /auth/logout} está
   * cerrado para ADMIN (cadena 1 de SecurityConfig), así que el botón de un admin apunta a
   * {@code /admin/logout} aunque los links sean los de usuario.
   */
  @ModelAttribute("showAdminNav")
  public boolean showAdminNav(Authentication authentication, HttpServletRequest request) {
    return LoginRedirects.isAdmin(authentication) && isInAdminArea(request);
  }

  /** La ciudad que muestra el selector. */
  @ModelAttribute("visitorCity")
  public City visitorCity(HttpServletRequest request) {
    return VisitorCity.of(request);
  }

  /**
   * Lo que layouts/base.html necesita para adivinar la ciudad en la primera visita; null en las
   * páginas donde no cambia nada, para no pedirlas dos veces.
   */
  @ModelAttribute("cityTimeZones")
  public String cityTimeZones(HttpServletRequest request) {
    return CITY_PAGES.contains(requestPath(request)) ? VisitorCity.zonesToReload(request) : null;
  }

  /**
   * La ruta actual de la request, para que el link "Login" del navbar anónimo la pase como
   * {@code redirect} y tras loguearse la sesión vuelva a la página donde estaba (el vínculo lo
   * honora {@code CustomAuthenticationSuccessHandler}). Null en las páginas de auth/admin: volver
   * allí tras el login no tiene sentido y crearía un salto extra.
   */
  @ModelAttribute("currentPath")
  public String currentPath(HttpServletRequest request) {
    return visiblePath(request);
  }

  /**
   * La sección del navbar a la que pertenece la página, para marcar su link con
   * {@code aria-current="page"}. No sale de {@link #currentPath}: ese es null en {@code /admin/**}
   * (existe para el redirect del login) y la variante admin también marca su sección. Se compara
   * por segmento entero, como {@link #isInAdminArea}: {@code /plans/12} cae en "plans", pero
   * {@code /for-you} no, y {@code /plansx} tampoco. El detalle de un lugar ({@code /places/{id}})
   * se abre desde el catálogo, así que cuenta como "explore". La vista compartida de un plan
   * ({@code /plans/{id}/public}) no marca ninguna: se llega desde un link o un chat, y puede ser un
   * plan privado que pide acceso. Null fuera de las secciones del nav.
   */
  @ModelAttribute("navSection")
  public String navSection(HttpServletRequest request) {
    String path = requestPath(request);
    if (path.startsWith("/plans/") && path.endsWith("/public")) {
      return null;
    }
    for (Map.Entry<String, String> section : NAV_SECTIONS) {
      String prefix = section.getKey();
      if (path.equals(prefix) || path.startsWith(prefix + "/")) {
        return section.getValue();
      }
    }
    return null;
  }

  /**
   * La ruta con su query string, para que los forms de Guardados vuelvan a la misma pantalla
   * con los filtros del feed intactos (el feed lleva {@code q}/{@code category}/{@code when}/
   * {@code sort} en la URL). Mismas exclusiones que {@link #currentPath}: las paginas de auth y
   * admin no ofrecen Guardados.
   */
  @ModelAttribute("currentUrl")
  public String currentUrl(HttpServletRequest request) {
    String path = visiblePath(request);
    if (path == null) {
      return null;
    }
    return withQuery(path, request);
  }

  /**
   * A donde vuelve el POST del toggle de tema: la pagina actual con su query string,
   * admin incluido. {@link #currentUrl} no sirve para esto: devuelve null en {@code /admin/**} porque
   * existe para el redirect del login, y un admin que cambia de tema no puede perder el area donde
   * estaba trabajando.
   */
  @ModelAttribute("themeRedirectUrl")
  public String themeRedirectUrl(HttpServletRequest request) {
    return withQuery(requestPath(request), request);
  }

  /** Path de la request sin context path, o null donde el navbar no tiene que hablar. */
  private static String visiblePath(HttpServletRequest request) {
    String path = requestPath(request);
    if ("/auth".equals(path) || path.startsWith("/auth/") || isInAdminArea(request)) {
      return null;
    }
    return path;
  }

  /**
   * La ruta pedida, sin el context path, preguntando por el segmento entero: {@code /admin} o
   * {@code /admin/...}. Un prefijo suelto alcanzaría a un hipotético {@code /administrator}.
   */
  private static boolean isInAdminArea(HttpServletRequest request) {
    String path = requestPath(request);
    return "/admin".equals(path) || path.startsWith("/admin/");
  }

  /** Path de la request sin context path, sin exclusiones. */
  private static String requestPath(HttpServletRequest request) {
    return request.getRequestURI().substring(request.getContextPath().length());
  }

  /** El path con su query string, o el path solo cuando la request no trae query. */
  private static String withQuery(String path, HttpServletRequest request) {
    String query = request.getQueryString();
    return query == null || query.isBlank() ? path : path + "?" + query;
  }

  /**
   * Human-readable identity, or null when there is no session to speak for. Prefers the real
   * name carried by {@link AppUserDetails}; anything else falls back to the login name.
   *
   * <p>El principal de una request real es el {@link Authentication}, no la identidad de adentro:
   * {@code request.getUserPrincipal()} devuelve el token que Spring Security guardó en el contexto.
   * Por eso el token se desenvuelve antes de mirarlo: sin ese paso {@link AppUserDetails} nunca se
   * ve, la rama del nombre real queda muerta y el navbar termina mostrando el email de login.
   */
  private static String displayNameOf(Principal principal) {
    if (principal == null || principal instanceof AnonymousAuthenticationToken) {
      return null;
    }
    Object identity = principal instanceof Authentication auth ? auth.getPrincipal() : principal;
    if (identity instanceof AppUserDetails appUser) {
      String first = trimToNull(appUser.getFirstName());
      if (first != null) {
        String last = trimToNull(appUser.getLastName());
        return last == null ? first : first + " " + last;
      }
    }
    return trimToNull(principal.getName());
  }

  private static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
