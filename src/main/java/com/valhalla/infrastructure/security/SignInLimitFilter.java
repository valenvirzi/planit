package com.valhalla.infrastructure.security;

import com.valhalla.config.DevelopmentMode;
import com.valhalla.presentation.shared.NavbarModel;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletRequestWrapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.ModelAndView;

/**
 * [AUT] AC-25: frena a quien prueba contraseñas o crea cuentas en serie. Cuenta por dirección y por
 * form, y no por cuenta: bloquear una cuenta le daría a cualquiera la forma de dejar afuera a otro.
 *
 * <p>En desarrollo está apagado: las pruebas E2E entran cientos de veces desde la misma máquina.
 */
@Component
public class SignInLimitFilter extends OncePerRequestFilter {

  static final int LIMIT = 20;
  static final Duration WINDOW = Duration.ofMinutes(10);

  private static final Set<String> FORMS = Set.of(
    "/auth/validate-login",
    "/admin/validate-login",
    "/auth/register",
    "/auth/recover"
  );

  private final SecurityPages pages;
  private final ObjectProvider<NavbarModel> navbarModel;
  private final AttemptWindow attempts;
  private final boolean enabled;

  public SignInLimitFilter(
    SecurityPages pages,
    ObjectProvider<NavbarModel> navbarModel,
    Clock clock,
    Environment environment
  ) {
    this.pages = pages;
    this.navbarModel = navbarModel;
    this.attempts = new AttemptWindow(LIMIT, WINDOW, clock);
    this.enabled = !DevelopmentMode.isOn(environment);
  }

  @Override
  protected void doFilterInternal(
    HttpServletRequest request,
    HttpServletResponse response,
    FilterChain chain
  ) throws ServletException, IOException {
    String form = ReturningLoginEntryPoint.pathOf(request);
    if (
      !enabled ||
      !HttpMethod.POST.matches(request.getMethod()) ||
      !FORMS.contains(form) ||
      attempts.allows(form + ' ' + visitorOf(request))
    ) {
      chain.doFilter(request, response);
      return;
    }
    response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(WINDOW.toSeconds()));
    this.pages.render(request, response, () -> tooMany(request));
  }

  private ModelAndView tooMany(HttpServletRequest request) {
    Map<String, Object> model = new HashMap<>(
      this.navbarModel.getObject()
        .of(SecurityContextHolder.getContext().getAuthentication(), request)
    );
    model.put("errorTitle", "Demasiados intentos");
    model.put("error", "Esperá unos minutos y probá de nuevo.");
    return new ModelAndView("pages/error", model, HttpStatus.TOO_MANY_REQUESTS);
  }

  /**
   * La dirección que anotó el proxy de adelante: la última de {@code X-Forwarded-For}. Las anteriores
   * las escribe quien manda el pedido, y {@code getRemoteAddr()} devuelve la primera
   * (ForwardedHeaderFilter), así que alcanzaría con cambiarla para no llegar nunca al límite. Ese
   * filtro también esconde el encabezado: se lee del pedido original.
   */
  private static String visitorOf(HttpServletRequest request) {
    ServletRequest original = request;
    while (original instanceof ServletRequestWrapper wrapper) {
      original = wrapper.getRequest();
    }
    String forwarded = ((HttpServletRequest) original).getHeader("X-Forwarded-For");
    return forwarded == null
      ? original.getRemoteAddr()
      : forwarded.substring(forwarded.lastIndexOf(',') + 1).trim();
  }
}
