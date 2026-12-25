package com.valhalla.presentation.shared;

import com.valhalla.domain.exception.PlanBannedException;
import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.exception.UserNotFoundException;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.http.HttpStatus;
import org.springframework.ui.ModelMap;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@ControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger LOGGER = Logger.getLogger(GlobalExceptionHandler.class.getName());
  private static final String ERROR_KEY = "error";
  private static final String ERROR_VIEW = "pages/error";

  @ExceptionHandler(UserNotFoundException.class)
  public ModelAndView handleUserNotFound() {
    Map<String, Object> model = new ModelMap();
    model.put(ERROR_KEY, "No encontramos ese usuario.");
    return new ModelAndView("redirect:/admin/users", model);
  }

  @ExceptionHandler(PlanBannedException.class)
  public ModelAndView handlePlanBanned() {
    return new ModelAndView(
      ERROR_VIEW,
      Map.of(ERROR_KEY, "Fuiste baneado de este plan. No podés acceder ni volver a unirte."),
      HttpStatus.FORBIDDEN
    );
  }

  @ExceptionHandler(PlanNotFoundException.class)
  public ModelAndView handlePlanNotFound() {
    Map<String, Object> model = new ModelMap();
    model.put(ERROR_KEY, "No encontramos ese plan.");
    return new ModelAndView("redirect:/plans", model);
  }

  /**
   * An unmapped URL. Without this the catch-all below answers 200 and renders {@code pages/error},
   * so a missing page was indistinguishable from a real one. Both exception types are listed
   * because which one fires depends on whether the request reaches the static resource handler.
   * A path variable that cannot convert (e.g. {@code GET /plans/new} matching {@code /plans/{id}})
   * is also a missing resource: {@code MethodArgumentTypeMismatchException} must answer 404, not 500.
   */
  @ExceptionHandler(
    {
      NoHandlerFoundException.class,
      NoResourceFoundException.class,
      MethodArgumentTypeMismatchException.class,
    }
  )
  public ModelAndView handleNotFound() {
    Map<String, Object> model = new ModelMap();
    model.put(ERROR_KEY, "Esta página no existe.");
    return new ModelAndView(ERROR_VIEW, model, HttpStatus.NOT_FOUND);
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ModelAndView handleMethodNotAllowed() {
    Map<String, Object> model = new ModelMap();
    model.put(ERROR_KEY, "Esta página no admite esa acción.");
    return new ModelAndView(ERROR_VIEW, model, HttpStatus.METHOD_NOT_ALLOWED);
  }

  /**
   * Un error de la capa web con status explicito (por ejemplo el {@code 400} de un POST con un
   * valor invalido) conserva su status. Sin este handler el catch-all de abajo lo degrada a 500 y
   * el cliente no puede distinguir un pedido mal formado de una falla del servidor.
   */
  @ExceptionHandler(ResponseStatusException.class)
  public ModelAndView handleResponseStatus(ResponseStatusException ex) {
    Map<String, Object> model = new ModelMap();
    model.put(
      ERROR_KEY,
      ex.getReason() == null ? "No pudimos procesar el pedido." : ex.getReason()
    );
    return new ModelAndView(ERROR_VIEW, model, ex.getStatusCode());
  }

  @ExceptionHandler(Exception.class)
  public ModelAndView handleUnexpectedError(Exception ex) {
    LOGGER.log(Level.SEVERE, "Unhandled error", ex);
    Map<String, Object> model = new ModelMap();
    model.put(ERROR_KEY, "Algo falló de nuestro lado. Probá de nuevo en un rato.");
    return new ModelAndView(ERROR_VIEW, model, HttpStatus.INTERNAL_SERVER_ERROR);
  }
}
