package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.user.UserRepository;
import com.valhalla.domain.user.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * [AUT] AC-06: un form que se manda desde una página vieja, o con la sesión ya cerrada, se rechaza
 * igual que siempre (403), pero la persona recibe una página de PlanIt que le cuenta qué pasó y la
 * lleva de vuelta. Escenarios I-36..I-43 de 08-AUT.
 */
@WebIntegrationTest
@Transactional
public class StalePageTest {

  private static final String PAGE_ACCEPT =
    "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";
  private static final String ORIGIN = "http://localhost";
  private static final String USER = "vieja.user@test.com";
  private static final String PASSWORD = "password123";
  private static final String SESSION_CLOSED = "Tu sesión se cerró";
  private static final String OLD_PAGE = "La página quedó vieja";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private UserService userService;

  @Autowired
  private UserRepository users;

  private MockMvc mvc;

  @BeforeEach
  public void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    userService.create(USER, PASSWORD, "USER", "Ana", "Perez");
  }

  // --- La sesión se cerró ---

  @ParameterizedTest
  @CsvSource(
    {
      "/profile/change-password, /profile/change-password, /auth/login?redirect=%2Fprofile%2Fchange-password",
      "/plans, /plans/surprise, /auth/login?redirect=%2Fplans%2Fsurprise",
      "/notifications/read-all, /notifications?tab=jos%C3%A9&x=1, /auth/login?redirect=%2Fnotifications%3Ftab%3Djos%25C3%25A9%26x%3D1",
      "/admin/users, /admin/users/new, /admin/login?redirect=%2Fadmin%2Fusers%2Fnew",
    }
  )
  public void withoutASessionItOffersToSignInAndComeBack(String action, String page, String login)
    throws Exception {
    String html = rejected(submit(action, page));

    assertThat(html, containsString(SESSION_CLOSED));
    assertThat(html, containsString("href=\"" + login + "\""));
  }

  /** La que se mandó no se puede abrir, y la de otro sitio no es un lugar al que volver. */
  @ParameterizedTest
  @ValueSource(
    strings = {
      "http://otro-sitio.com/plans",
      "http://localhost/plans/00000000-0000-0000-0000-000000000000/clone",
      "http://localhost/plans/join",
      "http://localhost//otro-sitio.com",
      "no es una url",
    }
  )
  public void aPageThatCannotBeOpenedIsNotReturnedTo(String referer) throws Exception {
    String html = rejected(page(post("/plans")).header("Referer", referer));

    assertThat(html, containsString(SESSION_CLOSED));
    assertThat(html, containsString("href=\"/auth/login\""));
    assertThat(html, not(containsString("/auth/login?redirect=")));
  }

  // --- La sesión sigue, la página no ---

  @Test
  public void stillSignedInItOffersToOpenThePageAgain() throws Exception {
    String html = rejected(submit("/profile", "/profile?tab=1").with(user(USER)));

    assertThat(html, containsString(OLD_PAGE));
    assertThat(html, containsString("href=\"/profile?tab=1\""));
    assertThat(html, not(containsString(SESSION_CLOSED)));
  }

  @Test
  public void signingInTwiceContinuesWhereItWasGoing() throws Exception {
    String html = rejected(
      submit("/auth/validate-login", "/auth/login")
        .param("redirect", "/plans/calendar")
        .with(user(USER))
    );

    assertThat(html, containsString("Ya iniciaste sesión"));
    assertThat(html, containsString("href=\"/plans/calendar\""));
  }

  // --- Los forms públicos ---

  @ParameterizedTest
  @CsvSource(
    {
      "/auth/validate-login, /auth/login",
      "/auth/register, /auth/register",
      "/auth/recover, /auth/forgot-password",
      "/admin/validate-login, /admin/login",
    }
  )
  public void aPublicFormIsOpenedAgainWithItsDestination(String action, String form)
    throws Exception {
    String html = rejected(submit(action, form).param("redirect", "/plans/calendar"));

    assertThat(html, containsString(OLD_PAGE));
    assertThat(html, containsString("href=\"" + form + "?redirect=%2Fplans%2Fcalendar\""));
    assertThat(html, not(containsString(SESSION_CLOSED)));
  }

  @Test
  public void theLoginComesBackWithTheEmailAndNeverThePassword() throws Exception {
    MockHttpSession session = new MockHttpSession();
    String html = rejected(
      submit("/auth/validate-login", "/auth/login")
        .session(session)
        .param("username", USER)
        .param("password", PASSWORD)
    );
    assertThat(html, not(containsString(PASSWORD)));

    mvc
      .perform(get("/auth/login").session(session))
      .andExpect(content().string(containsString("value=\"" + USER + "\"")));
  }

  @Test
  public void aNewPasswordAsksToOpenTheMailedLinkAgain() throws Exception {
    String html = rejected(
      submit("/auth/reset-password", "/auth/reset-password").param("newPassword", PASSWORD)
    );

    assertThat(html, containsString("La contraseña no cambió"));
    assertThat(html, containsString("href=\"/auth/forgot-password\""));
    assertThat(html, not(containsString(PASSWORD)));
  }

  // --- Cerrar sesión ---

  @Test
  public void signingOutWithoutASessionSaysItWasAlreadyClosed() throws Exception {
    assertThat(
      rejected(submit("/auth/logout", "/plans")),
      containsString("Tu sesión ya estaba cerrada")
    );
    assertThat(
      rejected(submit("/admin/logout", "/admin/home")),
      containsString("href=\"/admin/login\"")
    );
  }

  @Test
  public void signingOutFromAnOldPageStillEndsUpSignedOut() throws Exception {
    MockHttpSession session = logIn();
    String html = rejected(submit("/auth/logout", "/plans").session(session));

    assertThat(html, containsString("Todavía no saliste"));
    assertThat(html, containsString("id=\"sign-out-again\""));
    String token = html.replaceAll(
      "(?s).*id=\"sign-out-again\".*?name=\"_csrf\" value=\"([^\"]+)\".*",
      "$1"
    );
    mvc
      .perform(post("/auth/logout").session(session).param("_csrf", token))
      .andExpect(redirectedUrl("/auth/login?logout=true"));
    assertThat(session.isInvalid(), is(true));
  }

  // --- Lo que no cambia ---

  /** El rechazo no hace nada: ni crea la cuenta ni guarda el cambio. */
  @Test
  public void nothingIsSaved() throws Exception {
    rejected(
      submit("/auth/register", "/auth/register")
        .param("firstName", "Eva")
        .param("lastName", "Nueva")
        .param("email", "vieja.nueva@test.com")
        .param("password", PASSWORD)
        .param("confirmPassword", PASSWORD)
    );

    assertThat(users.findByEmail("vieja.nueva@test.com").isPresent(), is(false));
  }

  /** lib/api.js reconoce la sesión vencida por la respuesta sin cuerpo: ese contrato sigue igual. */
  @Test
  public void aScriptStillGetsTheBareRefusal() throws Exception {
    for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
      page(post("/api/plans/00000000-0000-0000-0000-000000000000/places")),
      put("/plans/00000000-0000-0000-0000-000000000000/name").header("Sec-Fetch-Mode", "cors"),
      post("/plans").header("Accept", PAGE_ACCEPT).header("Sec-Fetch-Mode", "cors"),
      post("/plans").header("Accept", "*/*"),
    }) {
      mvc.perform(request).andExpect(status().isForbidden()).andExpect(content().string(""));
    }
  }

  // --- helpers ---

  private static MockHttpServletRequestBuilder submit(String action, String fromPage) {
    return page(post(action)).header("Referer", ORIGIN + fromPage);
  }

  private static MockHttpServletRequestBuilder page(MockHttpServletRequestBuilder request) {
    return request.header("Accept", PAGE_ACCEPT).header("Sec-Fetch-Mode", "navigate");
  }

  private String rejected(MockHttpServletRequestBuilder request) throws Exception {
    return mvc
      .perform(request)
      .andExpect(status().isForbidden())
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  private MockHttpSession logIn() throws Exception {
    return (MockHttpSession) mvc
      .perform(
        post("/auth/validate-login")
          .with(csrf())
          .param("username", USER)
          .param("password", PASSWORD)
      )
      .andReturn()
      .getRequest()
      .getSession();
  }
}
