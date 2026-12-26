package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;

import com.microsoft.playwright.Page;
import com.valhalla.e2e.views.ForgotPasswordPage;
import com.valhalla.e2e.views.LoginPage;
import com.valhalla.e2e.views.RegisterPage;
import com.valhalla.e2e.views.ResetPasswordPage;
import com.valhalla.e2e.views.WebPage;
import com.valhalla.presentation.shared.LoginRedirects;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Browser coverage of the public auth flow. Scenario ids E-01..E-11 of docs/specs/08-AUT.md.
 *
 * <p>E2eBase wipes the database before each test, so the single admin seed is all that exists
 * beforehand and a fixed email per test cannot collide with a previous run.
 */
public class UserAuthViewE2E extends E2eBase {

  private static final String EMAIL = "aut.registrado@unlam.edu.ar";
  private static final String PASSWORD = Arrange.PASSWORD;
  private static final String FIRST_NAME = "Ana";
  private static final String LAST_NAME = "Perez";
  private static final String WRONG_PASSWORD = "no-es-la-clave";
  private static final String SHORT_PASSWORD = "1234567";
  private static final String UNKNOWN_EMAIL = "nadie@unlam.edu.ar";
  private static final String NEW_PASSWORD = "la-nueva-clave";
  private static final String PROTECTED_PAGE = "/plans/calendar";
  private static final String RESET_PATH = "/auth/reset-password";
  private static final String TOKEN = "token-conocido-solo-por-el-e2e";
  private static final String EXPIRED_LINK = "Este link venció o ya se usó";
  private static final String SENT_MESSAGE =
    "Si hay una cuenta con ese correo, te mandamos un link";

  @Test
  void shouldRegisterAndLandSignedInOnTheExplorePage() throws MalformedURLException {
    givenUserRegisters(EMAIL, PASSWORD);

    // The navbar is one fragment shared by both chains, so its brand is covered once on the admin
    // login page. What has no counterpart there is the signed-in half of the fragment, which only
    // renders once a session exists — and registration is what has to open that session, without
    // a second trip through the login form.
    WebPage landing = new WebPage(page);
    assertThat(
      "the authenticated navbar shows the initial of the real first name",
      landing.getNavbarAvatarInitial(),
      is("A")
    );
    // Naming the whole set, not just the presence of the items: the navbar used to offer a
    // "Planes" link to /plans, which had no controller. It rendered fine, so no other assertion
    // could see the difference between a live item and a 404 waiting to be clicked. PlanController
    // landed in 03-PLN, so the plans link belongs back in the set and now has somewhere to resolve
    // to; su label pasó de "Plans" a "Mis planes" cuando el navbar dejó de mezclar idiomas. The
    // catalog link arrived with the map feature in 03-PLC and resolves to /explore: ahora dice
    // "Explorar lugares", que es el único destino que se llama así. "Planes públicos" resuelve a
    // /for-you, el feed que es home del usuario (visible con y sin sesión) y la misma ruta que el
    // hero llama igual; cuando el feed pasó a mostrar solo planes ajenos el label fue "Para vos" y
    // volvió a "Planes públicos" para que la ruta tenga un solo nombre en toda la página.
    // [PROF+THEME] El toggle "Cambiar
    // tema" vive en el navbar con sesión iniciada (form POST a /profile/theme): su sr-only lo hace
    // el último item del set.
    assertThat(
      "the authenticated navbar offers only items that resolve",
      landing.getNavbarItems(),
      contains("PlanIt", "Planes públicos", "Explorar lugares", "Mis planes", "A", "Cambiar tema")
    );
  }

  @Test
  void shouldLandOnTheUserLandingWhenTheRedirectIsTheSiteRoot() throws MalformedURLException {
    givenASignedOutUser();

    // El navbar de la landing arma /auth/login?redirect=/: el form de login reenvía ese valor
    // en el POST y el success handler lo tiene que tratar como "sin destino" (aterrizar en /
    // dejaría al USER en la home del sitio en vez del feed "Para vos", LoginRedirects.afterLogin).
    LoginPage loginPage = new LoginPage(page, "/auth/login?redirect=/");
    loginPage.typeEmail(EMAIL);
    loginPage.typePassword(PASSWORD);
    loginPage.clickSignIn();

    thenShouldBeOnPath(LoginRedirects.USER_LANDING);
  }

