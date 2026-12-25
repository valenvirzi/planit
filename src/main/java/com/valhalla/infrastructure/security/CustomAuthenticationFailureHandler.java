package com.valhalla.infrastructure.security;

import com.valhalla.presentation.shared.LoginRedirects;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

/**
 * Vuelve a la página de login con el error, conservando el {@code redirect} de origen: si alguien
 * estaba parado en el plan público (o en cualquier otra página) e ingresa mal la contraseña, el
 * reintento tiene que volver a ese mismo plan, no perderse en la landing.
 *
 * <p>La URL de fallo se arma a mano en vez de usar el {@code failureUrl} fijo de la config, porque
 * ese destino estático se llevaría el parámetro. Cada página de login tiene el suyo.
 */
public class CustomAuthenticationFailureHandler implements AuthenticationFailureHandler {

  private final String errorUrl;

  public CustomAuthenticationFailureHandler(String loginPage) {
    this.errorUrl = loginPage + "?error=true";
  }

  @Override
  public void onAuthenticationFailure(
    HttpServletRequest request,
    HttpServletResponse response,
    AuthenticationException exception
  ) throws IOException, ServletException {
    String target = LoginRedirects.withDestination(
      this.errorUrl,
      request.getParameter(LoginRedirects.DESTINATION_PARAM)
    );
    response.sendRedirect(request.getContextPath() + target);
  }
}
