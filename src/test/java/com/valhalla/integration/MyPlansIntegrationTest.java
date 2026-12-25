package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanInvitation;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.regex.Pattern;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/** Mis planes ya dibujado: qué grupo, en qué orden y qué dice cada tarjeta (03-PLN, AC-23 a AC-25). */
@WebIntegrationTest
@Transactional
class MyPlansIntegrationTest {

  private static final String EMAIL = "mis.planes@test.com";
  private static final LocalDate TODAY = LocalDate.now(ZoneId.of("America/Argentina/Buenos_Aires"));

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private UserRepository users;

  @Autowired
  private PlanRepository plans;

  @Autowired
  private PlaceRepository places;

  @Autowired
  private EntityManager entityManager;

  private MockMvc mvc;
  private User viewer;
  private User lucia;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    viewer = saveUser(EMAIL, "Vera", "Visita");
    lucia = saveUser("lucia.mis.planes@test.com", "Lucía", "Peralta");
  }

  @Test
  void loProximoVaPrimeroYLoPasadoQuedaPlegadoConSuCantidad() throws Exception {
    savePlan("Lejano", viewer, TODAY.plusDays(20));
    savePlan("Viejo", viewer, TODAY.minusDays(40));
    Plan shared = savePlan("Compartido", lucia, TODAY.plusDays(5));
    shared.getParticipants().add(viewer);
    savePlan("Reciente", viewer, TODAY.minusDays(2));
    savePlan("Algún día", viewer, null);

    String html = html();

    assertThat(namesIn(html, "upcoming"), contains("Compartido", "Lejano"));
    assertThat(namesIn(html, "undated"), contains("Algún día"));
    assertThat(namesIn(html, "past"), contains("Reciente", "Viejo"));
    String past = group(html, "past");
    assertThat(past, containsString("<summary"));
    assertThat(past, containsString(">2<span class=\"sr-only\"> planes</span>"));
    assertThat("plegado: sin el atributo open", past, not(containsString(" open")));
    assertThat(
      html.indexOf("data-plan-group=\"upcoming\""),
      is(
        allOf(
          greaterThan(0),
          lessThan(html.indexOf("data-plan-group=\"undated\"")),
          lessThan(html.indexOf("data-plan-group=\"past\""))
        )
      )
    );
  }

  @Test
  void elPlanAjenoDiceQuienOrganizaYNoOfreceEliminar() throws Exception {
    Plan shared = savePlan("Compartido", lucia, TODAY.plusDays(5));
    shared.getParticipants().add(viewer);

    String upcoming = group(html(), "upcoming");

    assertThat(upcoming, containsString("Organiza Lucía Peralta"));
    assertThat(upcoming, containsString("data-plan-card=\"participating\""));
    assertThat(upcoming, not(containsString("/delete")));
    assertThat(upcoming, not(containsString("data-share-plan")));
  }

  @Test
  void soloConPlanesPasadosAvisaQueNoHayProximos() throws Exception {
    savePlan("Viejo", viewer, TODAY.minusDays(40));

    String html = html();

    assertThat(group(html, "upcoming"), containsString("No tenés planes próximos."));
    assertThat(group(html, "past"), containsString(">1<span class=\"sr-only\"> plan</span>"));
    assertThat(html, not(containsString("Todavía no creaste ningún plan.")));
  }

  @Test
  void soloConPlanesProximosNoHayGrupoDePasados() throws Exception {
    savePlan("Hoy mismo", viewer, TODAY);

    String html = html();

    assertThat(namesIn(html, "upcoming"), contains("Hoy mismo"));
    assertThat(html, not(containsString("No tenés planes próximos.")));
    assertThat(html, not(containsString("data-plan-group=\"past\"")));
    assertThat(html, not(containsString("data-plan-group=\"undated\"")));
  }

  @Test
  void sinPlanesQuedaElAvisoDeSiempreYLosAccesos() throws Exception {
    String html = html();

    assertThat(html, containsString("Todavía no creaste ningún plan."));
    assertThat(html, not(containsString("data-plan-group")));
    String main = html.substring(html.indexOf("<main"));
    assertThat(main, containsString("href=\"/plans/calendar\""));
    assertThat(main, containsString("href=\"/plans/surprise\""));
  }

  @Test
  void lasInvitacionesPendientesVanAntesQueLaLista() throws Exception {
    savePlan("Propio", viewer, TODAY.plusDays(1));
    String without = html();
    assertThat(
      without.indexOf("No tenés invitaciones pendientes."),
      is(greaterThan(without.indexOf("data-plan-group=\"upcoming\"")))
    );

    Plan invited = savePlan("Noche de cine", lucia, TODAY.plusDays(3));
    invited.getInvitations().add(new PlanInvitation(invited, viewer, lucia, "guest"));
    plans.save(invited);
    String with = html();

    int heading = with.indexOf("id=\"pending-invitations-heading\"");
    assertThat(heading, is(allOf(greaterThan(0), lessThan(with.indexOf("Noche de cine")))));
    assertThat(
      with.indexOf("Noche de cine"),
      is(lessThan(with.indexOf("data-plan-group=\"upcoming\"")))
    );
    assertThat(
      "el ancla de las notificaciones es una sola",
      with.indexOf("id=\"pending-invitations-heading\"", heading + 1),
      is(-1)
    );
    assertThat(with, not(containsString("No tenés invitaciones pendientes.")));
  }

  /** La cantidad de consultas no depende de cuántos planes hay, ni en la lista ni en el calendario. */
  @Test
  void masPlanesNoSumanConsultas() throws Exception {
    for (String url : List.of("/plans", "/plans/calendar")) {
      saveItineraries(2);
      long few = statementsOf(url);
      saveItineraries(6);
      assertThat(url, statementsOf(url), is(few));
    }
  }

  private void saveItineraries(int count) {
    for (int index = 0; index < count; index++) {
      User organizer = saveUser("organiza" + System.nanoTime() + "@test.com", "Otra", "Persona");
      withStop(savePlan("Propio", viewer, TODAY.plusDays(index)));
      Plan shared = savePlan("Compartido", organizer, TODAY.plusDays(index));
      shared.getParticipants().add(viewer);
      withStop(shared);
    }
  }

  private long statementsOf(String url) throws Exception {
    entityManager.flush();
    entityManager.clear();
    Statistics statistics = entityManager
      .getEntityManagerFactory()
      .unwrap(SessionFactory.class)
      .getStatistics();
    statistics.setStatisticsEnabled(true);
    try {
      statistics.clear();
      mvc.perform(get(url).with(user(EMAIL))).andExpect(status().isOk());
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(false);
    }
  }

  private void withStop(Plan plan) {
    Place place = new Place();
    place.setName("Lugar " + System.nanoTime());
    place.setCategory(PlaceCategory.PARK);
    places.save(place);
    PlanPlace stop = new PlanPlace();
    stop.setPlace(place);
    stop.setVisitDate(plan.getEventDate());
    stop.setVisitTime(LocalTime.of(10, 30));
    stop.setSortOrder(1);
    plan.addPlanPlace(stop);
    plans.save(plan);
  }

  private String html() throws Exception {
    return mvc
      .perform(get("/plans").with(user(EMAIL)))
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
  }

  /** El HTML de un grupo, hasta donde empieza el siguiente. */
  private static String group(String html, String name) {
    int start = html.indexOf("data-plan-group=\"" + name + "\"");
    assertThat("no está el grupo " + name, start, is(greaterThan(0)));
    int next = html.indexOf("data-plan-group=", start + 1);
    return html.substring(html.lastIndexOf('<', start), next < 0 ? html.length() : next);
  }

  private static List<String> namesIn(String html, String group) {
    return Pattern
      .compile("<h3[^>]*>([^<]+)</h3>")
      .matcher(group(html, group))
      .results()
      .map(name -> name.group(1))
      .toList();
  }

  private User saveUser(String email, String firstName, String lastName) {
    User user = new User();
    user.setEmail(email);
    user.setPassword("password");
    user.setRole("USER");
    user.setFirstName(firstName);
    user.setLastName(lastName);
    users.save(user);
    return users.findByEmail(email).orElseThrow();
  }

  private Plan savePlan(String name, User owner, LocalDate date) {
    Plan plan = new Plan();
    plan.setName(name);
    plan.setAdministrator(owner);
    plan.setEventDate(date);
    plan.setEventTime(LocalTime.of(10, 30));
    return plans.save(plan);
  }
}
