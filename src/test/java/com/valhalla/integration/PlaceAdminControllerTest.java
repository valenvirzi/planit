package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.planplace.PlanPlaceRepository;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.presentation.place.EditPlaceRequest;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.HiddenHttpMethodFilter;
import org.springframework.web.util.HtmlUtils;

@WebIntegrationTest
@Transactional
public class PlaceAdminControllerTest {

  private static final String ADMIN_EMAIL = "admin@unlam.edu.ar";
  private static final String ERROR_INVALID_DATA =
    "Revisá los datos del lugar: hay campos vacíos o inválidos.";
  private static final int SEEDED_TOTAL = 12;
  private static final String SEEDED_PLACE = "Parrilla Don Julio";
  /** Both characters the R3 bridge exists for: HTML escaping and a line break. */
  private static final String DESCRIPTION_WITH_ESCAPES = "Linea1 & Linea2\nLinea3";

  @Autowired
  private WebApplicationContext wac;

  @Autowired
  private PlaceRepository placeRepository;

  @Autowired
  private PlaceService placeService;

  @Autowired
  private PlanRepository planRepository;

  @Autowired
  private PlanPlaceRepository planPlaceRepository;

  @Autowired
  private UserRepository userRepository;

  private MockMvc mockMvc;

  @BeforeEach
  public void setUp() {
    this.mockMvc =
      MockMvcBuilders
        .webAppContextSetup(this.wac)
        .apply(springSecurity())
        .addFilter(new HiddenHttpMethodFilter())
        .build();
  }

  // --- I-06 ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldListTheSeededPlaces() throws Exception {
    this.mockMvc.perform(get("/admin/places"))
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/places"))
      .andExpect(model().attributeExists("places"))
      .andExpect(content().string(containsString(SEEDED_PLACE)));

