package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.domain.user.UserService;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * [LOG] AC-13 y AC-19: una cuenta puede estar abierta en varios dispositivos a la vez, y cambiar su
 * contraseña, su correo o su rol cierra las sesiones que ya no corresponden. Escenarios I-35..I-42 de
 * 01-LOG.
 */
@WebIntegrationTest
@Transactional
public class AccountSessionsTest {

  private static final String USER = "varios.user@test.com";
  private static final String OTHER = "varios.otra@test.com";
  private static final String ADMIN = "varios.admin@test.com";
  private static final String PASSWORD = "password123";
  private static final String NEW_PASSWORD = "otra-clave-9";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private UserRepository users;

  @Autowired
  private UserService userService;

  private MockMvc mvc;

  @BeforeEach
  public void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    userService.create(USER, PASSWORD, "USER", "Ana", "Perez");
    userService.create(OTHER, PASSWORD, "USER", "Eva", "Perez");
    userService.create(ADMIN, PASSWORD, "ADMIN", "Ada", "Perez");
  }

  // --- Varios dispositivos ---

  @Test
  public void aNewLoginLeavesTheOtherDevicesSignedIn() throws Exception {
    MockHttpSession phone = logIn(USER, PASSWORD);
    MockHttpSession laptop = logIn(USER, PASSWORD);
    MockHttpSession library = logIn(USER, PASSWORD);

    assertThat(isSignedIn(phone), is(true));
    assertThat(isSignedIn(laptop), is(true));
    assertThat(isSignedIn(library), is(true));
  }

  @Test
  public void theAdminLoginAllowsSeveralDevicesToo() throws Exception {
    MockHttpSession phone = adminLogIn(ADMIN, PASSWORD);
    MockHttpSession laptop = adminLogIn(ADMIN, PASSWORD);

    mvc.perform(get("/admin/users").session(phone)).andExpect(status().isOk());
    mvc.perform(get("/admin/users").session(laptop)).andExpect(status().isOk());
  }

  // --- Cambiar la propia contraseña ---

  @Test
  public void changingYourPasswordClosesTheOtherDevicesOnly() throws Exception {
    MockHttpSession phone = logIn(USER, PASSWORD);
    MockHttpSession laptop = logIn(USER, PASSWORD);
    MockHttpSession library = logIn(USER, PASSWORD);
    MockHttpSession somebodyElse = logIn(OTHER, PASSWORD);

    changePassword(phone, PASSWORD, NEW_PASSWORD);

    assertThat(isSignedIn(phone), is(true));
    assertThat(isSignedIn(laptop), is(false));
    assertThat(isSignedIn(library), is(false));
    assertThat(isSignedIn(somebodyElse), is(true));
  }

  /** La sesión que hizo el cambio se abrió con la contraseña anterior: tiene que poder cerrarse. */
  @Test
  public void theDeviceThatChangedItCanBeClosedLater() throws Exception {
    MockHttpSession phone = logIn(USER, PASSWORD);
    changePassword(phone, PASSWORD, NEW_PASSWORD);

    MockHttpSession laptop = logIn(USER, NEW_PASSWORD);
    changePassword(laptop, NEW_PASSWORD, "tercera-clave");

    assertThat(isSignedIn(phone), is(false));
    assertThat(isSignedIn(laptop), is(true));
  }

  @Test
  public void theSessionOpenedBySigningUpIsClosedLikeAnyOther() throws Exception {
    String email = "varios.nueva@test.com";
    MockHttpSession signedUp = sessionOf(
      post("/auth/register")
        .param("firstName", "Nora")
        .param("lastName", "Nueva")
        .param("email", email)
        .param("password", PASSWORD)
        .param("confirmPassword", PASSWORD)
    );
    MockHttpSession phone = logIn(email, PASSWORD);
    assertThat(isSignedIn(signedUp), is(true));

    changePassword(phone, PASSWORD, NEW_PASSWORD);

    assertThat(isSignedIn(signedUp), is(false));
  }

  @Test
  public void aRejectedChangeClosesNothing() throws Exception {
    MockHttpSession phone = logIn(USER, PASSWORD);
    MockHttpSession laptop = logIn(USER, PASSWORD);

    mvc
      .perform(passwordChange("no-es-esta", NEW_PASSWORD).session(phone))
      .andExpect(status().isOk());

    assertThat(isSignedIn(laptop), is(true));
  }

  // --- Lo que hace un admin ---

  @Test
  public void aPasswordSetByAnAdminClosesEveryDevice() throws Exception {
    MockHttpSession phone = logIn(USER, PASSWORD);
    MockHttpSession laptop = logIn(USER, PASSWORD);

    asAdmin(post("/admin/users/{id}/rotate-password", idOf(USER)));

    assertThat(isSignedIn(phone), is(false));
    assertThat(isSignedIn(laptop), is(false));
  }

  @Test
  public void aDeletedAccountIsClosedEverywhere() throws Exception {
    MockHttpSession phone = logIn(USER, PASSWORD);

    asAdmin(post("/admin/users/{id}/delete", idOf(USER)));

    assertThat(isSignedIn(phone), is(false));
  }

  /** El correo y el rol viven en la sesión: con los anteriores no sirve. */
  @Test
  public void aNewEmailOrRoleClosesEveryDevice() throws Exception {
    MockHttpSession phone = logIn(USER, PASSWORD);
    asAdmin(edit(USER, "varios.cambiado@test.com", "USER"));
    assertThat(isSignedIn(phone), is(false));

    MockHttpSession laptop = logIn(OTHER, PASSWORD);
    asAdmin(edit(OTHER, OTHER, "ADMIN"));
    assertThat(isSignedIn(laptop), is(false));
  }

  @Test
  public void editingOnlyTheNameClosesNothing() throws Exception {
    MockHttpSession phone = logIn(USER, PASSWORD);

    asAdmin(edit(USER, USER, "USER"));

    assertThat(isSignedIn(phone), is(true));
  }

  @Test
  public void anAdminWhoChangesTheirOwnPasswordStaysSignedIn() throws Exception {
    MockHttpSession here = adminLogIn(ADMIN, PASSWORD);
    MockHttpSession elsewhere = adminLogIn(ADMIN, PASSWORD);

    mvc
      .perform(post("/admin/users/{id}/rotate-password", idOf(ADMIN)).with(csrf()).session(here))
      .andExpect(redirectedUrl("/admin/users"));

    mvc.perform(get("/admin/users").session(here)).andExpect(status().isOk());
    assertThat(isSignedIn(elsewhere), is(false));
  }

  @Test
  public void anAdminWhoChangesTheirOwnEmailStaysSignedInWithTheNewOne() throws Exception {
    String newEmail = "varios.admin.nuevo@test.com";
    MockHttpSession here = adminLogIn(ADMIN, PASSWORD);
    MockHttpSession elsewhere = adminLogIn(ADMIN, PASSWORD);
    UUID id = idOf(ADMIN);

    mvc
      .perform(edit(ADMIN, newEmail, "ADMIN").with(csrf()).session(here))
      .andExpect(redirectedUrl("/admin/users"));

    mvc.perform(get("/profile").session(here)).andExpect(redirectedUrl("/profile/" + id));
    assertThat(isSignedIn(elsewhere), is(false));

    // Y la sesión que quedó se sigue pudiendo cerrar, ahora por el correo nuevo.
    asAdmin(post("/admin/users/{id}/rotate-password", id));
    assertThat(isSignedIn(here), is(false));
  }

  @Test
  public void closingAnAccountWithoutOpenSessionsJustWorks() throws Exception {
    asAdmin(post("/admin/users/{id}/rotate-password", idOf(USER)));
    asAdmin(post("/admin/users/{id}/delete", idOf(USER)));

    assertThat(users.findByEmail(USER).isPresent(), is(false));
  }

  // --- helpers ---

  private MockHttpSession logIn(String email, String password) throws Exception {
    return sessionOf(
      post("/auth/validate-login").param("username", email).param("password", password)
    );
  }

  private MockHttpSession adminLogIn(String email, String password) throws Exception {
    return sessionOf(
      post("/admin/validate-login").param("email", email).param("password", password)
    );
  }

  private MockHttpSession sessionOf(MockHttpServletRequestBuilder signIn) throws Exception {
    return (MockHttpSession) mvc
      .perform(signIn.with(csrf()))
      .andExpect(status().is3xxRedirection())
      .andReturn()
      .getRequest()
      .getSession();
  }

  private void changePassword(MockHttpSession session, String current, String next)
    throws Exception {
    String location = mvc
      .perform(passwordChange(current, next).session(session))
      .andReturn()
      .getResponse()
      .getRedirectedUrl();
    assertThat(location, containsString("?passwordChanged=true"));
  }

  private static MockHttpServletRequestBuilder passwordChange(String current, String next) {
    return post("/profile/change-password")
      .with(csrf())
      .param("currentPassword", current)
      .param("newPassword", next)
      .param("confirmPassword", next);
  }

  private void asAdmin(MockHttpServletRequestBuilder request) throws Exception {
    mvc
      .perform(request.with(csrf()).with(user("quien.administra@test.com").roles("ADMIN")))
      .andExpect(redirectedUrl("/admin/users"));
  }

  private MockHttpServletRequestBuilder edit(String email, String newEmail, String role) {
    return post("/admin/users/{id}", idOf(email))
      .param("email", newEmail)
      .param("role", role)
      .param("firstName", "Otro")
      .param("lastName", "Nombre");
  }

  private UUID idOf(String email) {
    User account = users.findByEmail(email).orElseThrow();
    return account.getId();
  }

  /** "Mis planes" se dibuja solo con una sesión viva: sin ella redirige antes. */
  private boolean isSignedIn(MockHttpSession session) throws Exception {
    return mvc.perform(get("/plans").session(session)).andReturn().getModelAndView() != null;
  }
}
