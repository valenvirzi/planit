package com.valhalla.integration;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.language.LanguageFilter;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** En qué idioma sale cada página, y cómo se cambia. */
@WebIntegrationTest
public class LanguageTest {

  private static final String COOKIE = "planit-language";

  @Autowired
  private WebApplicationContext wac;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    this.mockMvc =
      MockMvcBuilders
        .webAppContextSetup(this.wac)
        .addFilters(new LanguageFilter())
        .apply(springSecurity())
        .build();
  }

  @ParameterizedTest
  @CsvSource(
    delimiter = '|',
    value = {
      "es-AR,es;q=0.9,en;q=0.8 | es | Iniciar sesión",
      "en-US,en;q=0.9          | en | Sign in",
      "pt-BR,es;q=0.5,en;q=0.3 | es | Iniciar sesión",
      "ja                      | en | Sign in",
    }
  )
  public void thePageFollowsTheBrowser(String accepted, String language, String title)
    throws Exception {
    this.mockMvc.perform(get("/auth/login").header("Accept-Language", accepted))
      .andExpect(status().isOk())
      .andExpect(content().string(containsString("lang=\"" + language + "\"")))
      .andExpect(content().string(containsString("<title>" + title + " - PlanIt</title>")));
  }

  /** Un bot que arma una vista previa no dice qué idioma habla. */
  @Test
  public void aRequestWithoutALanguageGetsTheDefaultOne() throws Exception {
    this.mockMvc.perform(get("/auth/login"))
      .andExpect(content().string(containsString("<title>Iniciar sesión - PlanIt</title>")));
  }

  @Test
  public void theChosenLanguageWinsOverTheBrowser() throws Exception {
    this.mockMvc.perform(
        get("/auth/login").header("Accept-Language", "es").cookie(new Cookie(COOKIE, "en"))
      )
      .andExpect(content().string(containsString("<title>Sign in - PlanIt</title>")));
  }

  @Test
  public void anUnknownChoiceIsIgnored() throws Exception {
    this.mockMvc.perform(
        get("/auth/login").header("Accept-Language", "es").cookie(new Cookie(COOKIE, "xx"))
      )
      .andExpect(content().string(containsString("<title>Iniciar sesión - PlanIt</title>")));
  }

  @Test
  public void choosingALanguageRemembersItAndGoesBackToThePage() throws Exception {
    this.mockMvc.perform(get("/language/en").param("redirect", "/for-you?q=museo"))
      .andExpect(status().isFound())
      .andExpect(redirectedUrl("/for-you?q=museo"))
      .andExpect(cookie().value(COOKIE, "en"))
      .andExpect(cookie().httpOnly(COOKIE, true))
      .andExpect(cookie().maxAge(COOKIE, 365 * 24 * 60 * 60));
  }

  @ParameterizedTest
  @CsvSource({ "https://otro-sitio.example", "//otro-sitio.example", "," })
  public void theWayBackNeverLeavesTheSite(String redirect) throws Exception {
    this.mockMvc.perform(get("/language/es").param("redirect", redirect))
      .andExpect(redirectedUrl("/"));
  }

  @Test
  public void aLanguageWeDoNotSpeakIsNotFound() throws Exception {
    this.mockMvc.perform(get("/language/fr"))
      .andExpect(status().isNotFound())
      .andExpect(cookie().doesNotExist(COOKIE));
  }

  @Test
  public void thePageOffersTheOtherLanguageAndReturnsHere() throws Exception {
    this.mockMvc.perform(get("/for-you?q=museo").header("Accept-Language", "en"))
      .andExpect(
        content().string(containsString("href=\"/language/es?redirect=/for-you?q%3Dmuseo\""))
      );
  }

  @Test
  public void theFormErrorsAreInTheSameLanguage() throws Exception {
    this.mockMvc.perform(
        post("/auth/register").header("Accept-Language", "en").with(csrf()).param("password", "123")
      )
      .andExpect(
        content()
          .string(
            allOf(
              containsString("Enter your first name"),
              containsString("Your password needs at least 8 characters"),
              not(containsString("Ingresá"))
            )
          )
      );
  }

  /** La dibuja un filtro de seguridad, antes de que Spring MVC sepa el idioma. */
  @Test
  public void aPageDrawnByTheSecurityFiltersAlsoFollowsTheLanguage() throws Exception {
    this.mockMvc.perform(
        post("/auth/register").header("Sec-Fetch-Mode", "navigate").header("Accept-Language", "en")
      )
      .andExpect(status().isForbidden())
      .andExpect(content().string(containsString("lang=\"en\"")))
      .andExpect(content().string(containsString("Skip to content")));
  }
}
