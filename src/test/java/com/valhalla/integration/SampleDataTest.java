package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.follow.FollowRepository;
import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDiscovery;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.rating.PlanRatingRepository;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.domain.user.UserService;
import com.valhalla.infrastructure.sample.SampleDataSeeder;
import com.valhalla.language.LanguageFilter;
import com.valhalla.language.Languages;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.HiddenHttpMethodFilter;

/** Los datos de muestra ya sembrados: lo que se lee en cada idioma, de quién es cada foto y los planes. */
@WebIntegrationTest
@Transactional
public class SampleDataTest {

  private static final String PLANS_PROPERTY = "seed.demoPlans";
  private static final String TREVI = "Fontana di Trevi";

  @Autowired
  private WebApplicationContext wac;

  @Autowired
  private PlaceRepository places;

  @Autowired
  private PlanService plans;

  @Autowired
  private PlanRatingRepository ratings;

  @Autowired
  private UserService userService;

  @Autowired
  private UserRepository users;

  @Autowired
  private FollowRepository follows;

  @Autowired
  private Clock clock;

  @Autowired
  private PlatformTransactionManager transactions;

  @PersistenceContext
  private EntityManager entityManager;

  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    this.mvc =
      MockMvcBuilders
        .webAppContextSetup(this.wac)
        .addFilters(new LanguageFilter(), new HiddenHttpMethodFilter())
        .apply(springSecurity())
        .build();
  }

  @AfterEach
  void tearDown() {
    System.clearProperty(PLANS_PROPERTY);
    LocaleContextHolder.resetLocaleContext();
  }

  // --- Los planes con su gente ---

  @Test
  public void anEmptySiteStartsWithPublicPlansInEveryCity() {
    emptyTheCatalog();
    System.setProperty(PLANS_PROPERTY, "true");

    seeder().onApplicationEvent(null);

    List<Plan> published = plans.getPublicPlans();
    for (City city : City.values()) {
      List<Plan> ofCity = published.stream().filter(plan -> plan.getCity() == city).toList();
      assertThat(city + "", ofCity.size(), is(greaterThanOrEqualTo(2)));
      assertThat(
        city + " tiene uno de PlanIt para la portada",
        ofCity.stream().filter(PlanDiscovery::isPlanIt).count(),
        is(1L)
      );
      for (Plan plan : ofCity) {
        assertThat(plan.getEventDate(), is(greaterThan(city.today(clock))));
        assertThat(
          plan.getName(),
          plan.getPlanPlaces().stream().map(stop -> stop.getVisitTime()).toList(),
          everyItem(is(notNullValue()))
        );
        assertThat(
          plan.getName() + " entra en su día",
          plan.getPlanPlaces().stream().map(stop -> stop.getVisitDate()).toList(),
          everyItem(is(plan.getEventDate()))
        );
      }
    }
    List<UUID> ids = published.stream().map(Plan::getId).toList();
    assertThat(ratings.findSummariesByPlanIds(ids).size(), is(greaterThanOrEqualTo(15)));
    long size = places.count();

    seeder().onApplicationEvent(null);

    assertThat("otra vuelta no repite nada", places.count(), is(size));
    assertThat(plans.getPublicPlans().size(), is(published.size()));
  }

  /** Sin lugares se vuelve a cargar, y la gente de la vez anterior sigue ahí. */
  @Test
  public void anEmptiedCatalogIsFilledAgainForTheSamePeople() {
    emptyTheCatalog();
    System.setProperty(PLANS_PROPERTY, "true");
    seeder().onApplicationEvent(null);
    long size = places.count();
    entityManager.flush();
    emptyTheCatalog();

    seeder().onApplicationEvent(null);
    entityManager.flush();

    assertThat(places.count(), is(size));
  }

  @Test
  public void peopleAndPlansOnlyComeWhenAskedFor() {
    emptyTheCatalog();
    int before = plans.getPublicPlans().size();

    seeder().onApplicationEvent(null);

    assertThat(places.count(), is(greaterThan(100L)));
    assertThat(plans.getPublicPlans().size(), is(before));
    assertThat(users.findByEmail("lucia@planit.demo").isPresent(), is(false));
  }

  // --- Los dos idiomas ---

  @Test
  public void aSamplePlaceIsReadInTheLanguageOfTheVisitor() throws Exception {
    String path = "/places/" + trevi().getId();

    this.mvc.perform(get(path).header("Accept-Language", "es"))
      .andExpect(content().string(containsString("Fuente barroca")))
      .andExpect(content().string(containsString("Foto:")));
    this.mvc.perform(get(path).header("Accept-Language", "en"))
      .andExpect(content().string(containsString("Trevi Fountain")))
      .andExpect(content().string(containsString("Baroque fountain")))
      .andExpect(content().string(not(containsString("Fuente barroca"))));
  }

  @Test
  public void aPlaceIsFoundByItsNameInEitherLanguage() {
    assertThat(namesOf(places.findByNameContainingIgnoreCase("trevi fountain")), hasItem(TREVI));
    assertThat(namesOf(places.findByNameContainingIgnoreCase("fontana di trevi")), hasItem(TREVI));
    assertThat(namesOf(places.search("trevi fountain", null, 1, 10).items()), hasItem(TREVI));
  }

  /** Guardar el form sin tocar los textos no los pierde; cambiarlos deja los que se escribieron. */
  @Test
  @WithMockUser(username = "test@unlam.edu.ar", roles = { "ADMIN" })
  public void editingASamplePlaceKeepsWhatTheAdminWasReading() throws Exception {
    Place place = trevi();
    String description = place.getDescription();
    save(place, TREVI, description, place.getImageUrl());

    LocaleContextHolder.setLocale(Languages.ENGLISH);
    assertThat(reload(place).getName(), is("Trevi Fountain"));
    LocaleContextHolder.resetLocaleContext();

    save(place, "La fuente de siempre", description, "https://example.com/otra.jpg");

    LocaleContextHolder.setLocale(Languages.ENGLISH);
    Place edited = reload(place);
    assertThat(edited.getName(), is("La fuente de siempre"));
    assertThat(edited.getDescription(), is(description));
    assertThat("la foto nueva no es de quien sacó la otra", edited.getPhotoCredit(), nullValue());
  }

  // --- De quién es cada foto ---

  @Test
  public void anyoneCanReadWhoseEveryPhotoIs() throws Exception {
    var page =
      this.mvc.perform(get("/photo-credits").header("Accept-Language", "es"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Créditos de las fotos")))
        .andExpect(content().string(containsString("dominio público")))
        .andReturn()
        .getResponse()
        .getContentAsString();
    for (Place place : places.findAll()) {
      if (place.getPhotoCredit() != null) {
        assertThat(place.getName(), page.contains("/places/" + place.getId() + "\""), is(true));
      }
    }
    assertThat("las fotos se sirven desde acá", page, not(containsString("upload.wikimedia.org")));
  }

  @Test
  public void aPlaceWithoutAPhotoShowsTheDrawingOfItsCategory() throws Exception {
    Place place = places
      .findAll()
      .stream()
      .filter(candidate -> "Wynwood Walls".equals(candidate.getName()))
      .findFirst()
      .orElseThrow();

    this.mvc.perform(get("/places/" + place.getId()))
      .andExpect(content().string(containsString("src=\"/images/categories/culture.svg\"")))
      .andExpect(content().string(not(containsString("photo-credit\""))));
  }

  // --- helpers ---

  private SampleDataSeeder seeder() {
    return new SampleDataSeeder(
      places,
      plans,
      ratings,
      userService,
      users,
      follows,
      clock,
      transactions
    );
  }

  private void emptyTheCatalog() {
    entityManager.createQuery("delete from PlanPlace").executeUpdate();
    entityManager.createQuery("delete from Place").executeUpdate();
    entityManager.clear();
  }

  private Place trevi() {
    return places
      .findAll()
      .stream()
      .filter(place -> TREVI.equals(place.getName()))
      .findFirst()
      .orElseThrow();
  }

  private Place reload(Place place) {
    entityManager.flush();
    entityManager.clear();
    return places.findById(place.getId()).orElseThrow();
  }

  private void save(Place place, String name, String description, String imageUrl)
    throws Exception {
    this.mvc.perform(
        post("/admin/places/" + place.getId())
          .with(csrf())
          .param("_method", "PUT")
          .param("name", name)
          .param("description", description)
          .param("category", place.getCategory().name())
          .param("city", place.getCity().name())
          .param("address", place.getAddress())
          .param("imageUrl", imageUrl)
          .param("latitude", place.getLatitude().toString())
          .param("longitude", place.getLongitude().toString())
      )
      .andExpect(status().is3xxRedirection());
  }

  private static List<String> namesOf(List<Place> found) {
    return found.stream().map(Place::getName).toList();
  }
}
