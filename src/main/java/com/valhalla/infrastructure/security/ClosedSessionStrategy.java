package com.valhalla.infrastructure.security;

import com.valhalla.presentation.shared.ClosedSession;
import com.valhalla.presentation.shared.LoginRedirects;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.session.SessionInformationExpiredEvent;
import org.springframework.security.web.session.SessionInformationExpiredStrategy;

/**
 * Qué recibe quien pide algo con una sesión que se cerró desde afuera (01-LOG AC-13, 08-AUT AC-19).
 * Spring contesta de fábrica una línea en inglés, sin página ni salida.
 *
 * <p>Cuando esto corre la sesión ya no existe, así que un GET se repite tal cual y sigue el camino
 * de cualquier invitado: lo público se abre y lo protegido va al login, que vuelve a esa página. Lo
 * que no es un GET no se repite: va al login, que vuelve a la página desde la que se mandó.
 */
public class ClosedSessionStrategy implements SessionInformationExpiredStrategy {

  private final String loginPage;

  public ClosedSessionStrategy(String loginPage) {
    this.loginPage = loginPage;
  }

  @Override
  public void onExpiredSessionDetected(SessionInformationExpiredEvent event) throws IOException {
    HttpServletRequest request = event.getRequest();
    HttpServletResponse response = event.getResponse();
    ClosedSession.remember(request);
    response.sendRedirect(request.getContextPath() + nextStop(request));
  }

  private String nextStop(HttpServletRequest request) {
    boolean opening =
      HttpMethod.GET.matches(request.getMethod()) || HttpMethod.HEAD.matches(request.getMethod());
    if (opening && !ReturningLoginEntryPoint.onlyTakesForms(request)) {
      String page = ReturningLoginEntryPoint.pageOf(request);
      return LoginRedirects.isSafeInternalPath(page) ? page : this.loginPage;
    }
    return ReturningLoginEntryPoint.navigates(request)
      ? LoginRedirects.withDestination(this.loginPage, ReturningLoginEntryPoint.pageBefore(request))
      : this.loginPage;
  }
}
