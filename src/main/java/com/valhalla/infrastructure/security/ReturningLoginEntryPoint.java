package com.valhalla.infrastructure.security;

import com.valhalla.presentation.shared.LoginRedirects;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;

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
   * La página desde la que se mandó un form, según el navegador, o null si no la dijo, si es de otro
   * sitio o si no es una ruta interna segura.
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
    return LoginRedirects.isSafeInternalPath(page) ? page : null;
  }
}
