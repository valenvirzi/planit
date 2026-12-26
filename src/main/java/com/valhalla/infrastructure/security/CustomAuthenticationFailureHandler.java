package com.valhalla.infrastructure.security;

import com.valhalla.presentation.shared.DeactivatedAccount;
import com.valhalla.presentation.shared.LoginEmail;
import com.valhalla.presentation.shared.LoginRedirects;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

/**
 * Vuelve a la página de login con el error, conservando el {@code redirect} de origen: si alguien
 * estaba parado en el plan público (o en cualquier otra página) e ingresa mal la contraseña, el
 * reintento tiene que volver a ese mismo plan, no perderse en la landing.
 *
 * <p>La URL de fallo se arma a mano en vez de usar el {@code failureUrl} fijo de la config, porque
 * ese destino estático se llevaría el parámetro. Cada página de login tiene el suyo.
 *
 * <p>El correo escrito vuelve al form ({@link LoginEmail}), exista o no la cuenta: la respuesta es la
 * misma en los dos casos. Solo quien puso la contraseña correcta de una cuenta desactivada se entera
 * de que lo está ({@link DeactivatedAccount}).
 */
public class CustomAuthenticationFailureHandler implements AuthenticationFailureHandler {

  private final String loginPage;
  private final String emailParameter;

  /**
   * @param loginPage la página de login a la que se vuelve
   * @param emailParameter el parámetro del form que trae el correo
   */
  public CustomAuthenticationFailureHandler(String loginPage, String emailParameter) {
    this.loginPage = loginPage;
    this.emailParameter = emailParameter;
  }

  @Override
  public void onAuthenticationFailure(
    HttpServletRequest request,
    HttpServletResponse response,
    AuthenticationException exception
  ) throws IOException, ServletException {
    LoginEmail.remember(request, request.getParameter(this.emailParameter));
    boolean deactivated = exception instanceof DisabledException;
    if (deactivated) {
      DeactivatedAccount.remember(request);
    }
    String target = LoginRedirects.withDestination(
      deactivated ? this.loginPage : this.loginPage + "?error=true",
      request.getParameter(LoginRedirects.DESTINATION_PARAM)
    );
    response.sendRedirect(request.getContextPath() + target);
  }
}
