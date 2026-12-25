package com.valhalla.infrastructure.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

/** [AUT] Las sesiones abiertas de una cuenta, para poder cerrarlas todas juntas. */
@Component
public class UserSessions {

  private final SessionRegistry sessionRegistry;

  @Autowired
  public UserSessions(SessionRegistry sessionRegistry) {
    this.sessionRegistry = sessionRegistry;
  }

  /**
   * Busca por correo y no por igualdad de principal: {@link AppUserDetails} compara también la
   * contraseña, así que una sesión abierta con la anterior no es igual a la cuenta de ahora.
   */
  public void closeAllOf(String email) {
    for (Object principal : sessionRegistry.getAllPrincipals()) {
      if (principal instanceof UserDetails user && email.equals(user.getUsername())) {
        sessionRegistry.getAllSessions(principal, false).forEach(SessionInformation::expireNow);
      }
    }
  }
}
