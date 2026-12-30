package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valhalla.domain.login.LoginService;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDiscovery;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.language.LanguageFilter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@WebIntegrationTest
public class LandingPageIntegrationTest {

  private static final String USER_EMAIL = "landing.it@unlam.edu.ar";

  @Autowired
  private WebApplicationContext wac;

  @Autowired
  private LoginService loginService;

  @Autowired
  private UserRepository userRepository;

  @Autowired
  private PlaceRepository placeRepository;

  @Autowired
  private PlanService planService;

  private MockMvc mockMvc;

  @BeforeEach
  public void setUp() {
    mockMvc =
      MockMvcBuilders
        .webAppContextSetup(wac)
        .defaultRequest(Visiting.buenosAires())
        .apply(springSecurity())
        .build();
    registerIfMissing(USER_EMAIL);
  }

  @Test
  public void shouldRenderClearLandingCopyWithoutHardcodedDarkModeDividerLeak() throws Exception {
    mockMvc
      .perform(get("/"))
      .andExpect(status().isOk())
      .andExpect(view().name("pages/landing"))
      .andExpect(content().string(not(containsString("Un sábado en Recoleta"))))
      .andExpect(content().string(not(containsString("El museo abre a las 10"))))
      .andExpect(content().string(not(containsString("md:divide-gray-200"))))
      .andExpect(content().string(containsString("landing-divide-cols")));
  }

  @Test
  public void shouldRenderIconsInlineWithoutLoadingTheIconLibrary() throws Exception {
    String template = Files.readString(
      Path.of("src", "main", "webapp", "WEB-INF", "templates", "pages", "landing.html")
    );

    assertThat(
      "el template del landing no menciona la librería",
      template,
      not(containsString("lucide"))
    );
    assertThat("tampoco deja data-lucide", template, not(containsString("data-lucide")));

    mockMvc
      .perform(get("/"))
      .andExpect(status().isOk())
      .andExpect(content().string(not(containsString("lucide.min.js"))))
      .andExpect(content().string(not(containsString("createIcons"))))
      .andExpect(content().string(not(containsString("data-lucide=\""))))
      .andExpect(content().string(containsString("viewBox=\"0 0 24 24\"")))
      .andExpect(content().string(containsString("stroke-width=\"1.5\"")))
      .andExpect(content().string(containsString("class=\"h-3.5 w-3.5\"")))
      .andExpect(content().string(containsString("class=\"h-5 w-5\"")))
      .andExpect(content().string(containsString("M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2")))
      .andExpect(content().string(containsString("M12 6v6l4 2")))
      .andExpect(
        content().string(containsString("M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"))
      )
      .andExpect(content().string(containsString("M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16")))
      .andExpect(content().string(containsString("M7 11V7a5 5 0 0 1 10 0v4")));
  }

