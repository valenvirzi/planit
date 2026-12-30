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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.presentation.shared.LoginRedirects;
import java.time.LocalDate;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * El camino de quien recibe el link de un plan y no tiene sesión: el destino y la acción elegida
 * viajan por login y registro, las dos páginas dicen por qué está ahí, y al volver el plan ofrece
 * terminar lo que había elegido.
 */
@WebIntegrationTest
@Transactional
public class SharedPlanLoginTest {

  private static final String OWNER = "owner.link@test.com";
  private static final String MEMBER = "member.link@test.com";
  private static final String GUEST = "guest.link@test.com";
  private static final String PUBLIC_NAME = "Milonga del link";
  private static final String PRIVATE_NAME = "Asado reservado del link";
  private static final String PRIVATE_NOTICE = "Este plan es privado.";
  private static final String NOTICE_ID = "id=\"plan-notice\"";
  private static final String JOIN_QUESTION = "¿Te sumás a este plan?";
  private static final String CLONE_QUESTION = "¿Querés clonar este plan?";
  private static final String LOGIN = "/auth/login";
  private static final String REGISTER = "/auth/register";
  private static final String REDIRECT = "redirect";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private UserRepository users;

  @Autowired
  private PlanRepository plans;

  private MockMvc mvc;
  private User guest;
  private Plan publicPlan;
  private Plan privatePlan;

  @BeforeEach
  public void setUp() {
    mvc =
      MockMvcBuilders
        .webAppContextSetup(context)
        .apply(springSecurity())
        .defaultRequest(Visiting.buenosAires())
        .build();
    User owner = createUser(OWNER);
    User member = createUser(MEMBER);
    guest = createUser(GUEST);
    publicPlan = createPlan(owner, member, PUBLIC_NAME, "LINKPUB1", true);
    privatePlan = createPlan(owner, member, PRIVATE_NAME, "LINKPRI1", false);
  }

  // --- El destino viaja ---

  @Test
  public void theLoginPageCarriesTheDestinationToTheFormAndToBothRegisterLinks() throws Exception {
    String html = html(get(LOGIN).param(REDIRECT, joinPath()));

    assertThat(html, containsString(hiddenDestination(joinPath())));
    // Dos veces: el "Registrate acá" de la página y el "Crear cuenta gratis" del navbar.
    assertThat(count(html, "href=\"" + REGISTER + "?redirect=" + encodedJoinPath() + "\""), is(2));
  }

  @Test
  public void theRegisterPageCarriesTheDestinationToTheFormAndToBothLoginLinks() throws Exception {
    String html = html(get(REGISTER).param(REDIRECT, joinPath()));

    assertThat(html, containsString(hiddenDestination(joinPath())));
    assertThat(count(html, "href=\"" + LOGIN + "?redirect=" + encodedJoinPath() + "\""), is(2));
  }

  @Test
  public void theNavbarOffersToRegisterWithoutLosingThePage() throws Exception {
    String html = html(get(publicPath()));

    assertThat(html, containsString("href=\"" + REGISTER + "?redirect=" + publicPath() + "\""));
  }

