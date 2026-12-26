package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanBudget;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.plan.SurpriseStyle;
import com.valhalla.domain.plan.TransportMode;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/** El plan sorpresa después de creado: cómo se reconoce y qué hace "Otra sugerencia" (03-PLN). */
@WebIntegrationTest
@Transactional
class SurprisePlanIntegrationTest {

  private static final String OWNER = "duenia@sorpresa.test";
  private static final String EDITOR = "editora@sorpresa.test";
  private static final String MEMBER = "participa@sorpresa.test";
  private static final String BANNED = "baneado@sorpresa.test";
  private static final String OUTSIDER = "ajeno@sorpresa.test";
  /** Lo que guardaban las notas de un plan sorpresa antes de tener su columna. */
  private static final String OLD_NOTES =
    "Sorprendeme: estilo cultura, presupuesto $20000 por persona";
  private static final LocalDate DATE = LocalDate.of(2999, 1, 10);

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private PlanRepository plans;

  @Autowired
  private PlaceRepository places;

  @Autowired
  private UserRepository users;

  @Autowired
  private EntityManager em;

  private MockMvc mvc;
  private Place malba;
  private Place colon;

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    places.findAll().forEach(place -> places.deleteById(place.getId()));
    malba = savePlace("MALBA", PlaceCategory.MUSEUM);
    colon = savePlace("Teatro Colón", PlaceCategory.CULTURE);
    for (String email : List.of(OWNER, EDITOR, MEMBER, BANNED, OUTSIDER)) {
      saveUser(email);
    }
  }

  @Test
  void unPlanConElFormatoViejoSigueSiendoSorpresaYNoMuestraEseTexto() throws Exception {
    UUID id = saveOldPlan(true);

    String detail = html("/plans/" + id, OWNER);

    assertThat(detail, not(containsString("Sorprendeme:")));
    assertSurpriseOptions(detail);
    String shared = html("/plans/" + id + "/public", OWNER);
    assertThat(shared, containsString("$20.000</strong> por persona"));
    assertThat(shared, not(containsString("Sorprendeme:")));
    assertThat(html("/plans", OWNER), not(containsString("Sorprendeme:")));
    assertThat(html("/api/plans/" + id + "/places", OWNER), not(containsString("Sorprendeme:")));
    assertThat("leer no reescribe la fila", storedNotes(id), is(OLD_NOTES));
  }

  @Test
  void editarLasNotasYLosImportesNoLeSacaNadaAlPlanSorpresa() throws Exception {
    UUID id = saveOldPlan(true);

    saveBudget(id, "10000", "15000", "Traer abrigo");

    String detail = html("/plans/" + id, OWNER);
    assertSurpriseOptions(detail);
    assertThat(detail, containsString("Traer abrigo"));
    assertThat(
      "el total del grupo tiene las dos puntas del rango",
      detail.replaceAll("<[^>]+>", ""),
      containsString("para 3 personas: $30.000 a $45.000")
    );
    assertThat(html("/plans/" + id + "/public", OWNER), containsString("Traer abrigo"));
    assertThat(storedNotes(id), is("Traer abrigo"));

    saveBudget(id, "", "", "");
    assertSurpriseOptions(html("/plans/" + id, OWNER));
  }

  @Test
  void alGuardarUnPlanViejoSusNotasQuedanLibres() throws Exception {
    UUID id = saveOldPlan(true);

    mvc
      .perform(
        post("/plans/{id}", id)
          .with(user(OWNER))
          .with(csrf())
          .param("name", "Otro nombre")
          .param("eventDate", DATE.toString())
          .param("eventTime", "10:00")
      )
      .andExpect(status().is3xxRedirection());

    em.flush();
    em.clear();
    assertThat(storedNotes(id), is(nullValue()));
    String detail = html("/plans/" + id, OWNER);
    assertThat(detail, containsString("Otro nombre"));
    assertSurpriseOptions(detail);
  }

  @Test
  void unaNotaQueSoloSeLeParecenNoConvierteElPlan() throws Exception {
    UUID id = savePlan(false, "Sorprendeme: lleven algo rico", malba);

    String detail = html("/plans/" + id, OWNER);

    assertThat(detail, containsString("Sorprendeme: lleven algo rico"));
    assertThat(detail, not(containsString("Otra sugerencia")));
    assertThat(detail, not(containsString("Editar el nombre del plan")));
  }

  @Test
  void otraSugerenciaCambiaLasParadasDelMismoPlan() throws Exception {
    UUID id = saveSurprisePlan(malba, colon);
    Place moderno = savePlace("Museo Moderno", PlaceCategory.MUSEUM);
    Place ccr = savePlace("Centro Cultural Recoleta", PlaceCategory.CULTURE);
    savePlace("Bar Sur", PlaceCategory.BAR);
    long before = countPlans();

    suggest(id, OWNER)
      .andExpect(redirectedUrl("/plans/" + id + "#itinerary-heading"))
      .andExpect(flash().attribute("successToast", "Cambiamos las paradas del plan por otras."));

    assertThat(countPlans(), is(before));
    Plan plan = reload(id);
    assertThat(stopsOf(plan), containsInAnyOrder(moderno.getName(), ccr.getName()));
    assertThat(plan.getPlanPlaces().stream().map(PlanPlace::getSortOrder).toList(), contains(1, 2));
    assertThat(
      "la primera arranca con el plan",
      plan.getPlanPlaces().get(0).getVisitTime(),
      is(LocalTime.of(10, 0))
    );
    assertThat(plan.getName(), is("Cultura sorpresa"));
    assertThat(plan.getEventDate(), is(DATE));
    assertThat(plan.getTransportMode(), is(TransportMode.BUS));
    assertThat(plan.getBudget().getPeople(), is(3));
    assertThat(plan.getBudget().getMaximum().intValueExact(), is(20_000));
    assertThat(plan.getBudget().getNotes(), is("Traer abrigo"));
    assertThat(plan.getIsPublic(), is(true));
    assertThat(plan.getParticipants(), hasSize(2));
    assertThat(plan.isSurprise(), is(true));
  }

  @Test
  void otraSugerenciaAvisaSiQuedanMenosParadas() throws Exception {
    UUID id = saveSurprisePlan(malba, colon);
    Place moderno = savePlace("Museo Moderno", PlaceCategory.MUSEUM);

    suggest(id, OWNER)
      .andExpect(flash().attribute("successToast", containsString("Ahora son menos")));

    assertThat(stopsOf(reload(id)), contains(moderno.getName()));
  }

  @Test
  void sinOtrosLugaresNoCambiaNadaYLoDice() throws Exception {
    UUID id = saveSurprisePlan(malba, colon);
    savePlace("Bar Sur", PlaceCategory.BAR);

    assertNothingElseFits(id);
  }

  @Test
  void otraSugerenciaRespetaElPresupuestoDeAhora() throws Exception {
    UUID id = saveSurprisePlan(malba, colon);
    Place ccr = savePlace("Centro Cultural Recoleta", PlaceCategory.CULTURE);
    savePlace("Museo Moderno", PlaceCategory.MUSEUM);

    saveBudget(id, "0", "0", "");
    assertNothingElseFits(id);

    saveBudget(id, "1000", "4000", "");
    suggest(id, OWNER).andExpect(redirectedUrl("/plans/" + id + "#itinerary-heading"));
    assertThat(stopsOf(reload(id)), contains(ccr.getName()));

    saveBudget(id, "", "", "");
    suggest(id, OWNER);
    assertThat("sin presupuesto no hay tope", stopsOf(reload(id)), hasSize(3));
  }

  @Test
  void unPlanSorpresaSinParadasTambienTieneOtraSugerencia() throws Exception {
    UUID id = saveSurprisePlan();

    suggest(id, OWNER)
      .andExpect(flash().attribute("successToast", "Cambiamos las paradas del plan por otras."));

    assertThat(stopsOf(reload(id)), containsInAnyOrder("MALBA", "Teatro Colón"));
  }

  @Test
  void unPlanConFechaPasadaConservaSuFecha() throws Exception {
    UUID id = saveSurprisePlan(malba);
    Plan past = plans.findById(id).orElseThrow();
    past.setEventDate(LocalDate.of(2020, 5, 1));
    plans.save(past);

    suggest(id, OWNER).andExpect(redirectedUrl("/plans/" + id + "#itinerary-heading"));

    Plan plan = reload(id);
    assertThat(plan.getEventDate(), is(LocalDate.of(2020, 5, 1)));
    assertThat(stopsOf(plan), contains("Teatro Colón"));
  }

  @Test
  void loCargadoAManoNoSePierdeSinAviso() throws Exception {
    UUID id = saveSurprisePlan(malba);
    Plan edited = plans.findById(id).orElseThrow();
    edited.getPlanPlaces().get(0).setDescription("Entradas a nombre de Ana");
    plans.save(edited);

    suggest(id, OWNER)
      .andExpect(redirectedUrl("/plans/" + id))
      .andExpect(flash().attribute("surpriseNotice", containsString("notas, horarios")));
    assertThat(stopsOf(reload(id)), contains("MALBA"));

    suggestDiscardingEdits(id);
    assertThat(stopsOf(reload(id)), contains("Teatro Colón"));
  }

  @Test
  void lasParadasAgregadasNoSePierdenSinAviso() throws Exception {
    Place moderno = savePlace("Museo Moderno", PlaceCategory.MUSEUM);
    Place bar = savePlace("Bar Sur", PlaceCategory.BAR);
    UUID id = saveSurprisePlan(malba, colon, moderno, bar);
    savePlace("Centro Cultural Recoleta", PlaceCategory.CULTURE);

    suggest(id, OWNER)
      .andExpect(redirectedUrl("/plans/" + id))
      .andExpect(flash().attribute("surpriseNotice", containsString("paradas agregadas")));
    assertThat(stopsOf(reload(id)), hasSize(4));

    suggestDiscardingEdits(id);
    assertThat(stopsOf(reload(id)), contains("Centro Cultural Recoleta"));
  }

  @Test
  void otraSugerenciaEsSoloDeQuienPuedeEditarElPlan() throws Exception {
    UUID id = saveSurprisePlan(malba);

    suggest(id, MEMBER).andExpect(status().isNotFound());
    suggest(id, OUTSIDER).andExpect(status().isNotFound());
    suggest(id, BANNED).andExpect(status().isForbidden());
    mvc
      .perform(post("/plans/{id}/surprise", id).with(csrf()))
      .andExpect(redirectedUrlPattern("**/auth/login"));
    mvc
      .perform(post("/plans/{id}/surprise", id).with(user(OWNER)))
      .andExpect(status().isForbidden());
    assertThat(stopsOf(reload(id)), contains("MALBA"));
    assertThat(html("/plans/" + id, MEMBER), not(containsString("Otra sugerencia")));

    suggest(id, EDITOR).andExpect(status().is3xxRedirection());
    assertThat(stopsOf(reload(id)), contains("Teatro Colón"));
  }

  @Test
  void unPlanComunNoTieneOtraSugerencia() throws Exception {
    UUID id = savePlan(false, null, malba);

    suggest(id, OWNER).andExpect(status().isNotFound());
    suggest(UUID.randomUUID(), OWNER).andExpect(status().isNotFound());

    assertThat(stopsOf(reload(id)), contains("MALBA"));
  }

  @Test
  void unPlanConElFormatoViejoTambienCambiaSusParadas() throws Exception {
    UUID id = saveOldPlan(false, malba);

    suggest(id, OWNER).andExpect(redirectedUrl("/plans/" + id + "#itinerary-heading"));

    Plan plan = reload(id);
    assertThat(stopsOf(plan), contains("Teatro Colón"));
    assertThat(plan.isSurprise(), is(true));
    assertThat(storedNotes(id), is(nullValue()));
  }

  @Test
  void laCopiaDeUnPlanSorpresaTambienLoEs() throws Exception {
    for (UUID id : List.of(saveSurprisePlan(malba), saveOldPlan(true, malba))) {
      String copy = mvc
        .perform(post("/plans/{id}/clone", id).with(user(OUTSIDER)).with(csrf()))
        .andExpect(status().is3xxRedirection())
        .andReturn()
        .getResponse()
        .getRedirectedUrl();

      String detail = html(copy, OUTSIDER);
      assertSurpriseOptions(detail);
      assertThat(detail, containsString("para 3 personas"));
      assertThat(detail, not(containsString("Sorprendeme:")));
    }
  }

  private ResultActions suggest(UUID id, String email) throws Exception {
    ResultActions result = mvc.perform(
      post("/plans/{id}/surprise", id).with(user(email)).with(csrf())
    );
    em.flush();
    em.clear();
    return result;
  }

  private void assertNothingElseFits(UUID id) throws Exception {
    suggest(id, OWNER)
      .andExpect(redirectedUrl("/plans/" + id))
      .andExpect(flash().attribute("surpriseNotice", containsString("No cambiamos nada")));
    assertThat(stopsOf(reload(id)), contains("MALBA", "Teatro Colón"));
  }

  private Plan reload(UUID id) {
    em.flush();
    em.clear();
    return plans.findById(id).orElseThrow();
  }

  private static List<String> stopsOf(Plan plan) {
    return plan.getPlanPlaces().stream().map(stop -> stop.getPlace().getName()).toList();
  }

  private long countPlans() {
    return em.createQuery("select count(plan) from Plan plan", Long.class).getSingleResult();
  }

  private UUID saveSurprisePlan(Place... stops) {
    UUID id = savePlan(true, "Traer abrigo", stops);
    plans.findById(id).orElseThrow().setSurpriseStyle(SurpriseStyle.CULTURA);
    em.flush();
    em.clear();
    return id;
  }

  private void assertSurpriseOptions(String detail) {
    assertThat(detail, containsString("Otra sugerencia"));
    assertThat(detail, containsString("Editar el nombre del plan"));
    assertThat(detail, containsString("Plan sorpresa · ajustá las paradas"));
  }

  private void suggestDiscardingEdits(UUID id) throws Exception {
    mvc
      .perform(
        post("/plans/{id}/surprise", id)
          .with(user(OWNER))
          .with(csrf())
          .param("discardEdits", "true")
      )
      .andExpect(redirectedUrl("/plans/" + id + "#itinerary-heading"));
  }

  private void saveBudget(UUID id, String minimum, String maximum, String notes) throws Exception {
    mvc
      .perform(
        post("/plans/{id}/budget", id)
          .with(user(OWNER))
          .with(csrf())
          .param("minimum", minimum)
          .param("maximum", maximum)
          .param("notes", notes)
      )
      .andExpect(status().is3xxRedirection());
    em.flush();
    em.clear();
  }

  private String html(String path, String email) throws Exception {
    em.flush();
    em.clear();
    return mvc
      .perform(get(path).with(user(email)))
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  /** Las notas tal como están en la fila, sin pasar por el dominio. */
  private Object storedNotes(UUID id) {
    return em
      .createNativeQuery("select budget_notes from plans where id = :id")
      .setParameter("id", id)
      .getSingleResult();
  }

  private UUID saveOldPlan(boolean isPublic, Place... stops) {
    UUID id = savePlan(isPublic, null, stops.length == 0 ? new Place[] { malba } : stops);
    em.flush();
    em
      .createNativeQuery("update plans set budget_notes = :notes where id = :id")
      .setParameter("notes", OLD_NOTES)
      .setParameter("id", id)
      .executeUpdate();
    em.clear();
    return id;
  }

  private UUID savePlan(boolean isPublic, String notes, Place... stops) {
    Plan plan = new Plan();
    plan.setName("Cultura sorpresa");
    plan.setIsPublic(isPublic);
    plan.setEventDate(DATE);
    plan.setEventTime(LocalTime.of(10, 0));
    plan.setTransportMode(TransportMode.BUS);
    plan.setBudget(new PlanBudget(new BigDecimal("20000"), new BigDecimal("20000"), notes, 3));
    plan.setAdministrator(users.findByEmail(OWNER).orElseThrow());
    User editor = users.findByEmail(EDITOR).orElseThrow();
    plan.getParticipants().add(editor);
    plan.getEditors().add(editor);
    plan.getParticipants().add(users.findByEmail(MEMBER).orElseThrow());
    plan.getBannedUsers().add(users.findByEmail(BANNED).orElseThrow());
    int order = 1;
    for (Place place : stops) {
      PlanPlace stop = new PlanPlace();
      stop.setPlace(place);
      stop.setSortOrder(order++);
      plan.addPlanPlace(stop);
    }
    return plans.save(plan).getId();
  }

  private Place savePlace(String name, PlaceCategory category) {
    Place place = new Place();
    place.setName(name);
    place.setCategory(category);
    places.save(place);
    return place;
  }

  private void saveUser(String email) {
    User user = new User();
    user.setEmail(email);
    user.setPassword("password123");
    user.setRole("USER");
    users.save(user);
  }
}
