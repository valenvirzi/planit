package com.valhalla.presentation.shared;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.text.IsEqualIgnoringCase.equalToIgnoringCase;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;

public class GlobalExceptionHandlerTest {

  private GlobalExceptionHandler handler;

  @BeforeEach
  public void init() {
    handler = new GlobalExceptionHandler();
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
    ModelAndView modelAndView = handler.handleUserNotFound();
    assertThat(modelAndView.getViewName(), equalToIgnoringCase("redirect:/admin/users"));
    assertThat(
      modelAndView.getModel().get("error").toString(),
      equalToIgnoringCase("No encontramos ese usuario.")
    );
  }

  @Test
  public void shouldAnswerNotFoundForAnUnmappedUrl() {
    ModelAndView modelAndView = handler.handleNotFound();
    assertThat(modelAndView.getViewName(), equalToIgnoringCase("pages/error"));
    assertThat(
      modelAndView.getModel().get("error").toString(),
      equalToIgnoringCase("Esta página no existe.")
    );
    assertThat(modelAndView.getStatus(), is(HttpStatus.NOT_FOUND));
  }

  @Test
  public void shouldAnswerServerErrorForAnUnexpectedFailure() {
    ModelAndView modelAndView = handler.handleUnexpectedError(new RuntimeException("boom"));
    assertThat(modelAndView.getStatus(), is(HttpStatus.INTERNAL_SERVER_ERROR));
  }
}
