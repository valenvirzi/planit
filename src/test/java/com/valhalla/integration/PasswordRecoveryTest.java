package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.valhalla.config.MutableClock;
import com.valhalla.domain.plan.PlanDiscovery;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.domain.user.UserService;
import com.valhalla.infrastructure.email.RecordingPasswordResetNotifier;
import com.valhalla.infrastructure.user.RecoverPasswordService;
import com.valhalla.presentation.shared.LoginRedirects;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Recovery by mail, from the request to the new password. Scenarios R-01..R-19 of 08-AUT. */
@WebIntegrationTest
public class PasswordRecoveryTest {

  private static final String LOGIN = "/auth/login";
  private static final String FORGOT = "/auth/forgot-password";
  private static final String RECOVER = "/auth/recover";
  private static final String RESET = "/auth/reset-password";
  private static final String LOGIN_AFTER_RESET = "/auth/login?reset=true";
  private static final String RESET_VIEW = "pages/auth/user/reset-password";
  private static final String EXPIRED_VIEW = "pages/auth/user/reset-link-expired";
  private static final String OLD_PASSWORD = "la-anterior";
  private static final String NEW_PASSWORD = "la-nueva-clave";
  private static final String PLAN_PATH = "/plans/01a2ac0e-d742-7071-81c7-47679d421e61/public";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private UserService userService;

  @Autowired
  private UserRepository users;

  @Autowired
  private RecoverPasswordService recovery;

  @Autowired
  private RecordingPasswordResetNotifier mailbox;

  @Autowired
  private MutableClock clock;

  private MockMvc mvc;
  private String email;

