package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanPermission;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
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

/** {@code POST /api/plans}: el alta de un plan que manda el wizard de /explore sin salir de la página. */
@WebIntegrationTest
@Transactional
public class PlanCreateFromPageTest {

  private static final String OWNER_EMAIL = "arma.planes@test.com";
  private static final String OTHER_EMAIL = "tambien.arma@test.com";
  private static final String PLAN_NAME = "Salida sin salir de la página";
  private static final String DRAFT_ID = "8f0b5a52-3c61-4c7e-9d0a-5a7f3f0f2b11";

  @Autowired
  private WebApplicationContext wac;

  @Autowired
  private UserRepository userRepository;

  @Autowired
  private PlanRepository planRepository;

  @Autowired
  private PlaceRepository placeRepository;

  @Autowired
  private EntityManager entityManager;

  private MockMvc mockMvc;
  private UUID ownerId;

  @BeforeEach
  public void setUp() {
    this.mockMvc = MockMvcBuilders.webAppContextSetup(this.wac).apply(springSecurity()).build();
    this.ownerId = givenUser(OWNER_EMAIL);
    givenUser(OTHER_EMAIL);
  }

  @Test
  public void creaElPlanConTodoLoQueSeMandoYDiceDondeQuedo() throws Exception {
    UUID place = givenPlace();

    JsonNode answer = create(
      OWNER_EMAIL,
      draft()
        .param("places[0].placeId", place.toString())
        .param("places[0].description", "Reservar 🧉")
        .param("places[1].placeId", place.toString())
        .param("isPublic", "true")
        .param("settings.inviteInternal", "PARTICIPANTS")
    );

    assertThat(answer.get("repeated").asBoolean(), is(false));
    assertThat(answer.get("message").isNull(), is(true));
    Plan saved = savedAt(answer.get("url").asText());
    assertThat(saved.getName(), is(equalTo(PLAN_NAME)));
    assertThat(saved.getAdministrator().getId(), is(equalTo(this.ownerId)));
    assertThat(saved.getPlanPlaces(), hasSize(2));
    assertThat(saved.getPlanPlaces().get(0).getDescription(), is(equalTo("Reservar 🧉")));
    assertThat(saved.getIsPublic(), is(true));
    assertThat(saved.getSettings().getInviteInternal(), is(PlanPermission.PARTICIPANTS));
  }

  @Test
  public void elPlanNuevoSeAbreConElMismoAvisoDeSiempre() throws Exception {
    MockHttpSession session = new MockHttpSession();
    JsonNode answer = create(OWNER_EMAIL, draft().session(session));

    String detail =
      this.mockMvc.perform(get(answer.get("url").asText()).session(session).with(user(OWNER_EMAIL)))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
    assertThat(detail, containsString("Plan creado."));
  }

  /** La respuesta del primer envío se perdió: el segundo encuentra el plan en vez de duplicarlo. */
  @Test
  public void elMismoBorradorMandadoDosVecesEsUnSoloPlan() throws Exception {
    JsonNode first = create(OWNER_EMAIL, draft().param("draftId", DRAFT_ID));
    JsonNode second = create(OWNER_EMAIL, draft().param("draftId", DRAFT_ID));

    assertThat(second.get("url").asText(), is(equalTo(first.get("url").asText())));
    assertThat(second.get("repeated").asBoolean(), is(true));
    assertThat(plansOf(this.ownerId), hasSize(1));
  }

  @Test
  public void sinIdentificarElBorradorCadaEnvioEsUnPlan() throws Exception {
    create(OWNER_EMAIL, draft());
    create(OWNER_EMAIL, draft());

    assertThat(plansOf(this.ownerId), hasSize(2));
  }

  /** El borrador es de una persona: el de otra cuenta no abre ni nombra su plan. */
  @Test
  public void elBorradorDeOtraCuentaCreaUnPlanPropio() throws Exception {
    JsonNode first = create(OWNER_EMAIL, draft().param("draftId", DRAFT_ID));
    JsonNode other = create(OTHER_EMAIL, draft().param("draftId", DRAFT_ID));

    assertThat(other.get("repeated").asBoolean(), is(false));
    assertThat(other.get("url").asText(), is(not(equalTo(first.get("url").asText()))));
    assertThat(
      savedAt(other.get("url").asText()).getAdministrator().getEmail(),
      is(equalTo(OTHER_EMAIL))
    );
  }

