package com.valhalla.infrastructure.security;

import com.valhalla.presentation.shared.LoginRedirects;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.FlashMapManager;
import org.springframework.web.servlet.support.SessionFlashMapManager;

/**
 * Cuando un principal con sesión cruza la línea entre las dos superficies (/admin/** para un ADMIN,
 * /auth/** para un USER), lo manda a su propio home en vez de mostrarle un 403.
 *
 * <p>Un 403 con la página de error genérica le decía al admin "no tenés permiso" sin decirle por
 * dónde seguir, y en el caso inverso le mostraba el mismo error por haber tipeado mal una URL.
 *
 * <p>La excepción es el filtro de CSRF: {@code CsrfFilter} corre antes que los filtros de
 * autorización, así que un POST sin token nunca pasa por {@code ExceptionTranslationFilter}: va
 * directo a este handler. Acá tiene que seguir siendo 403 ({@link StalePageHandler}), o un login sin
 * token se contestaría con un 302 y el AC-06 de 08-AUT quedaría reescrito por un redirect.
 *
 * <p>[AUT] AC-14: quien no es admin y abre una página del panel lee en el feed por qué terminó ahí. El
 * aviso no mira qué dirección era, así que no dice cuáles existen.
 */
@Component
public class HomeOnAccessDeniedHandler implements AccessDeniedHandler {

  private static final String PUBLIC_LANDING = "/";
  private static final String NO_PANEL = "Esa sección no está disponible para tu cuenta.";

  /** El mismo que usa Spring MVC, que todavía no corrió: lo que se deja acá lo lee la página de llegada. */
  private static final FlashMapManager FLASH = new SessionFlashMapManager();

  private final StalePageHandler stalePageHandler;

  public HomeOnAccessDeniedHandler(StalePageHandler stalePageHandler) {
    this.stalePageHandler = stalePageHandler;
  }

  @Override
  public void handle(
    HttpServletRequest request,
    HttpServletResponse response,
    AccessDeniedException exception
  ) throws IOException, ServletException {
    if (exception instanceof CsrfException) {
      this.stalePageHandler.handle(request, response, exception);
      return;
    }

    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    String target = LoginRedirects.isSignedIn(authentication)
      ? LoginRedirects.landingFor(authentication)
      : PUBLIC_LANDING;
    // A /auth/** solo se le niega a un admin: el que llega acá sin serlo pidió algo del panel.
    if (
      LoginRedirects.isSignedIn(authentication) &&
      !LoginRedirects.isAdmin(authentication) &&
      ReturningLoginEntryPoint.navigates(request)
    ) {
      explainAt(target, request, response);
    }
    response.sendRedirect(request.getContextPath() + target);
  }

  private static void explainAt(
    String target,
    HttpServletRequest request,
    HttpServletResponse response
  ) {
    var flash = new FlashMap();
    flash.put("successToast", NO_PANEL);
    flash.setTargetRequestPath(request.getContextPath() + target);
    FLASH.saveOutputFlashMap(flash, request, response);
  }
}
