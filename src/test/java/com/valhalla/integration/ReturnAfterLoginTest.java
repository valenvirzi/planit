package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.login.LoginService;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.infrastructure.security.UserSessions;
import com.valhalla.presentation.shared.LoginRedirects;
import java.net.URI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Quien abre sin sesión una página protegida entra y llega a esa página. El destino viaja en el
 * mismo {@code redirect} que arman los links (SharedPlanLoginTest), y solo lo lleva la navegación a
 * una página: lo que pidió un script, un POST o una ruta que no se puede abrir va al login sin
 * vuelta. Escenarios I-27..I-33 de 08-AUT, e I-25..I-27 de 01-LOG.
 */
@WebIntegrationTest
@Transactional
public class ReturnAfterLoginTest {

  /** Lo que manda un navegador al abrir una página; ningún fetch de la app pide lo mismo. */
  private static final String PAGE_ACCEPT =
    "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";
  private static final String FETCH_MODE = "Sec-Fetch-Mode";
  private static final String ACCEPT = "Accept";
  private static final String REDIRECT = "redirect";
  private static final String PASSWORD = "secret123";
  private static final String USER = "vuelta.user@test.com";
  private static final String ADMIN = "vuelta.admin@test.com";
  private static final String LOGIN = "/auth/login";
  private static final String ADMIN_LOGIN = "/admin/login";
  private static final String SESSION_CLOSED = "id=\"session-closed\"";
  /** Editar un usuario: su dirección recibe el form, y la página se abre en otra. */
  private static final String ONLY_TAKES_FORMS =
    "/admin/users/00000000-0000-0000-0000-000000000000";
  private static final String ID = "00000000-0000-0000-0000-000000000000";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private LoginService loginService;

  @Autowired
  private UserRepository users;

  @Autowired
  private UserSessions userSessions;

  private MockMvc mvc;