  @Test
  void shouldChooseANewPasswordFromTheMailedLink() throws MalformedURLException {
    givenASignedOutUser();
    arrange().signInAs(EMAIL);
    Page otherDevice = page;
    newContext();

    ForgotPasswordPage forgotPasswordPage = new ForgotPasswordPage(page);
    forgotPasswordPage.typeEmail(EMAIL);
    forgotPasswordPage.clickRecover();
    assertThat(forgotPasswordPage.getSentMessage(), containsString(SENT_MESSAGE));

    ResetDatabase.seedPasswordReset(EMAIL, TOKEN);
    ResetPasswordPage resetPage = new ResetPasswordPage(page, TOKEN);
    assertThat("the address no longer carries the token", page.url(), endsWith(RESET_PATH));
    assertThat(resetPage.getDescription(), containsString(EMAIL));
    resetPage.choosePassword(NEW_PASSWORD, "otra-distinta");
    assertThat(resetPage.getFieldError(), is("Las contraseñas no coinciden"));
    resetPage.choosePassword(NEW_PASSWORD, NEW_PASSWORD);

    thenShouldBeOnPath("/auth/login");
    assertThat(
      page.locator("p.notice--ok").textContent(),
      containsString("Cambiaste tu contraseña")
    );
    otherDevice.navigate(WebPage.serverUrl() + PROTECTED_PAGE);
    assertThat(
      "the session of the other device is closed, and its login page says why",
      otherDevice.locator("#session-closed").textContent(),
      containsString("Tu sesión se cerró en este navegador")
    );
    otherDevice.fill("#email", EMAIL);
    otherDevice.fill("#password", NEW_PASSWORD);
    otherDevice.click("#btn-login");
    otherDevice.waitForURL("**" + PROTECTED_PAGE);
    givenUserSignsInWith(EMAIL, NEW_PASSWORD);
    thenShouldBeOnPath(LoginRedirects.USER_LANDING);
  }

  @Test
  void shouldOfferAnotherLinkWhenTheOneOpenedWasAlreadyUsed() throws MalformedURLException {
    givenASignedOutUser();
    ResetDatabase.seedPasswordReset(EMAIL, TOKEN);
    ResetPasswordPage otherTab = new ResetPasswordPage(context.newPage(), TOKEN);
    new ResetPasswordPage(page, TOKEN).choosePassword(NEW_PASSWORD, NEW_PASSWORD);
    thenShouldBeOnPath("/auth/login");

    otherTab.choosePassword("la-de-la-otra-pestaña", "la-de-la-otra-pestaña");
    assertThat(otherTab.getHeading(), is(EXPIRED_LINK));

    ResetPasswordPage openedAgain = new ResetPasswordPage(page, TOKEN);
    assertThat(openedAgain.getHeading(), is(EXPIRED_LINK));
    openedAgain.clickAskAgain();
    thenShouldBeOnPath("/auth/forgot-password");
  }

  @Test
  void shouldSignOutAndReturnToLogin() throws MalformedURLException {
    arrange().registerUser(FIRST_NAME, LAST_NAME, EMAIL);
    // The constructor navigates, and /auth/login bounces a live session back to USER_LANDING: the
    // page object ends up on the navbar that carries the Logout button, and stays on the browser
    // the logout notice will render in.
    LoginPage loginPage = new LoginPage(page, "/auth/login");

    loginPage.clickLogout();

    // Asserting the notice, not just the path: the logout redirect carries ?logout=true, and a
    // path-only assertion would also pass on a page that never rendered the signed-out state.
    assertThat(
      "the session-gone notice only renders on a completed logout",
      loginPage.getLogoutNotice(),
      containsString("Cerraste sesión")
    );
    thenShouldBeOnPath("/auth/login");
  }

