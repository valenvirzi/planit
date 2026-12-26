package com.valhalla.presentation.shared;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.text.IsEqualIgnoringCase.equalToIgnoringCase;

import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.exception.PlanUnavailableException;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

public class GlobalExceptionHandlerTest {

  private GlobalExceptionHandler handler;

  @BeforeEach
  public void init() {
    handler = new GlobalExceptionHandler((authentication, request) -> Map.of("userInitial", "V"));
  }

  @Test
  public void shouldShowErrorViewWithGenericMessage() {
    ModelAndView modelAndView = handler.handleUnexpectedError(
      new RuntimeException("boom"),
      null,
      request("GET", "/plans")
    );
    assertThat(modelAndView.getViewName(), equalToIgnoringCase("pages/error"));
    assertThat(modelAndView.getModel().get("errorTitle"), is("Algo falló de nuestro lado"));
    assertThat(
      modelAndView.getModel().get("error").toString(),
      equalToIgnoringCase("Probá de nuevo en un rato.")
    );
    assertThat(
      "la barra de quien tiene sesión",
      modelAndView.getModel().get("userInitial"),
      is("V")
    );
  }

  @Test
  public void shouldRedirectToUsersWithErrorWhenUserNotFound() {
    RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();
    ModelAndView modelAndView = handler.handleUserNotFound(redirectAttributes);
    assertThat(modelAndView.getViewName(), equalToIgnoringCase("redirect:/admin/users"));
    assertThat(
      redirectAttributes.getFlashAttributes().get("error").toString(),
      equalToIgnoringCase("No encontramos ese usuario.")
    );
  }

  @Test
  public void shouldAnswerNotFoundForAnUnmappedUrl() {
    assertNotFound(
      handler.handleNotFound(null, request("GET", "/nope")),
      "Puede que el link esté mal escrito o incompleto."
    );
  }

  @Test
  public void shouldTalkAboutThePlanWhenThePlanLinkIsBroken() {
    assertNotFound(
      handler.handleNotFound(null, request("GET", "/plans/01a2ac0e")),
      "Este plan ya no existe o el link está incompleto."
    );
  }

  @Test
  public void shouldAnswerNotFoundWhenThePlanDoesNotExist() {
    assertNotFound(
      handler.handlePlanNotFound(new PlanNotFoundException(), null, request("GET", "/plans/1")),
      "Este plan ya no existe o el link está incompleto."
    );
  }

  @Test
  public void shouldTalkAboutTheActionWhenAPlanFormFails() {
    assertNotFound(
      handler.handlePlanNotFound(
        new PlanNotFoundException(),
        null,
        request("POST", "/plans/1/clone")
      ),
      "El plan cambió, ya no existe o no tenés permiso para hacer esto."
    );
  }

  @Test
  public void shouldSayThatADeactivatedPlanIsNotAvailableForNow() {
    ModelAndView page = handler.handlePlanNotFound(
      new PlanUnavailableException(),
      null,
      request("GET", "/plans/1/public")
    );

    assertNotFound(page, "Mientras tanto, podés mirar otros planes públicos.");
    assertThat(page.getModel().get("errorTitle"), is("Este plan no está disponible por ahora"));
  }

  @Test
  public void shouldTalkAboutTheActionWhenAFormReachesADeactivatedPlan() {
    assertNotFound(
      handler.handlePlanNotFound(
        new PlanUnavailableException(),
        null,
        request("POST", "/plans/1/clone")
      ),
      "El plan cambió, ya no existe o no tenés permiso para hacer esto."
    );
  }

  @Test
  public void shouldSayWhyAnInvitationNoLongerWorks() {
    assertNotFound(
      handler.handleInvitationNotFound(null, request("GET", "/plans/1/invitations/t/accept")),
      "Ya se respondió, se canceló, es para otra cuenta o el link está incompleto. Si la aceptaste, " +
      "el plan está en Mis planes."
    );
  }

  @Test
  public void shouldAnswerServerErrorForAnUnexpectedFailure() {
    ModelAndView modelAndView = handler.handleUnexpectedError(
      new RuntimeException("boom"),
      null,
      null
    );
    assertThat(modelAndView.getStatus(), is(HttpStatus.INTERNAL_SERVER_ERROR));
  }

  @Test
  public void shouldKeepRenderingErrorPageWhenNavbarModelFails() {
    GlobalExceptionHandler failingNavbar = new GlobalExceptionHandler((auth, req) -> {
      throw new RuntimeException("db down");
    });
    ModelAndView page = failingNavbar.handleUnexpectedError(
      new RuntimeException("boom"),
      null,
      request("GET", "/plans")
    );
    assertThat(page.getStatus(), is(HttpStatus.INTERNAL_SERVER_ERROR));
    assertThat(page.getViewName(), is("pages/error"));
    assertThat(page.getModel().get("errorTitle"), is("Algo falló de nuestro lado"));
  }

  @Test
  public void shouldIncludeTitleAndNavbarChromeOnForbiddenAndMethodNotAllowed() {
    ModelAndView forbidden = handler.handlePlanBanned(null, request("GET", "/plans/1"));
    assertThat(forbidden.getStatus(), is(HttpStatus.FORBIDDEN));
    assertThat(forbidden.getViewName(), is("pages/error"));
    assertThat(forbidden.getModel().get("errorTitle"), is("No tenés acceso a este plan"));
    assertThat(forbidden.getModel().get("userInitial"), is("V"));

    ModelAndView notAllowed = handler.handleMethodNotAllowed(
      null,
      request("GET", "/notifications/read-all")
    );
    assertThat(notAllowed.getStatus(), is(HttpStatus.METHOD_NOT_ALLOWED));
    assertThat(notAllowed.getViewName(), is("pages/error"));
    assertThat(notAllowed.getModel().get("errorTitle"), is("Esta acción no está disponible"));
    assertThat(notAllowed.getModel().get("userInitial"), is("V"));
  }

  @Test
  public void shouldIncludeTitleAndNavbarChromeOnResponseStatusException() {
    ModelAndView withReason = handler.handleResponseStatus(
      new ResponseStatusException(HttpStatus.BAD_REQUEST, "Falta un dato."),
      null,
      request("POST", "/plans")
    );
    assertThat(withReason.getStatus(), is(HttpStatus.BAD_REQUEST));
    assertThat(withReason.getModel().get("errorTitle"), is("No pudimos procesar el pedido"));
    assertThat(withReason.getModel().get("error"), is("Falta un dato."));
    assertThat(withReason.getModel().get("userInitial"), is("V"));

    ModelAndView withoutReason = handler.handleResponseStatus(
      new ResponseStatusException(HttpStatus.BAD_REQUEST),
      null,
      request("POST", "/plans")
    );
    assertThat(withoutReason.getModel().get("error"), is("Volvé atrás y probá de nuevo."));
  }

  private static MockHttpServletRequest request(String method, String path) {
    return new MockHttpServletRequest(method, path);
  }

  private static void assertNotFound(ModelAndView page, String message) {
    assertThat(page.getStatus(), is(HttpStatus.NOT_FOUND));
    assertThat(page.getViewName(), is("pages/error"));
    assertThat(page.getModel().get("error"), is(message));
    assertThat("la barra de quien tiene sesión", page.getModel().get("userInitial"), is("V"));
  }
}
