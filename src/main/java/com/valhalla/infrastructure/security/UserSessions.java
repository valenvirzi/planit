package com.valhalla.infrastructure.security;

import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

/** [AUT] Las sesiones abiertas de una cuenta, para poder cerrarlas desde afuera (01-LOG AC-19). */
@Component
public class UserSessions {

  private final SessionRegistry sessionRegistry;

  @Autowired
  public UserSessions(SessionRegistry sessionRegistry) {
    this.sessionRegistry = sessionRegistry;
  }

  public void closeAllOf(String email) {
    openSessionsOf(email).forEach(SessionInformation::expireNow);
  }

  /** Todas menos la que se está usando: la persona sigue donde hizo el cambio. */
  public void closeOthersOf(String email, String currentSessionId) {
    openSessionsOf(email)
      .filter(session -> !session.getSessionId().equals(currentSessionId))
      .forEach(SessionInformation::expireNow);
  }

  /**
   * Busca por correo y no por igualdad de principal: {@link AppUserDetails} compara también la
   * contraseña, así que una sesión abierta con la anterior no es igual a la cuenta de ahora.
   */
  private Stream<SessionInformation> openSessionsOf(String email) {
    return sessionRegistry
      .getAllPrincipals()
      .stream()
      .filter(principal -> principal instanceof UserDetails user && email.equals(user.getUsername())
      )
      .flatMap(principal -> sessionRegistry.getAllSessions(principal, false).stream());
  }
}
