package com.valhalla.infrastructure.security;

import com.valhalla.language.Languages;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationContext;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.ViewResolver;

/**
 * Dibuja una página de PlanIt para un pedido que un filtro de seguridad contesta antes de que llegue
 * a un controller. Le da a la vista lo que el DispatcherServlet y el filtro de sesión anónima le
 * habrían dado.
 */
@Component
public class SecurityPages {

  private final ApplicationContext applicationContext;

  // Se pide recién con el primer pedido: la cadena de seguridad se arma antes que Spring MVC.
  private final ObjectProvider<ViewResolver> viewResolver;
  private final ObjectProvider<LocaleResolver> localeResolver;

  public SecurityPages(
    ApplicationContext applicationContext,
    @Qualifier("viewResolver") ObjectProvider<ViewResolver> viewResolver,
    ObjectProvider<LocaleResolver> localeResolver
  ) {
    this.applicationContext = applicationContext;
    this.viewResolver = viewResolver;
    this.localeResolver = localeResolver;
  }

  /** @param page la página a mostrar, con su status; se arma con el contexto ya puesto */
  public void render(
    HttpServletRequest request,
    HttpServletResponse response,
    Supplier<ModelAndView> page
  ) throws ServletException {
    SecurityContext previousContext = SecurityContextHolder.getContext();
    ServletRequestAttributes attributes = new ServletRequestAttributes(request, response);
    request.setAttribute(
      DispatcherServlet.WEB_APPLICATION_CONTEXT_ATTRIBUTE,
      this.applicationContext
    );
    request.setAttribute(
      DispatcherServlet.LOCALE_RESOLVER_ATTRIBUTE,
      this.localeResolver.getObject()
    );
    if (previousContext.getAuthentication() == null) {
      SecurityContextHolder.setContext(guest());
    }
    RequestContextHolder.setRequestAttributes(attributes);
    try {
      ModelAndView shown = page.get();
      View view =
        this.viewResolver.getObject().resolveViewName(shown.getViewName(), Languages.current());
      response.setStatus(shown.getStatus().value());
      view.render(shown.getModel(), request, response);
    } catch (Exception ex) {
      throw new ServletException("No se pudo mostrar la página", ex);
    } finally {
      attributes.requestCompleted();
      RequestContextHolder.resetRequestAttributes();
      SecurityContextHolder.setContext(previousContext);
    }
  }

  private static SecurityContext guest() {
    SecurityContext guest = SecurityContextHolder.createEmptyContext();
    guest.setAuthentication(
      new AnonymousAuthenticationToken(
        "securityPages",
        "anonymousUser",
        AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")
      )
    );
    return guest;
  }
}
