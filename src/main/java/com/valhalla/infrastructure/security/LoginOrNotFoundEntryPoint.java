package com.valhalla.infrastructure.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.ViewResolver;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;
import org.springframework.web.util.ServletRequestPathUtils;

/**
 * Qué recibe quien pide sin sesión algo que no es público. Si la ruta existe, el login de siempre;
 * si no la atiende ningún controller, la misma página 404 que ve quien tiene sesión: iniciarla no
 * haría aparecer la página. Cuando lo que se abrió es una página, el login vuelve a ella.
 *
 * <p>Corre cuando la autorización ya rechazó el pedido, así que no abre nada: lo peor que puede
 * hacer una duda mal resuelta es responder 404 en vez del login. Ante la duda, va al login.
 */
@Component
public class LoginOrNotFoundEntryPoint implements AuthenticationEntryPoint {

  private static final String API_PATH = "/api/";
  private static final String LOGIN_PAGE = "/auth/login";

  /** Qué hay en una ruta para el pedido que llegó. */
  private enum Route {
    MISSING,
    /** Existe, pero no contesta esto: otro método, un parámetro que falta. */
    REFUSES,
    SERVES,
  }

  private final AuthenticationEntryPoint login = new LoginUrlAuthenticationEntryPoint(LOGIN_PAGE);
  private final AuthenticationEntryPoint loginAndReturn = new ReturningLoginEntryPoint(LOGIN_PAGE);
  private final RequestCache requestCache = new HttpSessionRequestCache();
  private final DefaultParameterNameDiscoverer parameterNames =
    new DefaultParameterNameDiscoverer();

  // Se piden recién con el primer pedido: la cadena de seguridad se arma antes que Spring MVC.
  private final ObjectProvider<HandlerMapping> handlerMappings;
  private final ObjectProvider<HandlerExceptionResolver> exceptionResolver;
  private final ObjectProvider<ViewResolver> viewResolver;
  private final ApplicationContext applicationContext;

  public LoginOrNotFoundEntryPoint(
    ApplicationContext applicationContext,
    ObjectProvider<HandlerMapping> handlerMappings,
    @Qualifier("handlerExceptionResolver") ObjectProvider<
      HandlerExceptionResolver
    > exceptionResolver,
    @Qualifier("viewResolver") ObjectProvider<ViewResolver> viewResolver
  ) {
    this.applicationContext = applicationContext;
    this.handlerMappings = handlerMappings;
    this.exceptionResolver = exceptionResolver;
    this.viewResolver = viewResolver;
  }

  @Override
  public void commence(
    HttpServletRequest request,
    HttpServletResponse response,
    AuthenticationException exception
  ) throws IOException, ServletException {
    // El cliente de la API reconoce la sesión vencida por el redirect: ese contrato no cambia.
    Route route = pathOf(request).startsWith(API_PATH) ? Route.REFUSES : routeFor(request);
    if (route == Route.SERVES) {
      this.loginAndReturn.commence(request, response, exception);
      return;
    }
    if (route == Route.REFUSES) {
      this.login.commence(request, response, exception);
      return;
    }
    // Spring ya lo guardó para volver después del login, y no hay página a la que volver.
    this.requestCache.removeRequest(request, response);
    renderNotFound(request, response);
  }

  private Route routeFor(HttpServletRequest request) {
    ServletRequestPathUtils.parseAndCache(request);
    return this.handlerMappings.orderedStream()
      .map(mapping -> routeIn(mapping, request))
      .filter(route -> route != Route.MISSING)
      .findFirst()
      .orElse(Route.MISSING);
  }

  private Route routeIn(HandlerMapping mapping, HttpServletRequest request) {
    HandlerExecutionChain chain;
    try {
      chain = mapping.getHandler(request);
    } catch (Exception ex) {
      return Route.REFUSES;
    }
    if (chain == null || chain.getHandler() instanceof ResourceHttpRequestHandler) {
      return Route.MISSING;
    }
    boolean served =
      !(chain.getHandler() instanceof HandlerMethod method) || acceptsPathIds(method, request);
    return served ? Route.SERVES : Route.MISSING;
  }

  /** Un link cortado al copiarlo cae en la ruta correcta con un id que no es un UUID. */
  private boolean acceptsPathIds(HandlerMethod method, HttpServletRequest request) {
    Object variables = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
    if (!(variables instanceof Map<?, ?> values)) {
      return true;
    }
    for (MethodParameter parameter : method.getMethodParameters()) {
      PathVariable annotation = parameter.getParameterAnnotation(PathVariable.class);
      if (annotation == null || !UUID.class.equals(parameter.getParameterType())) {
        continue;
      }
      parameter.initParameterNameDiscovery(this.parameterNames);
      String name = StringUtils.hasText(annotation.value())
        ? annotation.value()
        : parameter.getParameterName();
      if (values.get(name) instanceof String value && !isUuid(value)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isUuid(String value) {
    try {
      UUID.fromString(value);
      return true;
    } catch (IllegalArgumentException ex) {
      return false;
    }
  }

  /**
   * El texto y el status los decide GlobalExceptionHandler, como en cualquier otro 404. Acá todavía
   * no corrió el DispatcherServlet, así que hay que darle a la vista lo que él y el filtro de
   * sesión anónima le habrían dado.
   */
  private void renderNotFound(HttpServletRequest request, HttpServletResponse response)
    throws ServletException {
    SecurityContext previousContext = SecurityContextHolder.getContext();
    SecurityContext guest = SecurityContextHolder.createEmptyContext();
    guest.setAuthentication(
      new AnonymousAuthenticationToken(
        "notFound",
        "anonymousUser",
        AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")
      )
    );
    ServletRequestAttributes attributes = new ServletRequestAttributes(request, response);
    request.setAttribute(
      DispatcherServlet.WEB_APPLICATION_CONTEXT_ATTRIBUTE,
      this.applicationContext
    );
    SecurityContextHolder.setContext(guest);
    RequestContextHolder.setRequestAttributes(attributes);
    try {
      ModelAndView page =
        this.exceptionResolver.getObject()
          .resolveException(
            request,
            response,
            null,
            new NoHandlerFoundException(request.getMethod(), pathOf(request), new HttpHeaders())
          );
      View view =
        this.viewResolver.getObject().resolveViewName(page.getViewName(), request.getLocale());
      response.setStatus(page.getStatus().value());
      view.render(page.getModel(), request, response);
    } catch (Exception ex) {
      throw new ServletException("No se pudo mostrar la página de error", ex);
    } finally {
      attributes.requestCompleted();
      RequestContextHolder.resetRequestAttributes();
      SecurityContextHolder.setContext(previousContext);
    }
  }

  private static String pathOf(HttpServletRequest request) {
    return request.getRequestURI().substring(request.getContextPath().length());
  }
}
