package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.domain.user.UserService;
import com.valhalla.infrastructure.security.UserSessions;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * [PVP] AC-21: el plan público avisa, una sola vez, que la sesión de este navegador terminó. No le
 * aparece a quien nunca la inició ni a quien salió con "Cerrar sesión". Escenarios I-21 e I-22.
 */
@WebIntegrationTest
@Transactional
public class ClosedSessionNoticeTest {

  private static final String USER = "aviso.user@test.com";
  private static final String PASSWORD = "password123";
  private static final String NOTICE = "id=\"session-closed\"";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private UserService userService;

  @Autowired
  private UserRepository users;

  @Autowired
  private PlanRepository plans;

  @Autowired
  private UserSessions userSessions;

  private MockMvc mvc;
  private String planPath;
  private Browser browser;

  @BeforeEach
  public void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    userService.create(USER, PASSWORD, "USER", "Ana", "Perez");
    Plan plan = new Plan();
    plan.setName("Plan con link");
    plan.setShortCode("AVISO001");
    plan.setIsPublic(true);
    plan.setAdministrator(users.findByEmail(USER).orElseThrow());
    planPath = "/plans/" + plans.save(plan).getId() + "/public";
    browser = new Browser();
  }

  @Test
  public void aSessionClosedFromOutsideIsExplainedOnce() throws Exception {
    signIn();
    assertThat(browser.open(planPath), not(containsString(NOTICE)));

    userSessions.closeAllOf(USER);

    String html = browser.open(planPath);
    assertThat(html, containsString(NOTICE));
    assertThat(html, containsString("href=\"/auth/login?redirect=" + planPath + "\""));
    assertThat(browser.open(planPath), not(containsString(NOTICE)));
  }

  @Test
  public void aSessionThatTimedOutIsExplainedToo() throws Exception {
    signIn();
    browser.forgetSession();

    assertThat(browser.open(planPath), containsString(NOTICE));
  }

  @Test
  public void theSessionOpenedBySigningUpCountsToo() throws Exception {
    browser.send(
      post("/auth/register")
        .param("firstName", "Eva")
        .param("lastName", "Nueva")
        .param("email", "aviso.nueva@test.com")
        .param("password", PASSWORD)
        .param("confirmPassword", PASSWORD)
    );
    browser.forgetSession();

    assertThat(browser.open(planPath), containsString(NOTICE));
  }

  @Test
  public void aGuestWhoseSessionEndedSeesNothing() throws Exception {
    browser.open(planPath);
    browser.forgetSession();

    assertThat(browser.open(planPath), not(containsString(NOTICE)));
  }

  @Test
  public void afterSigningOutThereIsNothingToExplain() throws Exception {
    signIn();
    browser.send(post("/auth/logout"));

    assertThat(browser.open(planPath), not(containsString(NOTICE)));
  }

  /** El login ya lo explicó: el plan no lo repite. */
  @Test
  public void whatTheLoginExplainedIsNotRepeated() throws Exception {
    signIn();
    userSessions.closeAllOf(USER);

    assertThat(browser.open("/plans"), containsString(NOTICE));
    assertThat(browser.open(planPath), not(containsString(NOTICE)));
  }

  private void signIn() throws Exception {
    MvcResult result = browser.send(
      post("/auth/validate-login").param("username", USER).param("password", PASSWORD)
    );
    assertThat(result.getResponse().getStatus(), is(302));
  }

  /** Las cookies y la sesión van de un pedido al otro, como en un navegador. */
  private class Browser {

    private final Map<String, Cookie> cookies = new HashMap<>();
    private MockHttpSession session = new MockHttpSession();

    /** Abre una página siguiendo las redirecciones. */
    String open(String path) throws Exception {
      MvcResult result = send(get(java.net.URI.create(path)));
      while (result.getResponse().getRedirectedUrl() != null) {
        result = send(get(java.net.URI.create(result.getResponse().getRedirectedUrl())));
      }
      return result.getResponse().getContentAsString();
    }

    MvcResult send(MockHttpServletRequestBuilder request) throws Exception {
      if (session.isInvalid()) {
        session = new MockHttpSession();
      }
      request
        .session(session)
        .with(csrf())
        .header("Accept", "text/html,application/xhtml+xml")
        .header("Sec-Fetch-Mode", "navigate");
      if (!cookies.isEmpty()) {
        request.cookie(cookies.values().toArray(Cookie[]::new));
      }
      MvcResult result = mvc.perform(request).andReturn();
      for (Cookie cookie : result.getResponse().getCookies()) {
        if (cookie.getMaxAge() == 0) {
          cookies.remove(cookie.getName());
        } else {
          cookies.put(cookie.getName(), cookie);
        }
      }
      if (result.getRequest().getSession(false) instanceof MockHttpSession current) {
        session = current;
      }
      return result;
    }

    /** Lo que pasa cuando la sesión vence: el navegador no se entera y llega con otra. */
    void forgetSession() {
      session = new MockHttpSession();
    }
  }
}
