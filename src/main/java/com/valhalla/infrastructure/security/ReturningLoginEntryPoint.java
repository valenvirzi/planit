package com.valhalla.infrastructure.security;

import com.valhalla.presentation.shared.LoginRedirects;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
    return opensAPage(request)
      ? LoginRedirects.withDestination(getLoginFormUrl(), pageOf(request))
      : getLoginFormUrl();
  }

  /**
   * El navegador dice en {@code Sec-Fetch-Mode} si está navegando, pero solo por HTTPS o en
   * localhost. Sin ese dato alcanza con {@code Accept}: al abrir una página pide XHTML, y los fetch
   * de la app (lib/api.js), a lo sumo HTML.
   */
  private static boolean opensAPage(HttpServletRequest request) {
    if (!HttpMethod.GET.matches(request.getMethod())) {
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
    String path = request.getRequestURI().substring(request.getContextPath().length());
    String query = request.getQueryString();
    return query == null ? path : path + "?" + query;
  }
}
