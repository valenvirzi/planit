package com.valhalla.presentation.shared;

import com.valhalla.domain.exception.InvitationNotFoundException;
import com.valhalla.domain.exception.PlanBannedException;
import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.exception.PlanUnavailableException;
import com.valhalla.domain.exception.UserNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ModelMap;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@ControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger LOGGER = Logger.getLogger(GlobalExceptionHandler.class.getName());
  private static final String ERROR_KEY = "error";
  private static final String ERROR_TITLE_KEY = "errorTitle";
  private static final String ERROR_VIEW = "pages/error";
  private static final String PLAN_PATH = "/plans/";
  private static final String PLAN_NOT_FOUND_TITLE = "No encontramos este plan";
  private static final String PLAN_NOT_FOUND = "Este plan ya no existe o el link está incompleto.";

  private final NavbarModel navbarModel;

  public GlobalExceptionHandler(NavbarModel navbarModel) {
    this.navbarModel = navbarModel;
  }

  @ExceptionHandler(UserNotFoundException.class)
  public ModelAndView handleUserNotFound(RedirectAttributes redirectAttributes) {
    redirectAttributes.addFlashAttribute(ERROR_KEY, "No encontramos ese usuario.");
    return new ModelAndView("redirect:/admin/users");
  }

  @ExceptionHandler(PlanBannedException.class)
  public ModelAndView handlePlanBanned(Authentication authentication, HttpServletRequest request) {
    return errorPage(
      HttpStatus.FORBIDDEN,
      "No tenés acceso a este plan",
      "Fuiste baneado de este plan. No podés acceder ni volver a unirte.",
      authentication,
      request
    );
  }

  /**
   * Un plan que no existe y uno ajeno que no se puede tocar responden lo mismo. Al abrir un link, lo
   * que falló es el link; al mandar un formulario desde la página de un plan, lo que falló es la
   * acción, y el plan puede seguir ahí. Un link a un plan desactivado no está mal: se dice que por
   * ahora no abre, sin contar cuál es ni por qué ([PABM] AC-14).
   */
  @ExceptionHandler(PlanNotFoundException.class)
  public ModelAndView handlePlanNotFound(
    PlanNotFoundException exception,
    Authentication authentication,
    HttpServletRequest request
  ) {
    if (
      HttpMethod.GET.matches(request.getMethod()) || HttpMethod.HEAD.matches(request.getMethod())
    ) {
      if (exception instanceof PlanUnavailableException) {
        return notFound(
          "Este plan no está disponible por ahora",
          "Mientras tanto, podés mirar otros planes públicos.",
          authentication,
          request
        );
      }
      return notFound(PLAN_NOT_FOUND_TITLE, PLAN_NOT_FOUND, authentication, request);
    }
    return notFound(
      "No pudimos completar la acción",
      "El plan cambió, ya no existe o no tenés permiso para hacer esto.",
      authentication,
      request
    );
  }

  @ExceptionHandler(InvitationNotFoundException.class)
  public ModelAndView handleInvitationNotFound(
    Authentication authentication,
    HttpServletRequest request
  ) {
    return notFound(
      "Esta invitación no está disponible",
      "Ya se respondió, se canceló, es para otra cuenta o el link está incompleto. Si la aceptaste, " +
      "el plan está en Mis planes.",
      authentication,
      request
    );
  }

  /**
   * An unmapped URL. Without this the catch-all below answers 200 and renders {@code pages/error},
   * so a missing page was indistinguishable from a real one. Both exception types are listed
   * because which one fires depends on whether the request reaches the static resource handler.
   * A path variable that cannot convert (e.g. {@code GET /plans/new} matching {@code /plans/{id}})
   * is also a missing resource: {@code MethodArgumentTypeMismatchException} must answer 404, not 500.
   *
   * <p>Debajo de {@code /plans/} lo más probable es un link de plan cortado al copiarlo, y se dice.
   */
  @ExceptionHandler(
    {
      NoHandlerFoundException.class,
      NoResourceFoundException.class,
      MethodArgumentTypeMismatchException.class,
    }
  )
  public ModelAndView handleNotFound(Authentication authentication, HttpServletRequest request) {
    String path = request.getRequestURI().substring(request.getContextPath().length());
    if (path.startsWith(PLAN_PATH)) {
      return notFound(PLAN_NOT_FOUND_TITLE, PLAN_NOT_FOUND, authentication, request);
    }
    return notFound(
      "Esta página no existe",
      "Puede que el link esté mal escrito o incompleto.",
      authentication,
      request
    );
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ModelAndView handleMethodNotAllowed(
    Authentication authentication,
    HttpServletRequest request
  ) {
    return errorPage(
      HttpStatus.METHOD_NOT_ALLOWED,
      "Esta acción no está disponible",
      "Esta página no admite esa acción.",
      authentication,
      request
    );
  }

  /**
   * Un error de la capa web con status explicito (por ejemplo el {@code 400} de un POST con un
   * valor invalido) conserva su status. Sin este handler el catch-all de abajo lo degrada a 500 y
   * el cliente no puede distinguir un pedido mal formado de una falla del servidor.
   */
  @ExceptionHandler(ResponseStatusException.class)
  public ModelAndView handleResponseStatus(
    ResponseStatusException ex,
    Authentication authentication,
    HttpServletRequest request
  ) {
    return errorPage(
      ex.getStatusCode(),
      "No pudimos procesar el pedido",
      ex.getReason() == null ? "Volvé atrás y probá de nuevo." : ex.getReason(),
      authentication,
      request
    );
  }

  @ExceptionHandler(Exception.class)
  public ModelAndView handleUnexpectedError(
    Exception ex,
    Authentication authentication,
    HttpServletRequest request
  ) {
    LOGGER.log(Level.SEVERE, "Unhandled error", ex);
    return errorPage(
      HttpStatus.INTERNAL_SERVER_ERROR,
      "Algo falló de nuestro lado",
      "Probá de nuevo en un rato.",
      authentication,
      request
    );
  }

  private ModelAndView notFound(
    String title,
    String message,
    Authentication authentication,
    HttpServletRequest request
  ) {
    return errorPage(HttpStatus.NOT_FOUND, title, message, authentication, request);
  }

  private ModelAndView errorPage(
    HttpStatusCode status,
    String title,
    String message,
    Authentication authentication,
    HttpServletRequest request
  ) {
    Map<String, Object> model = new ModelMap();
    if (request != null) {
      try {
        model.putAll(navbarModel.of(authentication, request));
      } catch (RuntimeException ex) {
        LOGGER.log(Level.WARNING, "Could not populate navbar model on error page", ex);
      }
    }
    model.put(ERROR_TITLE_KEY, title);
    model.put(ERROR_KEY, message);
    return new ModelAndView(ERROR_VIEW, model, status);
  }
}
