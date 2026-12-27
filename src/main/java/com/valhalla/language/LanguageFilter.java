package com.valhalla.language;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Deja puesto el idioma antes de los filtros de seguridad: ellos también contestan con páginas y
 * textos, y Spring MVC recién lo pone cuando el pedido llega a un controller.
 */
public class LanguageFilter extends OncePerRequestFilter {

  private final VisitorLanguage visitorLanguage = new VisitorLanguage();

  @Override
  protected void doFilterInternal(
    HttpServletRequest request,
    HttpServletResponse response,
    FilterChain chain
  ) throws ServletException, IOException {
    LocaleContextHolder.setLocale(this.visitorLanguage.resolveLocale(request));
    try {
      chain.doFilter(request, response);
    } finally {
      LocaleContextHolder.resetLocaleContext();
    }
  }
}
