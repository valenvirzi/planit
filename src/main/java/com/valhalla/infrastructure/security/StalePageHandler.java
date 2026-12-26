package com.valhalla.infrastructure.security;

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
import org.springframework.http.server.PathContainer;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * [AUT] AC-06: qué ve quien manda un form desde una página vieja o con la sesión ya cerrada. El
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
  private static final String OLD_PAGE = "La página quedó vieja";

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

  // Se piden recién con el primer pedido: la cadena de seguridad se arma antes que Spring MVC.
  private final ObjectProvider<NavbarModel> navbarModel;
  private final ObjectProvider<RequestMappingHandlerMapping> handlerMapping;

  public StalePageHandler(
    SecurityPages pages,
    ObjectProvider<NavbarModel> navbarModel,
    ObjectProvider<RequestMappingHandlerMapping> handlerMapping
  ) {
    this.pages = pages;
    this.navbarModel = navbarModel;
    this.handlerMapping = handlerMapping;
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
        "Tu sesión ya estaba cerrada",
        "No hay ninguna cuenta abierta en este navegador.",
        "Iniciar sesión",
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
        OLD_PAGE,
        "No pudimos enviar el formulario. Volvé a abrirlo y probá de nuevo.",
        "Volver al formulario",
        form
      );
    }
    String page = pageBefore(request);
    return backToForm(
      "Tu sesión se cerró",
      page == null
        ? "No guardamos lo último que hiciste. Iniciá sesión y probá de nuevo."
        : "No guardamos lo último que hiciste. Iniciá sesión para volver a la página donde estabas.",
      "Iniciar sesión",
      LoginRedirects.withDestination(login, page)
    );
  }

  private StalePage forSignedIn(Authentication authentication, HttpServletRequest request) {
    String action = ReturningLoginEntryPoint.pathOf(request);
    if (isSignOut(action)) {
      return new StalePage(
        "Todavía no saliste",
        "La página quedó vieja y no pudimos cerrar tu sesión. Cerrala desde acá.",
        "Cerrar sesión",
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
        "Ya iniciaste sesión",
        "Tu cuenta ya está abierta en este navegador, así que no hace falta el formulario.",
        "Continuar",
        LoginRedirects.afterLogin(destinationOf(request), authentication)
      );
    }
    String page = form == null ? pageBefore(request) : form;
    if (page == null) {
      return link(
        OLD_PAGE,
        "Tu sesión cambió desde que la abriste y no guardamos lo último que hiciste. Volvé a entrar a" +
        " la página y probá de nuevo.",
        "Ir al inicio",
        LoginRedirects.landingFor(authentication)
      );
    }
    return backToForm(
      OLD_PAGE,
      "Tu sesión cambió desde que la abriste y no guardamos lo último que hiciste. Volvé a abrirla y" +
      " probá de nuevo.",
      "Volver a la página",
      page
    );
  }

  /** El link del correo se lee una vez y queda en la sesión, que ya no está: hay que abrirlo de nuevo. */
  private static StalePage newPassword() {
    return link(
      OLD_PAGE,
      "La contraseña no cambió. Abrí de nuevo el link que te mandamos por correo para elegirla.",
      "Pedir otro link",
      FORGOT_PASSWORD
    );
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

  /**
   * La página desde la que se mandó el form, o null si no se la puede volver a abrir: el navegador no
   * la dijo, es de otro sitio, o es la dirección de un form que volvió con errores y no abre sola.
   */
  private String pageBefore(HttpServletRequest request) {
    String page = ReturningLoginEntryPoint.pageBefore(request);
    return page != null && opens(page) ? page : null;
  }

  private boolean opens(String page) {
    PathContainer path = PathContainer.parsePath(page.split("\\?", 2)[0]);
    return this.handlerMapping.stream()
      .flatMap(mapping -> mapping.getHandlerMethods().keySet().stream())
      .anyMatch(route -> answersGet(route) && matches(route, path));
  }

  private static boolean answersGet(RequestMappingInfo route) {
    var methods = route.getMethodsCondition().getMethods();
    return methods.isEmpty() || methods.contains(RequestMethod.GET);
  }

  private static boolean matches(RequestMappingInfo route, PathContainer path) {
    var patterns = route.getPathPatternsCondition();
    return (
      patterns != null && patterns.getPatterns().stream().anyMatch(pattern -> pattern.matches(path))
    );
  }
}
