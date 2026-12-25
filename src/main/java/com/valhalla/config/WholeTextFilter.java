package com.valhalla.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Los estáticos de texto se mandan siempre enteros, aunque pidan un tramo con {@code Range}. El
 * servidor los comprime al salir ({@code WEB-INF/jetty-ee10-web.xml}) y Spring cuenta el tramo
 * sobre el archivo sin comprimir: juntos dan un pedazo que no encaja en ninguna de las dos copias.
 * Ignorar {@code Range} es una respuesta válida, y las imágenes lo siguen aceptando.
 */
public class WholeTextFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(
    HttpServletRequest request,
    HttpServletResponse response,
    FilterChain chain
  ) throws ServletException, IOException {
    chain.doFilter(new WithoutRange(request), response);
  }

  private static final class WithoutRange extends HttpServletRequestWrapper {

    WithoutRange(HttpServletRequest request) {
      super(request);
    }

    /** El único acceso que usa el handler de estáticos de Spring para decidir si hay un tramo. */
    @Override
    public String getHeader(String name) {
      return HttpHeaders.RANGE.equalsIgnoreCase(name) ? null : super.getHeader(name);
    }
  }
}
