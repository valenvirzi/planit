package com.valhalla.infrastructure.security;

import com.valhalla.presentation.shared.LoginRedirects;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.support.WebApplicationContextUtils;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.pattern.PathPattern;

/**
 * Manda al login con la página pedida en {@code redirect}, el mismo parámetro que arman los links de
 * "Iniciar sesión": de ahí en más lo llevan el form, el reintento y el registro.
 *
 * <p>Solo lo lleva quien estaba abriendo una página. Un POST no se puede repetir después de entrar,
 * y lo que pidió un script no es un lugar al que volver.
 */
public class ReturningLoginEntryPoint extends LoginUrlAuthenticationEntryPoint {

  private static final String API_PATH = "/api/";
  private static final String FETCH_MODE = "Sec-Fetch-Mode";
  private static final String NAVIGATION = "navigate";
  private static final String PAGE_TYPE = "application/xhtml+xml";

  public ReturningLoginEntryPoint(String loginPage) {
    super(loginPage);
  }

  @Override
  protected String determineUrlToUseForThisRequest(
    HttpServletRequest request,
    HttpServletResponse response,
    AuthenticationException exception
  ) {
    return HttpMethod.GET.matches(request.getMethod()) && navigates(request)
      ? LoginRedirects.withDestination(getLoginFormUrl(), pageOf(request))
      : getLoginFormUrl();
  }

  /**
   * Si lo que se pidió es una página, al abrirla o al mandar un form, y no un dato para un script. El
   * navegador dice en {@code Sec-Fetch-Mode} si está navegando, pero solo por HTTPS o en
   * localhost. Sin ese dato alcanza con {@code Accept}: al abrir una página pide XHTML, y los fetch
   * de la app (lib/api.js), a lo sumo HTML.
   */
  static boolean navigates(HttpServletRequest request) {
    if (pathOf(request).startsWith(API_PATH)) {
      return false;
    }
    String mode = request.getHeader(FETCH_MODE);
    if (mode != null) {
      return NAVIGATION.equals(mode);
    }
    String accept = request.getHeader(HttpHeaders.ACCEPT);
    return accept != null && accept.contains(PAGE_TYPE);
  }

  /** La ruta pedida, con su query string y sin el context path. */
  static String pageOf(HttpServletRequest request) {
    String path = pathOf(request);
    String query = request.getQueryString();
    return query == null ? path : path + "?" + query;
  }

  static String pathOf(HttpServletRequest request) {
    return request.getRequestURI().substring(request.getContextPath().length());
  }

  /**
   * La página desde la que se mandó un form, según el navegador, o null si no se la puede volver a
   * abrir: no la dijo, es de otro sitio, no es una ruta interna segura, o es la dirección de un form
   * que volvió con errores y no abre sola.
   */
  static String pageBefore(HttpServletRequest request) {
    String referer = request.getHeader(HttpHeaders.REFERER);
    URI uri;
    try {
      uri = URI.create(referer == null ? "" : referer);
    } catch (IllegalArgumentException ex) {
      return null;
    }
    String path = uri.getRawPath();
    if (
      !request.getServerName().equalsIgnoreCase(uri.getHost()) ||
      !path.startsWith(request.getContextPath())
    ) {
      return null;
    }
    path = path.substring(request.getContextPath().length());
    String page = uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
    boolean opens =
      LoginRedirects.isSafeInternalPath(page) && answersToGet(request, path).orElse(false);
    return opens ? page : null;
  }

  /** Si en la dirección pedida hay un controller, pero solo para recibir forms: con GET no abre. */
  static boolean onlyTakesForms(HttpServletRequest request) {
    return !answersToGet(request, pathOf(request)).orElse(true);
  }

  /**
   * Si la ruta se abre con GET, o vacío si no la atiende ningún controller. Decide el patrón más
   * específico: {@code /plans/join} solo recibe forms aunque también entre en {@code /plans/{id}}.
   *
   * <p>Las rutas se buscan recién con cada pedido: la cadena de seguridad se arma antes que Spring MVC.
   */
  private static Optional<Boolean> answersToGet(HttpServletRequest request, String path) {
    PathContainer parsed = PathContainer.parsePath(path);
    Map<PathPattern, Boolean> matching = new TreeMap<>();
    WebApplicationContextUtils
      .findWebApplicationContext(request.getServletContext())
      .getBeanProvider(RequestMappingHandlerMapping.class)
      .stream()
      .flatMap(mapping -> mapping.getHandlerMethods().keySet().stream())
      .filter(route -> route.getPathPatternsCondition() != null)
      .forEach(route -> {
        for (PathPattern pattern : route.getPathPatternsCondition().getPatterns()) {
          if (pattern.matches(parsed)) {
            matching.merge(pattern, answersGet(route), Boolean::logicalOr);
          }
        }
      });
    return matching.values().stream().findFirst();
  }

  private static boolean answersGet(RequestMappingInfo route) {
    var methods = route.getMethodsCondition().getMethods();
    return methods.isEmpty() || methods.contains(RequestMethod.GET);
  }
}