    assertThat(placesFrom(get("/api/places")), hasSize(SEEDED_TOTAL));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldShowTheNewPlaceForm() throws Exception {
    this.mockMvc.perform(get("/admin/places/new"))
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attributeExists("placeForm"))
      .andExpect(model().attribute("isEdit", false));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldShowTheEditPlaceFormPrefilled() throws Exception {
    Place place = givenPlace("Para Editar", PlaceCategory.BAR, null);

    this.mockMvc.perform(get("/admin/places/" + place.getId() + "/edit"))
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attribute("isEdit", true))
      .andExpect(model().attribute("placeId", place.getId()))
      .andExpect(model().attribute("placeForm", hasProperty("name", is("Para Editar"))));
  }

  /**
   * guide-js.md R3: the form state travels in {@code data-*}, so an ampersand and a newline in
   * the description survive the trip. An inline {@code [[${...}]]} literal would emit
   * {@code &amp;} into the JavaScript and break the line -- the page's Vue app would not mount.
   */
  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldBridgeTheDescriptionThroughTheDataAttribute() throws Exception {
    EditPlaceRequest request = new EditPlaceRequest();
    request.setName("Con Descripcion");
    request.setCategory(PlaceCategory.CAFE);
    request.setDescription(DESCRIPTION_WITH_ESCAPES);
    Place place = placeService.create(request);

    String html =
      this.mockMvc.perform(get("/admin/places/" + place.getId() + "/edit"))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();

    assertThat(attributeValue(html, "data-description"), is(DESCRIPTION_WITH_ESCAPES));
  }

  // --- I-07 ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldCreateAPlaceAndShowItInTheListAndInTheApi() throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Cafe Nuevo")
          .param("category", "CAFE")
          .param("address", "Av. Siempreviva 742")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    this.mockMvc.perform(get("/admin/places"))
      .andExpect(status().isOk())
      .andExpect(content().string(containsString("Cafe Nuevo")));

    List<Place> places = placesFrom(get("/api/places"));
    assertThat(places, hasSize(SEEDED_TOTAL + 1));
    assertThat(namesOf(places), hasItem("Cafe Nuevo"));
  }

  // --- I-08 ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldUpdateNameCategoryAndImageOfAPlace() throws Exception {
    Place place = givenPlace("Lugar Viejo", PlaceCategory.PARK, null);

    this.mockMvc.perform(
        post("/admin/places/" + place.getId())
          .with(csrf())
          .param("_method", "PUT")
          .param("name", "Lugar Renombrado")
          .param("category", "SHOPPING")
          .param("imageUrl", "https://example.com/foto.png")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    Place updated = placeRepository.findById(place.getId()).orElseThrow();
    assertThat(updated.getName(), is("Lugar Renombrado"));
    assertThat(updated.getCategory(), is(PlaceCategory.SHOPPING));
    assertThat(updated.getImageUrl(), is("https://example.com/foto.png"));

    assertThat(namesOf(placesFrom(get("/api/places"))), hasItem("Lugar Renombrado"));
  }

  // --- I-09 ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldDeleteAPlaceAndDropItFromTheListAndTheApi() throws Exception {
    Place place = givenPlace("Lugar Borrable", PlaceCategory.CAFE, null);

    this.mockMvc.perform(
        post("/admin/places/" + place.getId() + "/delete").with(csrf()).param("_method", "DELETE")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    assertThat(placeRepository.findById(place.getId()).isPresent(), is(false));

    List<Place> places = placesFrom(get("/api/places"));
    assertThat(places, hasSize(SEEDED_TOTAL));
    assertThat(namesOf(places), not(hasItem("Lugar Borrable")));
  }

  // --- I-10 ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldReRenderTheFormWithoutPersistingWhenNameIsMissing() throws Exception {
    this.mockMvc.perform(post("/admin/places").with(csrf()).param("category", "CAFE"))
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attribute("error", ERROR_INVALID_DATA))
      .andExpect(model().attributeExists("org.springframework.validation.BindingResult.placeForm"));

    assertThat(placeRepository.count(), is((long) SEEDED_TOTAL));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldReRenderTheFormWithoutPersistingWhenCategoryIsMissing() throws Exception {
    this.mockMvc.perform(post("/admin/places").with(csrf()).param("name", "Sin categoria"))
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attribute("error", ERROR_INVALID_DATA));

    assertThat(placeRepository.count(), is((long) SEEDED_TOTAL));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldReRenderTheEditFormWithErrorWhenTheUpdateInputIsInvalid() throws Exception {
    Place place = givenPlace("Editable", PlaceCategory.PARK, null);

    this.mockMvc.perform(
        post("/admin/places/" + place.getId())
          .with(csrf())
          .param("_method", "PUT")
          .param("name", "   ")
          .param("category", "PARK")
      )
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attribute("isEdit", true))
      .andExpect(model().attribute("placeId", place.getId()))
      .andExpect(model().attribute("error", ERROR_INVALID_DATA));

    assertThat(placeRepository.findById(place.getId()).orElseThrow().getName(), is("Editable"));
  }

  // --- I-11 ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldRefuseToDeleteAPlaceThatBelongsToAPlan() throws Exception {
    Place place = placeRepository.findAll().getFirst();
    Plan plan = givenPlanWithPlace(place);

    this.mockMvc.perform(
        post("/admin/places/" + place.getId() + "/delete").with(csrf()).param("_method", "DELETE")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"))
      .andExpect(flash().attribute("error", "El lugar está en un plan y no se puede eliminar."));

    assertThat(placeRepository.findById(place.getId()).isPresent(), is(true));
    assertThat(planPlaceRepository.findByPlanId(plan.getId()), hasSize(1));
  }

  // --- I-12 ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldStoreANullImageUrlWhenTheFieldIsOmitted() throws Exception {
    this.mockMvc.perform(
        post("/admin/places").with(csrf()).param("name", "Sin Foto").param("category", "MUSEUM")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    Place stored = placeByName("Sin Foto");
    assertThat(stored.getImageUrl(), is(nullValue()));

    Place fromApi = placesFrom(get("/api/places"))
      .stream()
      .filter(place -> place.getName().equals("Sin Foto"))
      .findFirst()
      .orElseThrow();
    assertThat(fromApi.getImageUrl(), is(nullValue()));
  }

  // --- [SCH] duracion tipica del lugar en el ABM ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void guardarLaDuracionTipicaQueTraeElFormulario() throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Cafe Con Duracion")
          .param("category", "CAFE")
          .param("defaultDurationMinutes", "30")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    assertThat(placeByName("Cafe Con Duracion").getDefaultDurationMinutes(), is(30));
  }

  /** El campo vacio significa "segun categoria": no puede quedar en 0. */
  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void dejarEnNullLaDuracionTipicaCuandoElCampoLlegaVacio() throws Exception {
    Place place = givenPlace("Lugar Sin Duracion", PlaceCategory.MUSEUM, null);

    this.mockMvc.perform(
        post("/admin/places/" + place.getId())
          .with(csrf())
          .param("_method", "PUT")
          .param("name", "Lugar Sin Duracion")
          .param("category", "MUSEUM")
          .param("defaultDurationMinutes", "")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    assertThat(
      placeRepository.findById(place.getId()).orElseThrow().getDefaultDurationMinutes(),
      is(nullValue())
    );
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void prellenarLaDuracionTipicaAlEditarElLugar() throws Exception {
    EditPlaceRequest request = new EditPlaceRequest();
    request.setName("Lugar Con Duracion");
    request.setCategory(PlaceCategory.RESTAURANT);
    request.setDefaultDurationMinutes(75);
    Place place = placeService.create(request);

    String html =
      this.mockMvc.perform(get("/admin/places/" + place.getId() + "/edit"))
        .andExpect(status().isOk())
        .andExpect(model().attribute("placeForm", hasProperty("defaultDurationMinutes", is(75))))
        .andReturn()
        .getResponse()
        .getContentAsString();

    assertThat(attributeValue(html, "data-default-duration-minutes"), is("75"));
    assertThat(html, containsString("name=\"defaultDurationMinutes\""));
  }

  /** El mismo piso que declara el input (min="5"); el vacio sigue siendo valido. */
  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void rechazarUnaDuracionTipicaMenorA5Minutos() throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Duracion Minuscula")
          .param("category", "CAFE")
          .param("defaultDurationMinutes", "3")
      )
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attribute("error", ERROR_INVALID_DATA));

    assertThat(placeRepository.count(), is((long) SEEDED_TOTAL));
  }

  // --- slice B: la identidad del POI de origen evita el alta duplicada ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldNotCreateASecondPlaceWhenTheSamePoiIsImportedTwice() throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Cafe Importado")
          .param("category", "CAFE")
          .param("externalId", "osm:node/9001")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Cafe Importado Renombrado")
          .param("category", "CAFE")
          .param("externalId", "osm:node/9001")
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    Place stored = placeRepository.findByExternalId("osm:node/9001").orElseThrow();
    assertThat(stored.getName(), is("Cafe Importado Renombrado"));
    assertThat("el segundo envio actualiza la misma fila", placeRepository.count(), is(13L));
    assertThat(namesOf(placesFrom(get("/api/places"))), not(hasItem("Cafe Importado")));
    assertThat(namesOf(placesFrom(get("/api/places"))), hasItem("Cafe Importado Renombrado"));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldPrefillTheExternalIdFromTheImporterLink() throws Exception {
    String html =
      this.mockMvc.perform(
          get("/admin/places/new")
            .param("externalId", "osm:node/9001")
            .param("name", "Cafe Importado")
            .param("category", "CAFE")
        )
        .andExpect(status().isOk())
        .andExpect(view().name("pages/admin/place-form"))
        .andExpect(model().attribute("placeForm", hasProperty("externalId", is("osm:node/9001"))))
        .andReturn()
        .getResponse()
        .getContentAsString();

    assertThat(inputValue(html, "externalId"), is("osm:node/9001"));
  }

  // --- aviso de "ya guardado" al abrir el alta desde el importador ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldWarnThatThePoiIsAlreadySavedWhenTheFormOpensWithAKnownExternalId()
    throws Exception {
    Place saved = givenSavedPoi("Cafe Importado", "osm:node/9001");

    this.mockMvc.perform(
        get("/admin/places/new")
          .param("name", "Cafe Importado")
          .param("category", "CAFE")
          .param("externalId", "osm:node/9001")
      )
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attribute("savedPlaceId", saved.getId()))
      .andExpect(
        model()
          .attribute(
            "placeForm",
            allOf(
              hasProperty("name", is("Cafe Importado")),
              hasProperty("category", is(PlaceCategory.CAFE)),
              hasProperty("externalId", is("osm:node/9001"))
            )
          )
      );
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldNotFlagASavedPlaceForANewIdentity() throws Exception {
    this.mockMvc.perform(
        get("/admin/places/new")
          .param("name", "Cafe Nuevo")
          .param("category", "CAFE")
          .param("externalId", "osm:node/404")
      )
      .andExpect(status().isOk())
      .andExpect(model().attribute("savedPlaceId", is(nullValue())));
  }

  // --- cobertura del camino "id inexistente" en GET /{id}/edit ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldRenderTheErrorPageWhenEditingAnUnknownPlace() throws Exception {
    this.mockMvc.perform(get("/admin/places/0192f0a1-0000-7000-8000-000000000999/edit"))
      .andExpect(status().isInternalServerError())
      .andExpect(view().name("pages/error"));
  }

  // --- helpers ---

  private Place givenPlace(String name, PlaceCategory category, String imageUrl) {
    EditPlaceRequest request = new EditPlaceRequest();
    request.setName(name);
    request.setCategory(category);
    request.setImageUrl(imageUrl);
    return placeService.create(request);
  }

  /** Un lugar que ya representa a un POI de OSM, para el aviso de "ya guardado". */
  private Place givenSavedPoi(String name, String externalId) {
    EditPlaceRequest request = new EditPlaceRequest();
    request.setName(name);
    request.setCategory(PlaceCategory.CAFE);
    request.setExternalId(externalId);
    return placeService.create(request);
  }

  private Plan givenPlanWithPlace(Place place) {
    User owner = new User();
    owner.setEmail("place-owner@test.com");
    owner.setPassword("password123");
    owner.setRole("USER");
    userRepository.save(owner);
    Plan plan = new Plan();
    plan.setName("Itinerary that blocks the delete");
    plan.setAdministrator(owner);
    planRepository.save(plan);
    PlanPlace entry = new PlanPlace();
    entry.setPlace(place);
    entry.setSortOrder(1);
    plan.addPlanPlace(entry);
    planRepository.save(plan);
    return plan;
  }

  private Place placeByName(String name) {
    return placeRepository
      .findByNameContainingIgnoreCase(name)
      .stream()
      .filter(place -> place.getName().equals(name))
      .findFirst()
      .orElseThrow();
  }

  private List<String> namesOf(List<Place> places) {
    return places.stream().map(Place::getName).toList();
  }

  /** Raw attribute value, decoded: what the browser's parser hands to {@code dataset}. */
  private String attributeValue(String html, String name) {
    Matcher matcher = Pattern.compile(name + "=\"([^\"]*)\"").matcher(html);
    assertThat("attribute " + name + " is rendered", matcher.find(), is(true));
    return HtmlUtils.htmlUnescape(matcher.group(1));
  }

  /** El value del input cuyo {@code name} es el pedido, sin depender del orden de atributos. */
  private String inputValue(String html, String fieldName) {
    Matcher tag = Pattern.compile("<input[^>]*name=\"" + fieldName + "\"[^>]*>").matcher(html);
    assertThat("input " + fieldName + " is rendered", tag.find(), is(true));
    return attributeValue(tag.group(), "value");
  }

  /** GET a la API y parsea el array de lugares con Jackson (mismo seam que PlaceRestControllerTest). */
  private List<Place> placesFrom(MockHttpServletRequestBuilder request) throws Exception {
    String body =
      this.mockMvc.perform(request)
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andReturn()
        .getResponse()
        .getContentAsString();
    return Arrays.asList(new ObjectMapper().readValue(body, Place[].class));
  }
}