  @Test
  public void shouldLinkTheHeroToAPlanItPlanThatOpensWithoutLogin() throws Exception {
    registerIfMissing(PlanDiscovery.PLANIT_EMAIL);
    Plan created = createPublicPlan("Clásicos del centro", PlanDiscovery.PLANIT_EMAIL);
    String publicPath = "/plans/" + created.getId() + "/public";

    try {
      mockMvc
        .perform(get("/"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Abrilo como lo ve tu grupo")))
        .andExpect(content().string(containsString("href=\"" + publicPath + "\"")));

      mockMvc.perform(get(publicPath)).andExpect(status().isOk());
    } finally {
      planService.deleteOwnedPlan(created.getId(), PlanDiscovery.PLANIT_EMAIL);
    }
  }

  @Test
  public void shouldRenderValidFaqJsonLdInBothLanguages() throws Exception {
    MockMvc localizedMvc = MockMvcBuilders
      .webAppContextSetup(wac)
      .defaultRequest(Visiting.buenosAires())
      .addFilters(new LanguageFilter())
      .apply(springSecurity())
      .build();
    ObjectMapper json = new ObjectMapper();
    Pattern block = Pattern.compile("(?s)<script type=\"application/ld\\+json\">(.*?)</script>");

    String spanishHtml = localizedMvc
      .perform(get("/").header("Accept-Language", "es"))
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
    Matcher spanishMatch = block.matcher(spanishHtml);
    assertThat("el landing en español declara el JSON-LD del FAQ", spanishMatch.find(), is(true));
    JsonNode spanishFaq = json.readTree(spanishMatch.group(1));
    assertThat(spanishFaq.get("@type").asText(), is("FAQPage"));
    assertThat(spanishFaq.get("mainEntity").size(), is(4));
    assertThat(
      spanishFaq.get("mainEntity").get(1).get("name").asText(),
      is("¿PlanIt cuesta algo?")
    );

    String englishHtml = localizedMvc
      .perform(get("/").header("Accept-Language", "en"))
      .andExpect(status().isOk())
      .andExpect(content().string(containsString("Plan your day in Buenos Aires")))
      .andReturn()
      .getResponse()
      .getContentAsString();
    Matcher englishMatch = block.matcher(englishHtml);
    assertThat("el landing en inglés declara el JSON-LD del FAQ", englishMatch.find(), is(true));
    JsonNode englishFaq = json.readTree(englishMatch.group(1));
    assertThat(englishFaq.get("@type").asText(), is("FAQPage"));
    assertThat(englishFaq.get("mainEntity").size(), is(4));
    assertThat(
      englishFaq.get("mainEntity").get(1).get("name").asText(),
      is("Does PlanIt cost anything?")
    );
  }

  @Test
  public void shouldNotShowThePublicPlanOfAnotherPerson() throws Exception {
    Plan created = createPublicPlan("Cumpleaños de Lucía", USER_EMAIL);

    try {
      mockMvc
        .perform(get("/"))
        .andExpect(status().isOk())
        .andExpect(content().string(not(containsString("Cumpleaños de Lucía"))))
        .andExpect(content().string(not(containsString(created.getId().toString()))));
    } finally {
      planService.deleteOwnedPlan(created.getId(), USER_EMAIL);
    }
  }

  @Test
  public void shouldRenderErrorPageWithDescriptiveTitleAndPublicPlansExitOnNotFound()
    throws Exception {
    mockMvc
      .perform(get("/ruta-inexistente"))
      .andExpect(status().isNotFound())
      .andExpect(content().string(containsString("<title>Esta página no existe - PlanIt</title>")))
      .andExpect(content().string(containsString("Ver planes públicos")))
      .andExpect(content().string(containsString("Volver al inicio")));
  }

  @Test
  @WithMockUser(username = USER_EMAIL, roles = { "USER" })
  public void shouldRenderSignedInNavbarChromeAndTitleOnMethodNotAllowed() throws Exception {
    mockMvc
      .perform(get("/notifications/read-all"))
      .andExpect(status().isMethodNotAllowed())
      .andExpect(view().name("pages/error"))
      .andExpect(
        content().string(containsString("<title>Esta acción no está disponible - PlanIt</title>"))
      )
      .andExpect(content().string(containsString("Mis planes")))
      .andExpect(content().string(containsString(">L<")));
  }

  private void registerIfMissing(String email) {
    if (userRepository.findByEmail(email).isEmpty()) {
      loginService.register(email, "password123", "Lucía", "Test");
    }
  }

  private Plan createPublicPlan(String name, String ownerEmail) {
    Plan plan = new Plan();
    plan.setName(name);
    plan.setDescription("Recorrido público de prueba.");
    plan.setEventDate(LocalDate.now().plusDays(5));
    plan.setEventTime(LocalTime.of(10, 0));
    plan.setIsPublic(true);
    PlanPlace stop = new PlanPlace();
    stop.setPlace(placeRepository.findAll().get(0));
    stop.setSortOrder(1);
    stop.setVisitTime(LocalTime.of(10, 0));
    plan.addPlanPlace(stop);
    return planService.createPlan(plan, ownerEmail);
  }
}
