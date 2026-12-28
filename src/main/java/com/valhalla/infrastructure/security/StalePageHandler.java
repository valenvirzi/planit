package com.valhalla.infrastructure.security;

import com.valhalla.language.Texts;
import com.valhalla.presentation.shared.LoginEmail;
import com.valhalla.presentation.shared.LoginRedirects;
import com.valhalla.presentation.shared.NavbarModel;
import com.valhalla.presentation.shared.OpenSessionMark;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/**
 * Qué ve quien manda un form desde una página vieja o con la sesión ya cerrada. El
 * pedido se rechaza con el mismo 403 de siempre y no se repite solo; lo que cambia es que la página
 * cuenta qué pasó y lleva de vuelta a donde se estaba, con el form fresco.
 *
 * <p>Es solo para lo que manda una página: a un script le sigue llegando la respuesta sin cuerpo, que
 * es como lib/api.js reconoce la sesión vencida.
 */
@Component
public class StalePageHandler implements AccessDeniedHandler {

  /** El handler de Spring, que responde {@code sendError(403)}. */
  private static final AccessDeniedHandler FORBIDDEN = new AccessDeniedHandlerImpl();

  private static final String VIEW = "pages/stale-page";
  private static final String USER_LOGIN = "/auth/login";
  private static final String ADMIN_LOGIN = "/admin/login";
  private static final String FORGOT_PASSWORD = "/auth/forgot-password";

  /** Los forms que se usan sin sesión: a dónde se mandan y en qué página están. */
  private static final Map<String, String> PUBLIC_FORMS = Map.of(
    "/auth/validate-login",
    USER_LOGIN,
    "/admin/validate-login",
    ADMIN_LOGIN,
    "/auth/register",
    "/auth/register",
    "/auth/recover",
    FORGOT_PASSWORD
  );

  /**
   * Lo que cuenta la página y su única salida: un link, o el botón que cierra la sesión.
   *
   * @param title qué pasó
   * @param message qué hacer
   * @param linkText el texto del botón
   * @param link a dónde lleva; con signOut, a dónde se manda el form
   * @param signOut si el botón cierra la sesión en vez de llevar a otra página
   * @param backToForm si del otro lado está el form que se había completado
   */
  public record StalePage(
    String title,
    String message,
    String linkText,
    String link,
    boolean signOut,
    boolean backToForm
  ) {}

  private final SecurityPages pages;

  // Se pide recién con el primer pedido: la cadena de seguridad se arma antes que Spring MVC.
  private final ObjectProvider<NavbarModel> navbarModel;

  public StalePageHandler(SecurityPages pages, ObjectProvider<NavbarModel> navbarModel) {
    this.pages = pages;
    this.navbarModel = navbarModel;
  }

