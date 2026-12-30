package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/** La ciudad de quien visita: cómo se elige y qué cambia en cada página. */
@WebIntegrationTest
@Transactional
public class CityTest {

  private static final String COOKIE = "planit-city";
  private static final String VISITOR = "viajera@test.com";
  private static final Cookie IN_ROME = new Cookie(COOKIE, "rome");
  private static final String IN_ROMA = "Paseo por Roma";
  private static final String IN_TOKIO = "Paseo por Tokio";

  @Autowired
  private WebApplicationContext wac;

  @Autowired
  private UserRepository users;

  @Autowired
  private PlanRepository plans;

  @Autowired
  private PlaceRepository places;

  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    this.mvc = MockMvcBuilders.webAppContextSetup(this.wac).apply(springSecurity()).build();
    User author = person("autora.ciudades@test.com");
    person(VISITOR);
    publicPlan(author, IN_ROMA, City.ROME);
    publicPlan(author, IN_TOKIO, City.TOKYO);
  }

  // --- Elegirla ---

  @Test
  public void choosingACityRemembersItForAYear() throws Exception {
    this.mvc.perform(get("/city/new-york").param("redirect", "/for-you?q=museo"))
      .andExpect(redirectedUrl("/for-you?q=museo"))
      .andExpect(cookie().value(COOKIE, "new-york"))
      .andExpect(cookie().httpOnly(COOKIE, true))
      .andExpect(cookie().maxAge(COOKIE, 365 * 24 * 60 * 60));
  }

  /** El lugar abierto o la página 3 eran de la otra ciudad. */
  @ParameterizedTest
  @CsvSource(
    {
      "/explore?place=1, /explore",
      "/explore?create&place=1, /explore?create",
      "/for-you?page=3&when=all&city=all, /for-you?when=all",
      "/for-you?city=all&page=3, /for-you",
      "https://otro-sitio.example, /explore",
      "//otro-sitio.example, /explore",
      "/city?redirect=/for-you, /explore",
      ", /explore",
    }
  )
  public void theWayBackIsNotTiedToTheOtherCity(String redirect, String destination)
    throws Exception {
    this.mvc.perform(get("/city/paris").param("redirect", redirect))
      .andExpect(redirectedUrl(destination));
  }

  @Test
  public void aCityWeDoNotHaveIsNotFound() throws Exception {
    this.mvc.perform(get("/city/atlantis"))
      .andExpect(status().isNotFound())
      .andExpect(cookie().doesNotExist(COOKIE));
  }

  @Test
  public void theListMarksTheCurrentCityAndLinksTheOthers() throws Exception {
    String page = html("/city?redirect=/for-you", IN_ROME);

    assertThat(page, containsString("href=\"/city/tokyo?redirect=/for-you\""));
    assertThat(page, containsString("data-city=\"rome\""));
    assertThat(page.split("aria-current=\"true\"", -1).length - 1, is(1));
    assertThat(
      "Bangkok va antes que Buenos Aires",
      page.indexOf("data-city=\"bangkok\"") < page.indexOf("data-city=\"buenos-aires\""),
      is(true)
    );
  }

  /** Solo donde la ciudad cambia algo: las demás no se piden dos veces. */
  @Test
  public void onlyThePagesThatDependOnTheCityAskForTheTimeZone() throws Exception {
    assertThat(html("/explore"), containsString("<meta name=\"city-time-zones\""));
    assertThat(html("/for-you"), containsString("<meta name=\"city-time-zones\""));
    assertThat(html("/auth/login"), not(containsString("<meta name=\"city-time-zones\"")));
    assertThat(html("/explore", IN_ROME), not(containsString("<meta name=\"city-time-zones\"")));
  }

  // --- Explorar ---

  @Test
  public void exploreOpensInTheCityOfTheVisitor() throws Exception {
    assertThat(
      html("/explore", new Cookie("planit-time-zone", "Asia/Tokyo")),
      allOf(containsString("data-city=\"TOKYO\""), containsString("data-latitude=\"35.6762\""))
    );
  }

  @Test
  public void aSharedPlaceOpensInItsCityWithoutChangingTheChoice() throws Exception {
    Place place = new Place();
    place.setName("Mercado de Tokio");
    place.setCategory(PlaceCategory.SHOPPING);
    place.setAddress("Chuo");
    place.setLatitude(35.66);
    place.setLongitude(139.77);
    place.setCity(City.TOKYO);
    this.places.save(place);

    this.mvc.perform(get("/explore?place=" + place.getId()).cookie(IN_ROME))
      .andExpect(model().attribute("city", City.TOKYO))
      .andExpect(cookie().doesNotExist(COOKIE));
  }

  @Test
  public void theUpcomingPlansCanBeAskedByCity() throws Exception {
    this.mvc.perform(get("/api/plans/public?city=ROME"))
      .andExpect(content().string(allOf(containsString(IN_ROMA), not(containsString(IN_TOKIO)))));
  }

  // --- Planes públicos ---

  @Test
  public void thePublicPlansAreTheOnesOfTheCityOrAllOfThem() throws Exception {
    assertThat(
      html("/for-you", IN_ROME),
      allOf(containsString(IN_ROMA), not(containsString(IN_TOKIO)))
    );
    assertThat(
      html("/for-you?city=all", IN_ROME),
      allOf(containsString(IN_ROMA), containsString(IN_TOKIO))
    );
  }

  @Test
  public void aCityWithoutPlansOffersTheOthers() throws Exception {
    String page = html("/for-you?when=all", new Cookie(COOKIE, "sydney"));

    assertThat(page, containsString("Todavía no hay planes públicos en Sídney."));
    assertThat(page, containsString("data-testid=\"all-cities\""));
    assertThat(page, containsString("city=all"));
  }

  // --- Crear planes ---

  @Test
  public void aPlanIsOfTheCityTheFormShowed() throws Exception {
    assertThat(createdFrom("/api/plans", "TOKYO").getCity(), is(City.TOKYO));
  }

  @Test
  public void withoutACityInTheFormThePlanIsOfTheOneOfTheVisitor() throws Exception {
    assertThat(createdFrom("/plans", null).getCity(), is(City.ROME));
  }

  @Test
  public void theSurpriseAsksForTheMoneyOfTheCityAndKeepsItWhileCorrecting() throws Exception {
    this.mvc.perform(get("/plans/surprise").cookie(IN_ROME).with(user(VISITOR)))
      .andExpect(content().string(containsString("Presupuesto máximo por persona (EUR)")));
    this.mvc.perform(
        post("/plans/surprise")
          .cookie(IN_ROME)
          .with(user(VISITOR))
          .with(csrf())
          .param("city", "TOKYO")
      )
      .andExpect(content().string(containsString("Presupuesto máximo por persona (JPY)")));
  }

  private String html(String path, Cookie... cookies) throws Exception {
    return this.mvc.perform(cookies.length == 0 ? get(path) : get(path).cookie(cookies))
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  private Plan createdFrom(String path, String city) throws Exception {
    String name = "Plan nuevo desde " + path;
    var request = post(path)
      .cookie(IN_ROME)
      .with(user(VISITOR))
      .with(csrf())
      .param("name", name)
      .param("eventDate", LocalDate.now().plusDays(9).toString());
    this.mvc.perform(city == null ? request : request.param("city", city));
    return this.plans.findAll()
      .stream()
      .filter(plan -> name.equals(plan.getName()))
      .findFirst()
      .orElseThrow();
  }

  private void publicPlan(User author, String name, City city) {
    Plan plan = new Plan();
    plan.setName(name);
    plan.setEventDate(LocalDate.now().plusDays(3));
    plan.setIsPublic(true);
    plan.setAdministrator(author);
    plan.setCity(city);
    this.plans.save(plan);
  }

  private User person(String email) {
    User user = new User();
    user.setEmail(email);
    user.setPassword("password123");
    user.setRole("USER");
    user.setFirstName("Ana");
    user.setLastName("Test");
    user.activate();
    this.users.save(user);
    return user;
  }
}