  @Test
  public void registeringLandsOnTheDestination() throws Exception {
    mvc
      .perform(registration("nueva.link@test.com").param(REDIRECT, joinPath()))
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl(joinPath()));
  }

  @Test
  public void aValidationErrorKeepsTheDestinationAndTheReason() throws Exception {
    String html = html(
      registration("nueva.link@test.com", "otra-clave").param(REDIRECT, joinPath())
    );

    assertThat(html, containsString("Las contraseñas no coinciden"));
    assertThat(html, containsString(hiddenDestination(joinPath())));
    assertThat(html, containsString(PUBLIC_NAME));
  }

  @Test
  public void aDuplicateEmailKeepsTheDestinationAndTheReason() throws Exception {
    String html = html(registration(GUEST).param(REDIRECT, joinPath()));

    assertThat(html, containsString("Ese correo ya está registrado."));
    assertThat(html, containsString(hiddenDestination(joinPath())));
    assertThat(html, containsString(PUBLIC_NAME));
  }

  /** El aviso ofrece entrar con ese correo: la página de login lo trae escrito, sin llevarlo en el link. */
  @Test
  public void aDuplicateEmailOffersToSignInWithIt() throws Exception {
    MockHttpSession session = new MockHttpSession();
    String html = html(registration(GUEST).session(session).param(REDIRECT, joinPath()));
    String link = LOGIN + "?redirect=" + encodedJoinPath();
    assertThat(html, containsString("href=\"" + link + "\""));
    assertThat(html.replaceAll("\\s+", " "), containsString("Iniciá sesión con ese correo</a>"));
    assertThat(html, containsString("aria-describedby=\"register-error\""));

    String login = html(get(LOGIN).session(session).param(REDIRECT, joinPath()));
    assertThat(login, containsString("value=\"" + GUEST + "\""));
    assertThat(login, containsString(hiddenDestination(joinPath())));
  }

  /** El destino trae su propio query string: el reintento lo recibe entero, no cortado en el "?". */
  @Test
  public void aFailedLoginKeepsTheDestinationWithItsAction() throws Exception {
    mvc
      .perform(
        post("/auth/validate-login")
          .with(csrf())
          .param("username", GUEST)
          .param("password", "wrong-password")
          .param(REDIRECT, joinPath())
      )
      .andExpect(
        redirectedUrl(
          "/auth/login?error=true&redirect=%2Fplans%2F" +
          publicPlan.getId() +
          "%2Fpublic%3Fintent%3Djoin"
        )
      );
  }

  @ParameterizedTest
  @ValueSource(
    strings = {
      "https://otro-sitio.com/plans",
      "//otro-sitio.com",
      "/\\otro-sitio.com",
      "/\t/otro-sitio.com",
      "javascript:alert(1)",
      "plans",
    }
  )
  public void aDestinationOutsideTheSiteIsDroppedInEveryHop(String unsafe) throws Exception {
    for (String page : new String[] { LOGIN, REGISTER }) {
      String html = html(get(page).param(REDIRECT, unsafe));
      assertThat(html, not(containsString("name=\"redirect\"")));
      assertThat(html, not(containsString(LOGIN + "?redirect=")));
      assertThat(html, not(containsString(REGISTER + "?redirect=")));
    }
    String rejected = html(registration(GUEST).param(REDIRECT, unsafe));
    assertThat(rejected, not(containsString("name=\"redirect\"")));

    mvc
      .perform(registration("nueva.link@test.com").param(REDIRECT, unsafe))
      .andExpect(redirectedUrl(LoginRedirects.USER_LANDING));
  }

  // --- Por qué está acá ---

  @ParameterizedTest
  @ValueSource(strings = { LOGIN, REGISTER })
  public void aPublicPlanIsNamedWithWhatHappensNext(String page) throws Exception {
    String join = html(get(page).param(REDIRECT, joinPath()));
    assertThat(join, containsString(NOTICE_ID));
    assertThat(join, containsString("para sumarte a <strong>" + PUBLIC_NAME + "</strong>"));
    assertThat(join, not(containsString(PRIVATE_NOTICE)));

    String clone = html(get(page).param(REDIRECT, publicPath() + "?intent=clone"));
    assertThat(clone, containsString("para clonar <strong>" + PUBLIC_NAME + "</strong>"));

    String visit = html(get(page).param(REDIRECT, publicPath()));
    assertThat(visit, containsString("Al entrar volvés a <strong>" + PUBLIC_NAME + "</strong>"));
  }

  @ParameterizedTest
  @ValueSource(strings = { LOGIN, REGISTER })
  public void aPrivatePlanIsExplainedWithoutRevealingAnything(String page) throws Exception {
    for (String destination : new String[] { privatePath(), privatePath() + "?intent=join" }) {
      String html = html(get(page).param(REDIRECT, destination));

      assertThat(html, containsString(PRIVATE_NOTICE));
      assertThat(html, containsString("pedir acceso"));
      assertThat(html, not(containsString(PRIVATE_NAME)));
      assertThat(html, not(containsString(OWNER)));
      assertThat(html, not(containsString("LINKPRI1")));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = { LOGIN, REGISTER })
  public void anUnknownPlanOrAnotherPageShowsNoNotice(String page) throws Exception {
    String unknown = "/plans/" + UUID.randomUUID() + "/public";
    for (String destination : new String[] { unknown, "/plans/abc/public", "/explore" }) {
      assertThat(html(get(page).param(REDIRECT, destination)), not(containsString(NOTICE_ID)));
    }
  }

  // --- La vuelta al plan ---

  @Test
  public void theGuestButtonsCarryTheChosenAction() throws Exception {
    String html = html(get(publicPath()));

    String login = "href=\"" + LOGIN + "?redirect=" + publicPath() + "?intent%3D";
    assertThat(html, containsString(login + "join\""));
    assertThat(html, containsString(login + "clone\""));
  }

  @Test
  public void theFeedCloneCarriesThePlanAndTheAction() throws Exception {
    assertThat(
      html(get("/for-you")),
      containsString("href=\"" + LOGIN + "?redirect=" + publicPath() + "?intent%3Dclone\"")
    );
  }

  @Test
  public void comingBackOffersTheChosenActionWithoutRunningIt() throws Exception {
    String joinForm = "action=\"/plans/join\"";
    String cloneForm = "action=\"/plans/" + publicPlan.getId() + "/clone\"";

    String join = html(get(joinPath()).with(user(GUEST)));
    assertThat(join, containsString(JOIN_QUESTION));
    assertThat(join, not(containsString(CLONE_QUESTION)));
    assertThat(count(join, joinForm), is(1));
    assertThat(count(join, cloneForm), is(1));

    String clone = html(get(publicPath()).param("intent", "clone").with(user(GUEST)));
    assertThat(clone, containsString(CLONE_QUESTION));
    assertThat(clone, not(containsString(JOIN_QUESTION)));
    assertThat(count(clone, joinForm), is(1));
    assertThat(count(clone, cloneForm), is(1));

    assertThat(plans.findById(publicPlan.getId()).orElseThrow().isParticipant(GUEST), is(false));
    assertThat(plans.findByAdministratorId(guest.getId()).isEmpty(), is(true));
  }

  @Test
  public void theReturnNoticeIsOnlyForWhoCanStillAct() throws Exception {
    for (String intent : new String[] { "join", "clone" }) {
      MockHttpServletRequestBuilder request = get(publicPath()).param("intent", intent);
      assertThat(html(request), not(containsString("data-return-notice")));
      assertThat(
        html(get(publicPath()).param("intent", intent).with(user(OWNER))),
        not(containsString("data-return-notice"))
      );
      assertThat(
        html(get(publicPath()).param("intent", intent).with(user(MEMBER))),
        not(containsString("data-return-notice"))
      );
    }
  }

  @ParameterizedTest
  @ValueSource(strings = { "", "JOIN", "leave", "<script>x</script>" })
  public void anyOtherActionShowsNoNotice(String intent) throws Exception {
    String html = html(get(publicPath()).param("intent", intent).with(user(GUEST)));

    assertThat(html, not(containsString("data-return-notice")));
    assertThat(html, not(containsString("<script>x</script>")));
    assertThat(html, containsString("action=\"/plans/join\""));
    assertThat(html, containsString("action=\"/plans/" + publicPlan.getId() + "/clone\""));
  }

  @Test
  public void pastPlanMarksItselfPastPromotesCloneAndRefusesJoin() throws Exception {
    publicPlan.setEventDate(LocalDate.now().minusDays(2));
    plans.save(publicPlan);

    String guestHtml = html(get(publicPath()).with(user(GUEST)));
    assertThat(guestHtml, containsString("Ya pasó"));
    assertThat(guestHtml, not(containsString("action=\"/plans/join\"")));
    assertThat(guestHtml, containsString("action=\"/plans/" + publicPlan.getId() + "/clone\""));

    String anonHtml = html(get(publicPath()));
    assertThat(anonHtml, containsString("Ya pasó"));
    assertThat(anonHtml, not(containsString("intent%3Djoin")));
    assertThat(anonHtml, containsString("intent%3Dclone"));

    mvc
      .perform(
        post("/plans/join")
          .with(csrf())
          .with(user(GUEST))
          .param("shortCode", publicPlan.getShortCode())
      )
      .andExpect(redirectedUrl("/plans"))
      .andExpect(
        org.springframework.test.web.servlet.result.MockMvcResultMatchers
          .flash()
          .attributeExists("error")
      );
    assertThat(plans.findById(publicPlan.getId()).orElseThrow().isParticipant(GUEST), is(false));
  }

  // --- helpers ---

  private String publicPath() {
    return "/plans/" + publicPlan.getId() + "/public";
  }

  private String privatePath() {
    return "/plans/" + privatePlan.getId() + "/public";
  }

  private String joinPath() {
    return publicPath() + "?intent=join";
  }

  /** Cómo escribe Thymeleaf el destino dentro de otro query string: el "=" interno va escapado. */
  private String encodedJoinPath() {
    return publicPath() + "?intent%3Djoin";
  }

  private static String hiddenDestination(String path) {
    return "<input type=\"hidden\" name=\"redirect\" value=\"" + path + "\">";
  }

  private static int count(String text, String part) {
    return text.split(Pattern.quote(part), -1).length - 1;
  }

  private MockHttpServletRequestBuilder registration(String email) {
    return registration(email, "secret123");
  }

  private MockHttpServletRequestBuilder registration(String email, String confirmation) {
    return post(REGISTER)
      .with(csrf())
      .param("firstName", "Ana")
      .param("lastName", "Perez")
      .param("email", email)
      .param("password", "secret123")
      .param("confirmPassword", confirmation);
  }

  private String html(MockHttpServletRequestBuilder request) throws Exception {
    return mvc
      .perform(request)
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  private User createUser(String email) {
    User user = new User();
    user.setEmail(email);
    user.setPassword("irrelevante");
    user.setRole("USER");
    user.setActive(true);
    users.save(user);
    return user;
  }

  private Plan createPlan(User owner, User member, String name, String code, boolean isPublic) {
    Plan plan = new Plan();
    plan.setName(name);
    plan.setShortCode(code);
    plan.setAdministrator(owner);
    plan.getParticipants().add(member);
    plan.setIsPublic(isPublic);
    return plans.save(plan);
  }
}