  @Override
  public void handle(
    HttpServletRequest request,
    HttpServletResponse response,
    AccessDeniedException exception
  ) throws IOException, ServletException {
    if (!(exception instanceof CsrfException) || !ReturningLoginEntryPoint.navigates(request)) {
      FORBIDDEN.handle(request, response, exception);
      return;
    }
    // Todavía no corrió el filtro que le pone una identidad al invitado: null es "sin sesión".
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null) {
      // Lo que la página cuenta no hace falta repetirlo después en un plan público.
      OpenSessionMark.clear(request, response);
    }
    this.pages.render(request, response, () -> page(authentication, request));
  }

  private ModelAndView page(Authentication authentication, HttpServletRequest request) {
    Map<String, Object> model = new HashMap<>(
      this.navbarModel.getObject().of(authentication, request)
    );
    model.put(
      "stale",
      authentication == null ? forGuest(request) : forSignedIn(authentication, request)
    );
    return new ModelAndView(VIEW, model, HttpStatus.FORBIDDEN);
  }

  private StalePage forGuest(HttpServletRequest request) {
    String action = ReturningLoginEntryPoint.pathOf(request);
    String login = action.startsWith("/admin/") ? ADMIN_LOGIN : USER_LOGIN;
    if (isSignOut(action)) {
      return link(
        Texts.get("error.stale.already-signed-out.title"),
        Texts.get("error.stale.already-signed-out.message"),
        Texts.get("layout.nav.sign-in"),
        login
      );
    }
    if (isNewPassword(action)) {
      return newPassword();
    }
    String form = publicForm(action, request);
    if (form != null) {
      LoginEmail.remember(request, request.getParameter(emailParameterOf(action)));
      return backToForm(
        oldPageTitle(),
        Texts.get("error.stale.public-form.message"),
        Texts.get("error.stale.public-form.action"),
        form
      );
    }
    String page = ReturningLoginEntryPoint.pageBefore(request);
    return backToForm(
      Texts.get("error.stale.session-closed.title"),
      page == null
        ? Texts.get("error.stale.session-closed.message")
        : Texts.get("error.stale.session-closed.return-message"),
      Texts.get("layout.nav.sign-in"),
      LoginRedirects.withDestination(login, page)
    );
  }

  private StalePage forSignedIn(Authentication authentication, HttpServletRequest request) {
    String action = ReturningLoginEntryPoint.pathOf(request);
    if (isSignOut(action)) {
      return new StalePage(
        Texts.get("error.stale.sign-out.title"),
        Texts.get("error.stale.sign-out.message"),
        Texts.get("layout.menu.sign-out"),
        LoginRedirects.isAdmin(authentication) ? "/admin/logout" : "/auth/logout",
        true,
        false
      );
    }
    if (isNewPassword(action)) {
      return newPassword();
    }
    String form = publicForm(action, request);
    if (form != null && !form.startsWith(FORGOT_PASSWORD)) {
      return link(
        Texts.get("error.stale.already-signed-in.title"),
        Texts.get("error.stale.already-signed-in.message"),
        Texts.get("error.stale.already-signed-in.action"),
        LoginRedirects.afterLogin(destinationOf(request), authentication)
      );
    }
    String page = form == null ? ReturningLoginEntryPoint.pageBefore(request) : form;
    if (page == null) {
      return link(
        oldPageTitle(),
        Texts.get("error.stale.session-changed.no-page-message"),
        Texts.get("error.stale.session-changed.home-action"),
        LoginRedirects.landingFor(authentication)
      );
    }
    return backToForm(
      oldPageTitle(),
      Texts.get("error.stale.session-changed.message"),
      Texts.get("error.stale.session-changed.back-action"),
      page
    );
  }

  /** El link del correo se lee una vez y queda en la sesión, que ya no está: hay que abrirlo de nuevo. */
  private static StalePage newPassword() {
    return link(
      oldPageTitle(),
      Texts.get("error.stale.new-password.message"),
      Texts.get("error.stale.new-password.action"),
      FORGOT_PASSWORD
    );
  }

  private static String oldPageTitle() {
    return Texts.get("error.stale.old-page.title");
  }

  private static StalePage link(String title, String message, String linkText, String link) {
    return new StalePage(title, message, linkText, link, false, false);
  }

  private static StalePage backToForm(String title, String message, String linkText, String link) {
    return new StalePage(title, message, linkText, link, false, true);
  }

  private static boolean isSignOut(String action) {
    return "/auth/logout".equals(action) || "/admin/logout".equals(action);
  }

  private static boolean isNewPassword(String action) {
    return "/auth/reset-password".equals(action);
  }

  private static String emailParameterOf(String action) {
    return "/admin/validate-login".equals(action) ? "email" : "username";
  }

  private static String publicForm(String action, HttpServletRequest request) {
    String form = PUBLIC_FORMS.get(action);
    return form == null ? null : LoginRedirects.withDestination(form, destinationOf(request));
  }

  private static String destinationOf(HttpServletRequest request) {
    return request.getParameter(LoginRedirects.DESTINATION_PARAM);
  }
}
