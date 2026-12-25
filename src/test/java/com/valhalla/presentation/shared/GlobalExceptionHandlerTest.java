package com.valhalla.presentation.shared;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.text.IsEqualIgnoringCase.equalToIgnoringCase;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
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
    ModelAndView modelAndView = handler.handleUnexpectedError(new RuntimeException("boom"));
    assertThat(modelAndView.getViewName(), equalToIgnoringCase("pages/error"));
    assertThat(
      modelAndView.getModel().get("error").toString(),
      equalToIgnoringCase("Algo falló de nuestro lado. Probá de nuevo en un rato.")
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
      handler.handlePlanNotFound(null, request("GET", "/plans/1")),
      "Este plan ya no existe o el link está incompleto."
    );
  }

  @Test
  public void shouldTalkAboutTheActionWhenAPlanFormFails() {
    assertNotFound(
      handler.handlePlanNotFound(null, request("POST", "/plans/1/clone")),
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
    ModelAndView modelAndView = handler.handleUnexpectedError(new RuntimeException("boom"));
    assertThat(modelAndView.getStatus(), is(HttpStatus.INTERNAL_SERVER_ERROR));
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
