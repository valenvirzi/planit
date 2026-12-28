package com.valhalla.infrastructure.security;

import com.valhalla.config.DevelopmentMode;
import com.valhalla.language.Texts;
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
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.ModelAndView;

/**
 * Frena a quien prueba contraseñas o crea cuentas en serie. Cuenta por dirección y por
 * form, y no por cuenta: bloquear una cuenta le daría a cualquiera la forma de dejar afuera a otro.
 *
 * <p>En desarrollo está apagado: las pruebas E2E entran cientos de veces desde la misma máquina.
 */
@Component
public class SignInLimitFilter extends OncePerRequestFilter {

  static final int LIMIT = 20;
  static final Duration WINDOW = Duration.ofMinutes(10);

  /**
   * Los mismos patrones con que Spring reconoce estas rutas, y no el texto de la dirección:
   * {@code /auth/validate%2Dlogin} también llega al login.
   */
  private static final List<PathPatternRequestMatcher> FORMS = List.of(
    form("/auth/validate-login"),
    form("/admin/validate-login"),
    form("/auth/register"),
    form("/auth/recover")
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
    if (!enabled || isAllowed(request)) {
      chain.doFilter(request, response);
      return;
    }
    response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(WINDOW.toSeconds()));
    this.pages.render(request, response, () -> tooMany(request));
  }

  private boolean isAllowed(HttpServletRequest request) {
    return FORMS
      .stream()
      .filter(form -> form.matches(request))
      .findFirst()
      .map(form -> attempts.allows(FORMS.indexOf(form) + " " + visitorOf(request)))
      .orElse(true);
  }

  private static PathPatternRequestMatcher form(String path) {
    return PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, path);
  }

  private ModelAndView tooMany(HttpServletRequest request) {
    Map<String, Object> model = new HashMap<>(
      this.navbarModel.getObject()
        .of(SecurityContextHolder.getContext().getAuthentication(), request)
    );
    model.put("errorTitle", Texts.get("error.rate-limit.title"));
    model.put("error", Texts.get("error.rate-limit.message"));
    return new ModelAndView("pages/error", model, HttpStatus.TOO_MANY_REQUESTS);
  }

  /**
   * La dirección que anotó el proxy de adelante: la última de {@code X-Forwarded-For}. Las anteriores
   * las escribe quien manda el pedido, y {@code getRemoteAddr()} devuelve la primera
   * (ForwardedHeaderFilter), así que alcanzaría con cambiarla para no llegar nunca al límite. Ese
   * filtro también esconde el encabezado: se lee del pedido original. Puede venir repetido, y vale el
   * último: el proxy agrega su línea después de las que ya traía el pedido.
   */
  private static String visitorOf(HttpServletRequest request) {
    ServletRequest original = request;
    while (original instanceof ServletRequestWrapper wrapper) {
      original = wrapper.getRequest();
    }
    String forwarded = "";
    Enumeration<String> lines = ((HttpServletRequest) original).getHeaders("X-Forwarded-For");
    while (lines.hasMoreElements()) {
      forwarded = lines.nextElement();
    }
    String visitor = forwarded.substring(forwarded.lastIndexOf(',') + 1).trim();
    return visitor.isEmpty() ? original.getRemoteAddr() : visitor;
  }
}