  @BeforeEach
  public void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    email = createUser("USER");
  }

  @AfterEach
  public void resetClock() {
    clock.reset();
  }

  // --- Pedir el link ---

  @Test
  public void theLinkGoesToTheMailAndNeverToThePage() throws Exception {
    String html = html(requestLink(email).andExpect(status().isOk()));

    assertThat(mailbox.linksFor(email), hasSize(1));
    assertThat(mailbox.linksFor(email).getFirst().validity(), is(Duration.ofMinutes(30)));
    assertThat(html, not(containsString(mailbox.lastTokenFor(email))));
    logIn(email, OLD_PASSWORD).andExpect(redirectedUrl(LoginRedirects.USER_LANDING));
  }

  @Test
  public void everyWellFormedEmailGetsTheSameAnswer() throws Exception {
    String unknown = uniqueEmail();
    String inactive = createUser("USER");
    userService.deactivate(idOf(inactive));

    String known = sentPage(email);

    assertThat(known, containsString("Si hay una cuenta con ese correo, te mandamos un link"));
    assertThat(sentPage(unknown), is(known));
    assertThat(sentPage(inactive), is(known));
    assertThat("asking twice reads the same", sentPage(email), is(known));
    assertThat(mailbox.linksFor(unknown), is(empty()));
    assertThat(mailbox.linksFor(inactive), is(empty()));
  }

  @Test
  public void aMalformedEmailIsStillAFieldError() throws Exception {
    requestLink("no-es-un-correo")
      .andExpect(status().isOk())
      .andExpect(view().name("pages/auth/user/forgot-password"))
      .andExpect(content().string(containsString("Ingresá un correo válido")));
  }

  @Test
  public void oneMailPerMinuteAndTheFirstLinkStaysAlive() throws Exception {
    requestLink(email);
    requestLink(email);
    assertThat(mailbox.linksFor(email), hasSize(1));
    assertThat(recovery.accountOf(mailbox.lastTokenFor(email)).isPresent(), is(true));

    clock.advance(Duration.ofSeconds(61));
    requestLink(email);
    assertThat(mailbox.linksFor(email), hasSize(2));
  }

  @Test
  public void askingAgainRetiresThePreviousLink() throws Exception {
    String first = issueToken();
    clock.advance(Duration.ofSeconds(61));
    String second = issueToken();

    openLink(first, new MockHttpSession()).andExpect(view().name(EXPIRED_VIEW));
    openLink(second, new MockHttpSession()).andExpect(view().name(RESET_VIEW));
  }

  /** La cuenta de la plataforma no tiene acceso propio, así que tampoco lo recupera. */
  @Test
  public void thePlatformAccountGetsNoLink() throws Exception {
    if (users.findByEmail(PlanDiscovery.PLANIT_EMAIL).isEmpty()) {
      userService.create(PlanDiscovery.PLANIT_EMAIL, OLD_PASSWORD, "ADMIN", "PlanIt", "App");
    }

    requestLink(PlanDiscovery.PLANIT_EMAIL).andExpect(status().isOk());

    assertThat(mailbox.linksFor(PlanDiscovery.PLANIT_EMAIL), is(empty()));
  }

  // --- Abrir el link ---

  /** El token pasa a la sesión y la dirección queda limpia: no va al historial ni a un form. */
  @Test
  public void openingTheLinkCleansTheAddressAndSpendsNothing() throws Exception {
    String token = issueToken();
    MockHttpSession session = new MockHttpSession();

    mvc
      .perform(get(RESET).param("token", token).session(session))
      .andExpect(redirectedUrl(RESET))
      .andExpect(header().string("Referrer-Policy", "no-referrer"))
      .andExpect(header().string("Cache-Control", "no-store"));
    String html = html(
      mvc
        .perform(get(RESET).session(session))
        .andExpect(status().isOk())
        .andExpect(view().name(RESET_VIEW))
        .andExpect(header().string("Referrer-Policy", "no-referrer"))
        .andExpect(header().string("Cache-Control", "no-store"))
    );

    assertThat(html, not(containsString(token)));
    assertThat("the page names the account", html, containsString(email));
    assertThat("opening it signs nobody in", isSignedIn(session), is(false));
    openLink(token, new MockHttpSession()).andExpect(view().name(RESET_VIEW));
    logIn(email, OLD_PASSWORD).andExpect(redirectedUrl(LoginRedirects.USER_LANDING));
  }

  @Test
  public void anExpiredLinkSaysSoAndOffersAnother() throws Exception {
    String token = issueToken();
    clock.advance(Duration.ofMinutes(30));

    openLink(token, new MockHttpSession())
      .andExpect(status().isGone())
      .andExpect(view().name(EXPIRED_VIEW))
      .andExpect(header().string("Referrer-Policy", "no-referrer"))
      .andExpect(content().string(containsString("Este link venció o ya se usó")))
      .andExpect(content().string(containsString("href=\"" + FORGOT + "\"")));
    assertThat(recovery.resetPassword(token, NEW_PASSWORD), is(false));
    logIn(email, OLD_PASSWORD).andExpect(redirectedUrl(LoginRedirects.USER_LANDING));
  }

  @Test
  public void aLinkLastsItsWholeHalfHour() throws Exception {
    String token = issueToken();
    clock.advance(Duration.ofMinutes(29));

    openLink(token, new MockHttpSession()).andExpect(view().name(RESET_VIEW));
  }

  @Test
  public void aTamperedOrMissingLinkLooksLikeAnExpiredOne() throws Exception {
    String token = issueToken();

    openLink(token.substring(1) + "x", new MockHttpSession())
      .andExpect(status().isGone())
      .andExpect(view().name(EXPIRED_VIEW));
    mvc.perform(get(RESET)).andExpect(status().isGone()).andExpect(view().name(EXPIRED_VIEW));
  }

  @Test
  public void theLinkDiesWhenTheAccountChangesSomewhereElse() throws Exception {
    UUID id = idOf(email);
    String token = issueToken();
    userService.deactivate(id);
    openLink(token, new MockHttpSession()).andExpect(view().name(EXPIRED_VIEW));
    assertThat("a deactivated account", recovery.resetPassword(token, NEW_PASSWORD), is(false));

    userService.activate(id);
    clock.advance(Duration.ofMinutes(2));
    token = issueToken();
    userService.changePassword(id, OLD_PASSWORD, "otra-desde-el-perfil");
    openLink(token, new MockHttpSession()).andExpect(view().name(EXPIRED_VIEW));

    clock.advance(Duration.ofMinutes(2));
    token = issueToken();
    userService.update(id, "nuevo-" + email, "USER", "Ana", "Perez");
    openLink(token, new MockHttpSession()).andExpect(view().name(EXPIRED_VIEW));
  }

  // --- Elegir la contraseña ---

  @Test
  public void theNewPasswordWorksAndTheOldOneStops() throws Exception {
    choose(sessionWithLink(issueToken()), NEW_PASSWORD, NEW_PASSWORD)
      .andExpect(redirectedUrl(LOGIN_AFTER_RESET));

    mvc
      .perform(get(LOGIN).param("reset", "true"))
      .andExpect(content().string(containsString("Cambiaste tu contraseña")));
    logIn(email, OLD_PASSWORD).andExpect(redirectedUrl("/auth/login?error=true"));
    logIn(email, NEW_PASSWORD).andExpect(redirectedUrl(LoginRedirects.USER_LANDING));
    assertThat(mailbox.changesFor(email), is(1L));
  }

  @Test
  public void anAdministratorRecoversTheSameWay() throws Exception {
    email = createUser("ADMIN");

    choose(sessionWithLink(issueToken()), NEW_PASSWORD, NEW_PASSWORD)
      .andExpect(redirectedUrl(LOGIN_AFTER_RESET));

    logIn(email, NEW_PASSWORD).andExpect(redirectedUrl("/admin/home"));
  }

  @Test
  public void aRejectedPasswordExplainsItselfAndKeepsTheLinkAlive() throws Exception {
    MockHttpSession session = sessionWithLink(issueToken());

    choose(session, "corta12", "corta12")
      .andExpect(view().name(RESET_VIEW))
      .andExpect(header().string("Referrer-Policy", "no-referrer"))
      .andExpect(content().string(containsString("al menos 8 caracteres")))
      .andExpect(content().string(containsString(email)));
    choose(session, NEW_PASSWORD, "otra-distinta")
      .andExpect(view().name(RESET_VIEW))
      .andExpect(content().string(containsString("Las contraseñas no coinciden")))
      .andExpect(content().string(not(containsString(NEW_PASSWORD))));
    // BCrypt llega hasta 72 bytes, y una "ñ" ocupa dos.
    choose(session, "ñ".repeat(37), "ñ".repeat(37))
      .andExpect(view().name(RESET_VIEW))
      .andExpect(content().string(containsString("demasiado larga")));

    choose(session, NEW_PASSWORD, NEW_PASSWORD).andExpect(redirectedUrl(LOGIN_AFTER_RESET));
  }

  @Test
  public void aSecondTabFindsTheLinkUsed() throws Exception {
    String token = issueToken();
    MockHttpSession first = sessionWithLink(token);
    MockHttpSession second = sessionWithLink(token);

    choose(first, NEW_PASSWORD, NEW_PASSWORD).andExpect(redirectedUrl(LOGIN_AFTER_RESET));

    choose(second, "la-de-la-otra", "la-de-la-otra")
      .andExpect(status().isGone())
      .andExpect(view().name(EXPIRED_VIEW));
    choose(first, "la-de-la-otra", "la-de-la-otra")
      .andExpect(status().isGone())
      .andExpect(view().name(EXPIRED_VIEW));
    openLink(token, new MockHttpSession()).andExpect(status().isGone());
    logIn(email, NEW_PASSWORD).andExpect(redirectedUrl(LoginRedirects.USER_LANDING));
  }

  @Test
  public void twoUsesAtTheSameTimeHaveOneWinner() throws Exception {
    String token = issueToken();
    int attempts = 4;
    CyclicBarrier start = new CyclicBarrier(attempts);
    List<Callable<Boolean>> uses = new ArrayList<>();
    for (int attempt = 0; attempt < attempts; attempt++) {
      String password = "la-del-intento-" + attempt;
      uses.add(() -> {
        start.await();
        return recovery.resetPassword(token, password);
      });
    }

    int winners = 0;
    try (ExecutorService pool = Executors.newFixedThreadPool(attempts)) {
      for (Future<Boolean> use : pool.invokeAll(uses)) {
        winners += use.get() ? 1 : 0;
      }
    }

    assertThat(winners, is(1));
  }

  /** La que abrió un login y la que abrió el registro, que no pasa por el filtro de login. */
  @Test
  public void everyOpenSessionOfTheAccountIsClosed() throws Exception {
    MockHttpSession byLogin = new MockHttpSession();
    mvc.perform(loginRequest(email, OLD_PASSWORD).session(byLogin));
    assertThat(isSignedIn(byLogin), is(true));
    recovery.resetPassword(issueToken(), NEW_PASSWORD);
    assertThat(isSignedIn(byLogin), is(false));

    email = uniqueEmail();
    MockHttpSession byRegistration = new MockHttpSession();
    mvc.perform(
      post("/auth/register")
        .session(byRegistration)
        .with(csrf())
        .param("firstName", "Ana")
        .param("lastName", "Perez")
        .param("email", email)
        .param("password", OLD_PASSWORD)
        .param("confirmPassword", OLD_PASSWORD)
    );
    assertThat(isSignedIn(byRegistration), is(true));
    recovery.resetPassword(issueToken(), NEW_PASSWORD);
    assertThat(isSignedIn(byRegistration), is(false));
  }

  @Test
  public void somebodyElsesSessionStaysOpen() throws Exception {
    String other = createUser("USER");
    MockHttpSession otherSession = new MockHttpSession();
    mvc.perform(loginRequest(other, OLD_PASSWORD).session(otherSession));

    recovery.resetPassword(issueToken(), NEW_PASSWORD);

    assertThat(isSignedIn(otherSession), is(true));
  }

  /** Con la sesión todavía viva en ese navegador también se termina en el login. */
  @Test
  public void aSignedInPersonLandsOnTheLoginToo() throws Exception {
    MockHttpSession session = new MockHttpSession();
    mvc.perform(loginRequest(email, OLD_PASSWORD).session(session));
    openLink(issueToken(), session).andExpect(view().name(RESET_VIEW));

    choose(session, NEW_PASSWORD, NEW_PASSWORD).andExpect(redirectedUrl(LOGIN_AFTER_RESET));

    assertThat(session.isInvalid(), is(true));
  }

  @Test
  public void aUserWithAPendingLinkCanBeDeleted() throws Exception {
    String token = issueToken();

    userService.delete(idOf(email));

    assertThat(users.findByEmail(email).isEmpty(), is(true));
    assertThat(recovery.accountOf(token).isEmpty(), is(true));
  }

  @Test
  public void theFormsNeedTheirCsrfToken() throws Exception {
    mvc.perform(post(RECOVER).param("email", email)).andExpect(status().isForbidden());
    mvc.perform(post(RESET).param("newPassword", NEW_PASSWORD)).andExpect(status().isForbidden());
  }

  // --- El destino ---

  @Test
  public void theDestinationSurvivesTheDetour() throws Exception {
    String onward = "?redirect=" + PLAN_PATH + "\"";
    assertThat(
      html(mvc.perform(get(LOGIN).param("redirect", PLAN_PATH))),
      containsString(FORGOT + onward)
    );
    assertThat(
      html(mvc.perform(get(FORGOT).param("redirect", PLAN_PATH))),
      containsString("name=\"redirect\" value=\"" + PLAN_PATH + "\"")
    );
    String sent = html(
      mvc.perform(post(RECOVER).with(csrf()).param("email", email).param("redirect", PLAN_PATH))
    )
      .replaceAll("\\s+", " ");
    assertThat(sent, containsString("id=\"back-to-login\" href=\"" + LOGIN + onward));
    assertThat(sent, containsString("id=\"ask-again\" href=\"" + FORGOT + onward));
  }

  @Test
  public void anExternalDestinationIsDropped() throws Exception {
    assertThat(
      html(mvc.perform(get(FORGOT).param("redirect", "//otro-sitio.com"))),
      not(containsString("otro-sitio.com"))
    );
  }

  // --- helpers ---

  private String createUser(String role) {
    String address = uniqueEmail();
    userService.create(address, OLD_PASSWORD, role, "Ana", "Perez");
    return address;
  }

  private static String uniqueEmail() {
    return "rec-" + UUID.randomUUID().toString().substring(0, 13) + "@unlam.edu.ar";
  }

  private UUID idOf(String address) {
    return users.findByEmail(address).orElseThrow().getId();
  }

  private ResultActions requestLink(String address) throws Exception {
    return mvc.perform(post(RECOVER).with(csrf()).param("email", address));
  }

  private String issueToken() {
    recovery.requestLink(email);
    return mailbox.lastTokenFor(email);
  }

  /** The answer without what changes on its own: the CSRF token and the address just typed. */
  private String sentPage(String address) throws Exception {
    return html(requestLink(address).andExpect(status().isOk()))
      .replace(address, "<correo>")
      .replaceAll("(name=\"_csrf\" (?:content|value)=\")[^\"]+", "$1");
  }

  /** Follows the link as a browser does, through the redirect that cleans the address. */
  private ResultActions openLink(String token, MockHttpSession session) throws Exception {
    mvc.perform(get(RESET).param("token", token).session(session));
    return mvc.perform(get(RESET).session(session));
  }

  private MockHttpSession sessionWithLink(String token) throws Exception {
    MockHttpSession session = new MockHttpSession();
    openLink(token, session).andExpect(view().name(RESET_VIEW));
    return session;
  }

  private ResultActions choose(MockHttpSession session, String password, String confirmation)
    throws Exception {
    return mvc.perform(
      post(RESET)
        .session(session)
        .with(csrf())
        .param("newPassword", password)
        .param("confirmPassword", confirmation)
    );
  }

  private ResultActions logIn(String address, String password) throws Exception {
    return mvc.perform(loginRequest(address, password));
  }

  private static MockHttpServletRequestBuilder loginRequest(String address, String password) {
    return post("/auth/validate-login")
      .with(csrf())
      .param("username", address)
      .param("password", password);
  }

  /** /plans renders only for a live session: without one it redirects or is cut short. */
  private boolean isSignedIn(MockHttpSession session) throws Exception {
    return (mvc.perform(get("/plans").session(session)).andReturn().getModelAndView() != null);
  }

  private static String html(ResultActions actions) throws Exception {
    return actions.andReturn().getResponse().getContentAsString();
  }
}