  @Test
  void shouldTellTheUserTheEmailIsAlreadyRegistered() throws MalformedURLException {
    givenASignedOutUser();

    RegisterPage registerPage = new RegisterPage(page, "/auth/register?redirect=" + PROTECTED_PAGE);
    registerPage.typeFirstName(FIRST_NAME);
    registerPage.typeLastName(LAST_NAME);
    registerPage.typeEmail(EMAIL);
    registerPage.typePassword(PASSWORD);
    registerPage.typeConfirmPassword(PASSWORD);
    registerPage.clickRegister();

    assertThat(registerPage.getErrorMessage(), containsString("Ese correo ya está registrado."));
    thenShouldBeOnPath("/auth/register");
    thenTheFocusIsOn("email");
    assertThat("las contraseñas no vuelven", page.inputValue("#password"), is(""));

    page.click("p.alert a:has-text('Iniciá sesión con ese correo')");
    thenShouldBeOnPath("/auth/login");
    assertThat("la dirección no lleva el correo", page.url(), not(containsString("unlam")));
    assertThat(page.inputValue("#email"), is(EMAIL));
    thenTheFocusIsOn("password");
    page.fill("#password", PASSWORD);
    page.click("#btn-login");
    thenShouldBeOnPath(PROTECTED_PAGE);
  }

  @Test
  void shouldWarnAboutPasswordsThatDoNotMatchBeforeSending() throws MalformedURLException {
    AtomicInteger sent = new AtomicInteger();
    page.onRequest(request -> {
      if ("POST".equals(request.method())) sent.incrementAndGet();
    });
    RegisterPage registerPage = new RegisterPage(page);
    registerPage.typeFirstName(FIRST_NAME);
    registerPage.typeLastName(LAST_NAME);
    registerPage.typeEmail(EMAIL);
    registerPage.typePassword(PASSWORD);
    registerPage.typeConfirmPassword(WRONG_PASSWORD);
    registerPage.clickRegister();

    assertThat(registerPage.getFieldError(), is("Las contraseñas no coinciden"));
    thenTheFocusIsOn("confirmPassword");
    assertThat("no salió ningún envío", sent.get(), is(0));
    assertThat("lo escrito sigue ahí", page.inputValue("#password"), is(PASSWORD));

    registerPage.typeConfirmPassword(PASSWORD);
    assertThat(page.locator("#confirmPassword-error").isVisible(), is(false));
    assertThat(page.getAttribute("#confirmPassword", "aria-invalid"), is("false"));
    registerPage.clickRegister();
    thenShouldBeOnPath(LoginRedirects.USER_LANDING);
  }

  @Test
  void shouldRejectAPasswordShorterThanEightCharacters() throws MalformedURLException {
    RegisterPage registerPage = new RegisterPage(page);
    registerPage.typeFirstName(FIRST_NAME);
    registerPage.typeLastName(LAST_NAME);
    registerPage.typeEmail(EMAIL);
    registerPage.typePassword(SHORT_PASSWORD);
    registerPage.typeConfirmPassword(SHORT_PASSWORD);
    registerPage.clickRegister();

    assertThat(
      "the DTO owns the minimum length, not a minlength attribute",
      registerPage.getFieldError(),
      containsString("al menos 8 caracteres")
    );
    thenShouldBeOnPath("/auth/register");
    thenTheFocusIsOn("password");
  }

  @Test
  void shouldNotSendAMalformedEmailToTheServer() throws MalformedURLException {
    RegisterPage registerPage = new RegisterPage(page);
    registerPage.typeFirstName(FIRST_NAME);
    registerPage.typeLastName(LAST_NAME);
    registerPage.typeEmail("not-an-email");
    registerPage.typePassword(PASSWORD);
    registerPage.typeConfirmPassword(PASSWORD);
    registerPage.clickRegister();

    assertThat(
      "type=email makes the browser block the submit, so the DTO's @Email never sees it",
      registerPage.isEmailRejectedByBrowser(),
      is(true)
    );
    thenShouldBeOnPath("/auth/register");
  }

