package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.user.UserService;
import com.valhalla.presentation.shared.LoginRedirects;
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
 * [AUT] AC-14: quien no es admin y abre una dirección del panel termina en el feed y lee por qué. Se
 * sigue el pedido hasta la página de llegada, con la misma sesión, como lo hace el navegador.
 */
@WebIntegrationTest
@Transactional
public class AdminAreaNoticeTest {

  private static final String PAGE_ACCEPT =
    "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8";
  private static final String USER = "sin.panel@test.com";
  private static final String ADMIN = "con.panel@test.com";
  private static final String NOTICE = "Esa sección no está disponible para tu cuenta.";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private UserService userService;

  private MockMvc mvc;
  private MockHttpSession session;

  @BeforeEach
  public void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    userService.create(USER, "password123", "USER", "Ana", "Perez");
    userService.create(ADMIN, "password123", "ADMIN", "Eva", "Gomez");
    session = new MockHttpSession();
  }

  /** La respuesta es la misma exista o no la dirección: el aviso no cuenta qué hay en el panel. */
  @ParameterizedTest
  @ValueSource(
    strings = {
      "/admin/home",
      "/admin/users",
      "/admin/plans?page=2",
      "/admin/plans/00000000-0000-0000-0000-000000000000/edit",
      "/admin/esto-no-existe",
      "/admin",
    }
  )
  public void anAddressOfThePanelLandsOnTheFeedWithTheNotice(String address) throws Exception {
    mvc
      .perform(opens(get(address)).with(user(USER)))
      .andExpect(status().isFound())
      .andExpect(redirectedUrl(LoginRedirects.USER_LANDING));

    assertThat(feed(), containsString(toastWith(NOTICE)));
  }

  @Test
  public void theNoticeIsShownOnce() throws Exception {
    mvc.perform(opens(get("/admin/users")).with(user(USER)));
    feed();

    assertThat("al recargar ya no está", feed(), not(containsString(NOTICE)));
  }

  @Test
  public void aFormSentToThePanelGetsTheSameAnswer() throws Exception {
    mvc
      .perform(opens(post("/admin/users")).with(user(USER)).with(csrf()))
      .andExpect(redirectedUrl(LoginRedirects.USER_LANDING));

    assertThat(feed(), containsString(NOTICE));
  }

  /** Lo que pide un script no es una página que alguien esté por leer: no deja un aviso para después. */
  @Test
  public void aScriptLeavesNoNoticeBehind() throws Exception {
    mvc
      .perform(
        get("/admin/users").session(session).header("Sec-Fetch-Mode", "cors").with(user(USER))
      )
      .andExpect(redirectedUrl(LoginRedirects.USER_LANDING));

    assertThat(feed(), not(containsString(NOTICE)));
  }

  @Test
  public void aScriptWithAnOldTokenKeepsItsPlainRefusal() throws Exception {
    mvc
      .perform(
        post("/admin/users").session(session).header("Sec-Fetch-Mode", "cors").with(user(USER))
      )
      .andExpect(status().isForbidden());

    assertThat(feed(), not(containsString(NOTICE)));
  }

  /** Un admin en las páginas de acceso vuelve a su panel como siempre, sin aviso. */
  @Test
  public void anAdminOnTheAccessPagesReadsNoNotice() throws Exception {
    mvc
      .perform(opens(get("/auth/register")).with(user(ADMIN).roles("ADMIN")))
      .andExpect(redirectedUrl("/admin/home"));

    String home = mvc
      .perform(get("/admin/home").session(session).with(user(ADMIN).roles("ADMIN")))
      .andReturn()
      .getResponse()
      .getContentAsString();
    assertThat(home, not(containsString(NOTICE)));
    assertThat(feed(), not(containsString(NOTICE)));
  }

  @Test
  public void aGuestIsStillAskedToSignIn() throws Exception {
    mvc.perform(opens(get("/admin/users"))).andExpect(redirectedUrlPattern("**/admin/login?**"));

    String feed = mvc
      .perform(get("/for-you").session(session))
      .andReturn()
      .getResponse()
      .getContentAsString();
    assertThat(feed, not(containsString(NOTICE)));
  }

  private MockHttpServletRequestBuilder opens(MockHttpServletRequestBuilder request) {
    return request.session(session).header("Accept", PAGE_ACCEPT);
  }

  private String feed() throws Exception {
    return mvc
      .perform(get(LoginRedirects.USER_LANDING).session(session).with(user(USER)))
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  private static String toastWith(String message) {
    return "<span hidden data-toast>" + message + "</span>";
  }
}