  /** Dos envíos a la vez no se ven entre ellos: el que llega segundo choca en la base. */
  @Test
  public void laBaseNoGuardaDosPlanesDelMismoBorrador() {
    User owner = this.userRepository.findByEmail(OWNER_EMAIL).orElseThrow();
    this.planRepository.save(planOf(owner));
    this.planRepository.save(planOf(owner));

    assertThrows(RuntimeException.class, this.entityManager::flush);
  }

  @Test
  public void loQueNoPasaLaValidacionDiceQueCorregirYNoCreaNada() throws Exception {
    JsonNode blank = create(
      OWNER_EMAIL,
      post("/api/plans").param("name", "  ").param("eventDate", "")
    );
    assertThat(blank.get("field").asText(), is(equalTo("name")));
    assertThat(blank.get("message").asText(), is(equalTo("El nombre del plan es obligatorio")));
    assertThat(blank.get("url").isNull(), is(true));

    JsonNode longNote = create(
      OWNER_EMAIL,
      draft()
        .param("places[0].placeId", givenPlace().toString())
        .param("places[0].description", "n".repeat(300))
    );
    assertThat(longNote.get("field").asText(), is(equalTo("places[0].description")));
    assertThat(longNote.get("message").asText(), containsString("hasta 255 caracteres"));

    JsonNode unknownMode = create(OWNER_EMAIL, draft().param("transportMode", "TELEPORT"));
    assertThat(unknownMode.get("field").asText(), is(equalTo("transportMode")));
    assertThat(
      unknownMode.get("message").asText(),
      is(equalTo("Hay un dato con un formato inválido."))
    );
    assertThat(plansOf(this.ownerId), is(empty()));
  }

  @Test
  public void unLugarQueYaNoExisteSeDiceYNoCreaNada() throws Exception {
    JsonNode answer = create(
      OWNER_EMAIL,
      draft().param("places[0].placeId", UUID.randomUUID().toString())
    );

    assertThat(answer.get("field").asText(), is(equalTo("places")));
    assertThat(answer.get("message").asText(), containsString("ya no está disponible"));
    assertThat(plansOf(this.ownerId), is(empty()));
  }

  @Test
  public void sinSesionOConLaPaginaViejaNoCreaNada() throws Exception {
    this.mockMvc.perform(draft().with(csrf()).with(anonymous()))
      .andExpect(redirectedUrlPattern("**/auth/login"));
    MvcResult stale =
      this.mockMvc.perform(draft().with(user(OWNER_EMAIL)))
        .andExpect(status().isForbidden())
        .andReturn();

    assertThat(stale.getResponse().getContentAsString(), is(equalTo("")));
    assertThat(stale.getResponse().getContentType(), is(nullValue()));
    assertThat(this.planRepository.findAll(), is(empty()));
  }

  private static MockHttpServletRequestBuilder draft() {
    return post("/api/plans")
      .param("name", PLAN_NAME)
      .param("eventDate", "2027-03-20")
      .param("eventTime", "10:00");
  }

  private JsonNode create(String email, MockHttpServletRequestBuilder request) throws Exception {
    String body =
      this.mockMvc.perform(request.with(csrf()).with(user(email)))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
    this.entityManager.flush();
    this.entityManager.clear();
    return new ObjectMapper().readTree(body);
  }

  private Plan savedAt(String url) {
    return this.planRepository.findById(UUID.fromString(url.replace("/plans/", ""))).orElseThrow();
  }

  private List<Plan> plansOf(UUID administratorId) {
    return this.planRepository.findByAdministratorId(administratorId);
  }

  private static Plan planOf(User owner) {
    Plan plan = new Plan();
    plan.setName(PLAN_NAME);
    plan.setEventDate(LocalDate.of(2027, 3, 20));
    plan.setAdministrator(owner);
    plan.setDraftId(UUID.fromString(DRAFT_ID));
    return plan;
  }

  private UUID givenPlace() {
    Place place = new Place();
    place.setName("Museo de prueba");
    place.setCategory(PlaceCategory.MUSEUM);
    this.placeRepository.save(place);
    return place.getId();
  }

  private UUID givenUser(String email) {
    User user = new User();
    user.setEmail(email);
    user.setPassword("unused");
    user.setRole("USER");
    user.activate();
    this.userRepository.save(user);
    return this.userRepository.findByEmail(email).orElseThrow().getId();
  }
}