  @Test
  void shouldTellTheUserTheCredentialsAreWrong() throws MalformedURLException {
    givenASignedOutUser();

    LoginPage loginPage = givenUserSignsInWith(EMAIL, WRONG_PASSWORD);

    // Read the alert before the path: the locator auto-waits, which removes the race between the
    // failed-login redirect and the assertion. Reusing the instance matters — the alert is keyed
    // off ?error=true, so re-navigating to /auth/login would drop it.
    assertThat(loginPage.getErrorMessage(), containsString("inválidos"));
    thenShouldBeOnPath("/auth/login");
    assertThat(page.inputValue("#email"), is(EMAIL));
    assertThat("la dirección no lleva el correo", page.url(), not(containsString("unlam")));
    thenTheFocusIsOn("password");
  }

  @Test
  void shouldAnswerTheSameWhenTheEmailHasNoAccount() throws MalformedURLException {
    ForgotPasswordPage forgotPasswordPage = new ForgotPasswordPage(page);
    forgotPasswordPage.typeEmail(UNKNOWN_EMAIL);
    forgotPasswordPage.clickRecover();

    assertThat(forgotPasswordPage.getSentMessage(), containsString(SENT_MESSAGE));
    // The recover handler returns the view without redirecting, so the browser stays on the POST
    // target. That is what a user sees; asserting /auth/forgot-password here would encode a
    // redirect the app does not do.
    thenShouldBeOnPath("/auth/recover");
  }

  @Test
  void shouldReturnToTheProtectedPageAfterSigningUpAndAfterSigningIn()
    throws MalformedURLException {
    open(PROTECTED_PAGE);
    thenShouldBeOnPath("/auth/login");
    page.click("main a:has-text('Registrate acá')");
    page.waitForSelector("#btn-register");
    page.fill("#firstName", FIRST_NAME);
    page.fill("#lastName", LAST_NAME);
    page.fill("#email", EMAIL);
    page.fill("#password", PASSWORD);
    page.fill("#confirmPassword", PASSWORD);
    page.click("#btn-register");
    thenShouldBeOnPath(PROTECTED_PAGE);

    newContext();
    open(PROTECTED_PAGE);
    thenShouldBeOnPath("/auth/login");
    page.fill("#email", EMAIL);
    page.fill("#password", PASSWORD);
    page.click("#btn-login");
    thenShouldBeOnPath(PROTECTED_PAGE);
  }

  // --- steps ---

  private void givenUserRegisters(String email, String password) throws MalformedURLException {
    RegisterPage registerPage = new RegisterPage(page);
    registerPage.typeFirstName(FIRST_NAME);
    registerPage.typeLastName(LAST_NAME);
    registerPage.typeEmail(email);
    registerPage.typePassword(password);
    registerPage.typeConfirmPassword(password);
    registerPage.clickRegister();

    // Registrarse deja la sesión abierta: el mismo redirect que haría un login normal, sin pasar
    // por el formulario de login (AC-01).
    thenShouldBeOnPath(LoginRedirects.USER_LANDING);
  }

  /**
   * An account whose session is not in this browser: registering opens one, and it would swallow
   * the sign-in or the recovery the test is about.
   */
  private void givenASignedOutUser() {
    arrange().registerUser(FIRST_NAME, LAST_NAME, EMAIL);
    newContext();
  }

  /** Hands the page back so a caller can keep driving the page the sign-in left it on. */
  private LoginPage givenUserSignsInWith(String email, String password) {
    LoginPage loginPage = new LoginPage(page, "/auth/login");
    loginPage.typeEmail(email);
    loginPage.typePassword(password);
    loginPage.clickSignIn();
    return loginPage;
  }

  /** El foco llega al levantarse el escudo de la primera carga (layouts/base.html). */
  private void thenTheFocusIsOn(String id) {
    page.waitForFunction("id => document.activeElement?.id === id", id);
  }

  private void thenShouldBeOnPath(String path) throws MalformedURLException {
    new WebPage(page).waitForPath(path);
    URL url = URI.create(page.url()).toURL();
    assertThat(
      "expected to land on " + path + " but landed on " + url,
      url.getPath(),
      is(matchesPattern("^" + Pattern.quote(path) + "(?:;jsessionid=[^/\\s]+)?$"))
    );
  }
}