  @BeforeEach
  public void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    loginService.register(USER, PASSWORD, "Ana", "Perez");
    loginService.register(ADMIN, PASSWORD, "Ada", "Admin");
    User admin = users.findByEmail(ADMIN).orElseThrow();
    admin.setRole("ADMIN");
    users.save(admin);
  }

  @ParameterizedTest
  @ValueSource(
    strings = {
      "/plans",
      "/plans/calendar",
      "/plans/calendar?month=2027-01&view=a%26b",
      "/plans?error=x",
      "/plans/" + ID + "/settings",
      "/profile",
      "/profile/change-password",
      "/notifications",
      "/users?q=jos%C3%A9",
    }
  )
  public void enteringReachesTheProtectedPageThatWasOpened(String page) throws Exception {
    String destination = destinationOf(locationOf(navigation(page)), LOGIN);

    assertThat(destination, is(page));
    mvc.perform(login(USER).param(REDIRECT, destination)).andExpect(redirectedUrl(page));
  }

  @Test
  public void theLoginPageThatOpensCarriesThePage() throws Exception {
    String login = locationOf(navigation("/plans/calendar"));

    mvc
      .perform(get(URI.create(login)))
      .andExpect(status().isOk())
      .andExpect(content().string(containsString(hiddenDestination("/plans/calendar"))))
      .andExpect(content().string(containsString("/auth/register?redirect=/plans/calendar")));
  }

  @Test
  public void signingUpFromThatLoginReachesThePageToo() throws Exception {
    mvc
      .perform(
        post("/auth/register")
          .with(csrf())
          .param("firstName", "Eva")
          .param("lastName", "Nueva")
          .param("email", "vuelta.nueva@test.com")
          .param("password", PASSWORD)
          .param("confirmPassword", PASSWORD)
          .param(REDIRECT, "/plans/calendar")
      )
      .andExpect(redirectedUrl("/plans/calendar"));
  }

  // --- Lo que no es abrir una página ---

  @ParameterizedTest
  @CsvSource(
    {
      "POST, /plans",
      "POST, /plans/surprise",
      "HEAD, /plans",
      "PUT, /plans/" + ID,
      "POST, /api/plans/" + ID + "/places",
      // Existen, pero no se pueden abrir: volver ahí sería entrar a una página de error.
      "GET, /plans/" + ID + "/clone",
      "GET, /notifications/read-all",
    }
  )
  public void onlyAPageThatOpensIsReturnedTo(String method, String path) throws Exception {
    String login = locationOf(
      request(HttpMethod.valueOf(method), path).with(csrf()).header(ACCEPT, PAGE_ACCEPT)
    );

    assertThat(login, endsWith(LOGIN));
  }

  @Test
  public void whatAScriptAsksForIsNotReturnedTo() throws Exception {
    MockHttpServletRequestBuilder fragment = get("/notifications?partial=true")
      .header(ACCEPT, "text/html");
    assertThat(locationOf(fragment), endsWith(LOGIN));

    MockHttpServletRequestBuilder fetch = get("/notifications?partial=true")
      .header(ACCEPT, PAGE_ACCEPT)
      .header(FETCH_MODE, "cors");
    assertThat(locationOf(fetch), endsWith(LOGIN));

    assertThat(locationOf(get("/notifications")), endsWith(LOGIN));
  }

  /** La misma regla que cualquier otro destino: si no es una ruta interna segura, no viaja. */
  @Test
  public void aPageWithAnUnsafeAddressIsNotReturnedTo() throws Exception {
    assertThat(locationOf(navigation("/plans?next=https://otro-sitio.com")), endsWith(LOGIN));
  }

  @Test
  public void aPageThatDoesNotExistStillAnswersNotFound() throws Exception {
    mvc.perform(navigation("/nope")).andExpect(status().isNotFound());
  }

  // --- El área de admin ---

  @Test
  public void anAdminReachesTheAdminPageThatWasOpened() throws Exception {
    String login = locationOf(navigation("/admin/plans?q=x"));
    assertThat(destinationOf(login, ADMIN_LOGIN), is("/admin/plans?q=x"));

    mvc
      .perform(get(URI.create(login)))
      .andExpect(status().isOk())
      .andExpect(content().string(containsString(hiddenDestination("/admin/plans?q=x"))));
    mvc
      .perform(adminLogin(ADMIN, PASSWORD).param(REDIRECT, "/admin/plans?q=x"))
      .andExpect(redirectedUrl("/admin/plans?q=x"));
  }

  @Test
  public void aFailedAdminLoginKeepsThePage() throws Exception {
    mvc
      .perform(adminLogin(ADMIN, "otra-clave").param(REDIRECT, "/admin/plans"))
      .andExpect(redirectedUrl("/admin/login?error=true&redirect=%2Fadmin%2Fplans"));
    mvc
      .perform(adminLogin(ADMIN, "otra-clave"))
      .andExpect(redirectedUrl("/admin/login?error=true"));
  }

  @Test
  public void withoutAPageTheAdminLandsOnTheAdminHome() throws Exception {
    mvc.perform(adminLogin(ADMIN, PASSWORD)).andExpect(redirectedUrl("/admin/home"));
    mvc.perform(login(ADMIN)).andExpect(redirectedUrl("/admin/home"));
  }

  /** Mandarlo ahí sería entrar y rebotar: va directo a su home, por cualquiera de los dos logins. */
  @Test
  public void someoneWhoIsNotAnAdminNeverGoesToTheAdminArea() throws Exception {
    for (String adminPage : new String[] { "/admin", "/admin/plans", "/admin?x=1" }) {
      mvc
        .perform(adminLogin(USER, PASSWORD).param(REDIRECT, adminPage))
        .andExpect(redirectedUrl(LoginRedirects.USER_LANDING));
      mvc
        .perform(login(USER).param(REDIRECT, adminPage))
        .andExpect(redirectedUrl(LoginRedirects.USER_LANDING));
    }
  }

  // --- La sesión que se cerró desde otro lado ---

  @Test
  public void aSessionClosedElsewhereExplainsItAtLoginAndKeepsThePage() throws Exception {
    MockHttpSession closed = closedSession(USER, login(USER));

    MvcResult repeated = mvc
      .perform(navigation("/plans/calendar?month=5").session(closed))
      .andExpect(redirectedUrl("/plans/calendar?month=5"))
      .andReturn();
    MockHttpSession guest = (MockHttpSession) repeated.getRequest().getSession();
    String loginPage = locationOf(navigation("/plans/calendar?month=5").session(guest));

    assertThat(destinationOf(loginPage, LOGIN), is("/plans/calendar?month=5"));
    mvc
      .perform(get(URI.create(loginPage)).session(guest))
      .andExpect(content().string(containsString(SESSION_CLOSED)));
    mvc
      .perform(get(LOGIN).session(guest))
      .andExpect(content().string(not(containsString(SESSION_CLOSED))));
  }

  @Test
  public void aClosedSessionStillOpensWhatIsPublic() throws Exception {
    MockHttpSession closed = closedSession(USER, login(USER));

    MvcResult repeated = mvc
      .perform(navigation("/for-you").session(closed))
      .andExpect(redirectedUrl("/for-you"))
      .andReturn();

    mvc
      .perform(navigation("/for-you").session((MockHttpSession) repeated.getRequest().getSession()))
      .andExpect(status().isOk());
  }

  @Test
  public void aFormSentFromAClosedSessionGoesToItsLogin() throws Exception {
    mvc
      .perform(post("/profile/theme").with(csrf()).session(closedSession(USER, login(USER))))
      .andExpect(redirectedUrl(LOGIN));

    MvcResult admin = mvc
      .perform(
        post("/admin/users").with(csrf()).session(closedSession(ADMIN, adminLogin(ADMIN, PASSWORD)))
      )
      .andExpect(redirectedUrl(ADMIN_LOGIN))
      .andReturn();
    mvc
      .perform(get(ADMIN_LOGIN).session((MockHttpSession) admin.getRequest().getSession()))
      .andExpect(content().string(containsString(SESSION_CLOSED)));
  }

  /** Lo que se mandó no se repite: se vuelve a la página del form, no a la dirección del POST. */
  @Test
  public void aFormSentFromAClosedSessionComesBackToItsPage() throws Exception {
    MockHttpServletRequestBuilder submit = fromPage(
      post("/profile/change-password"),
      "/profile/change-password?x=1"
    )
      .session(closedSession(USER, login(USER)));

    assertThat(destinationOf(locationOf(submit), LOGIN), is("/profile/change-password?x=1"));
  }

  /**
   * La página de la que salió el form la había dibujado otro envío (volvió con errores, o era un
   * aviso): su dirección solo recibe forms, así que no es un lugar al que volver.
   */
  @Test
  public void aFormSentFromAnAddressThatOnlyTakesFormsDoesNotComeBackToIt() throws Exception {
    MockHttpServletRequestBuilder edit = fromPage(post(ONLY_TAKES_FORMS), ONLY_TAKES_FORMS);
    MockHttpServletRequestBuilder join = fromPage(post("/profile/theme"), "/plans/join");

    mvc
      .perform(edit.session(closedSession(ADMIN, adminLogin(ADMIN, PASSWORD))))
      .andExpect(redirectedUrl(ADMIN_LOGIN));
    mvc.perform(join.session(closedSession(USER, login(USER)))).andExpect(redirectedUrl(LOGIN));
  }

  /** Quien vuelve a abrir una dirección así desde la barra tampoco la encuentra. */
  @Test
  public void aClosedSessionDoesNotRepeatAnAddressThatOnlyTakesForms() throws Exception {
    mvc
      .perform(
        navigation(ONLY_TAKES_FORMS).session(closedSession(ADMIN, adminLogin(ADMIN, PASSWORD)))
      )
      .andExpect(redirectedUrl(ADMIN_LOGIN));
    mvc
      .perform(navigation("/auth/recover").session(closedSession(USER, login(USER))))
      .andExpect(redirectedUrl(LOGIN));
  }

  /** Lo que no atiende un controller se pide de nuevo: un archivo, una página que no existe. */
  @Test
  public void aClosedSessionStillRepeatsWhatNoControllerServes() throws Exception {
    for (String path : new String[] { "/css/brand.css", "/no-existe" }) {
      mvc
        .perform(navigation(path).session(closedSession(USER, login(USER))))
        .andExpect(redirectedUrl(path));
    }
  }

  /** El pedido de un script sigue la redirección hasta el login, pero esa página no la ve nadie. */
  @Test
  public void aScriptDoesNotUseUpTheExplanation() throws Exception {
    MvcResult closed = mvc
      .perform(
        get("/notifications?partial=true")
          .header(FETCH_MODE, "cors")
          .session(closedSession(USER, login(USER)))
      )
      .andReturn();
    MockHttpSession guest = (MockHttpSession) closed.getRequest().getSession();

    mvc
      .perform(get(LOGIN).session(guest).header(FETCH_MODE, "cors"))
      .andExpect(content().string(not(containsString(SESSION_CLOSED))));
    mvc
      .perform(navigation(LOGIN).session(guest))
      .andExpect(content().string(containsString(SESSION_CLOSED)));
  }

  // --- helpers ---

  /** Una sesión abierta que después se cierra desde afuera, como al cambiar la contraseña. */
  private MockHttpSession closedSession(String email, MockHttpServletRequestBuilder login)
    throws Exception {
    MockHttpSession session = (MockHttpSession) mvc
      .perform(login)
      .andReturn()
      .getRequest()
      .getSession();
    userSessions.closeAllOf(email);
    return session;
  }

  private static MockHttpServletRequestBuilder fromPage(
    MockHttpServletRequestBuilder submit,
    String page
  ) {
    return submit
      .with(csrf())
      .header(ACCEPT, PAGE_ACCEPT)
      .header(FETCH_MODE, "navigate")
      .header("Referer", "http://localhost" + page);
  }

  private static MockHttpServletRequestBuilder navigation(String page) {
    return get(URI.create(page)).header(ACCEPT, PAGE_ACCEPT).header(FETCH_MODE, "navigate");
  }

  private static MockHttpServletRequestBuilder login(String email) {
    return post("/auth/validate-login")
      .with(csrf())
      .param("username", email)
      .param("password", PASSWORD);
  }

  private static MockHttpServletRequestBuilder adminLogin(String email, String password) {
    return post("/admin/validate-login")
      .with(csrf())
      .param("email", email)
      .param("password", password);
  }

  private String locationOf(MockHttpServletRequestBuilder request) throws Exception {
    return mvc
      .perform(request)
      .andExpect(status().is3xxRedirection())
      .andReturn()
      .getResponse()
      .getRedirectedUrl();
  }

  /** El {@code redirect} tal como lo lee el servidor: un solo parámetro, ya decodificado. */
  private static String destinationOf(String location, String loginPage) {
    URI uri = URI.create(location);
    assertThat(uri.getPath(), is(loginPage));
    var query = UriComponentsBuilder.fromUri(uri).build().getQueryParams();
    assertThat(query.keySet(), is(java.util.Set.of(REDIRECT)));
    return java.net.URLDecoder.decode(
      query.getFirst(REDIRECT),
      java.nio.charset.StandardCharsets.UTF_8
    );
  }

  private static String hiddenDestination(String path) {
    return "<input type=\"hidden\" name=\"redirect\" value=\"" + path + "\">";
  }
}
