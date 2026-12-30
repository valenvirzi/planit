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
import com.valhalla.domain.place.City;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
  private static final String SEEDED_PLACE = "Don Julio";
  /** Un punto valido de la ciudad: las coordenadas son obligatorias en todo alta y edicion. */
  private static final String LATITUDE = "-34.6037";
  private static final String LONGITUDE = "-58.3816";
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
  /** Cuántos lugares había antes de cada prueba. */
  private int seededTotal;

  @BeforeEach
  public void setUp() {
    this.seededTotal = (int) placeRepository.count();
    this.mockMvc =
      MockMvcBuilders
        .webAppContextSetup(this.wac)
        .defaultRequest(Visiting.buenosAires())
        .apply(springSecurity())
        .addFilter(new HiddenHttpMethodFilter())
        .build();
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldListTheSeededPlaces() throws Exception {
    this.mockMvc.perform(get("/admin/places").param("q", SEEDED_PLACE))
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/places"))
      .andExpect(model().attributeExists("list"))
      .andExpect(content().string(containsString(SEEDED_PLACE)));

    assertThat(placesFrom(get("/api/places")), hasSize(seededTotal));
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

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldCreateAPlaceAndShowItInTheListAndInTheApi() throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Cafe Nuevo")
          .param("category", "CAFE")
          .param("address", "Av. Siempreviva 742")
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    this.mockMvc.perform(get("/admin/places").param("q", "Cafe Nuevo"))
      .andExpect(status().isOk())
      .andExpect(content().string(containsString("Cafe Nuevo")));

    List<Place> places = placesFrom(get("/api/places"));
    assertThat(places, hasSize(seededTotal + 1));
    assertThat(namesOf(places), hasItem("Cafe Nuevo"));
  }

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
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    Place updated = placeRepository.findById(place.getId()).orElseThrow();
    assertThat(updated.getName(), is("Lugar Renombrado"));
    assertThat(updated.getCategory(), is(PlaceCategory.SHOPPING));
    assertThat(updated.getImageUrl(), is("https://example.com/foto.png"));

    assertThat(namesOf(placesFrom(get("/api/places"))), hasItem("Lugar Renombrado"));
  }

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
    assertThat(places, hasSize(seededTotal));
    assertThat(namesOf(places), not(hasItem("Lugar Borrable")));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldReRenderTheFormWithoutPersistingWhenNameIsMissing() throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("category", "CAFE")
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
      )
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attribute("error", ERROR_INVALID_DATA))
      .andExpect(model().attributeExists("org.springframework.validation.BindingResult.placeForm"));

    assertThat(placeRepository.count(), is((long) seededTotal));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldReRenderTheFormWithoutPersistingWhenCategoryIsMissing() throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Sin categoria")
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
      )
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attribute("error", ERROR_INVALID_DATA));

    assertThat(placeRepository.count(), is((long) seededTotal));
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
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
      )
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attribute("isEdit", true))
      .andExpect(model().attribute("placeId", place.getId()))
      .andExpect(model().attribute("error", ERROR_INVALID_DATA));

    assertThat(placeRepository.findById(place.getId()).orElseThrow().getName(), is("Editable"));
  }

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

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void theListSaysWhichPlacesCannotBeDeletedBeforeAsking() throws Exception {
    Place free = givenPlace("Ñandúbay libre", PlaceCategory.BAR, null);
    Place once = givenPlace("Ñandúbay en uno", PlaceCategory.BAR, null);
    Place twice = givenPlace("Ñandúbay en dos", PlaceCategory.BAR, null);
    // Dos veces en el mismo plan es un solo plan.
    givenPlanWithPlace(once, once, twice);
    givenPlanWithPlace(twice);

    String freeRow = placesList("Ñandúbay libre");
    assertThat(freeRow, containsString("/admin/places/" + free.getId() + "/delete"));
    assertThat(freeRow, not(containsString("no se puede eliminar")));

    String onceRow = placesList("Ñandúbay en uno");
    assertThat(onceRow, containsString("Está en 1 plan: no se puede eliminar."));
    assertThat(onceRow, not(containsString("/admin/places/" + once.getId() + "/delete")));

    String twiceRow = placesList("Ñandúbay en dos");
    assertThat(twiceRow, containsString("Está en 2 planes: no se puede eliminar."));
    assertThat(twiceRow, not(containsString("/admin/places/" + twice.getId() + "/delete")));

    // Sin resultados no hay nada que contar.
    assertThat(placesList("nada que coincida"), containsString("No encontramos lugares"));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldStoreANullImageUrlWhenTheFieldIsOmitted() throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Sin Foto")
          .param("category", "MUSEUM")
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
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

  // --- Duracion tipica del lugar en el ABM ---

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void guardarLaDuracionTipicaQueTraeElFormulario() throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Cafe Con Duracion")
          .param("category", "CAFE")
          .param("defaultDurationMinutes", "30")
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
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
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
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
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
      )
      .andExpect(status().isOk())
      .andExpect(view().name("pages/admin/place-form"))
      .andExpect(model().attribute("error", ERROR_INVALID_DATA));

    assertThat(placeRepository.count(), is((long) seededTotal));
  }

  // --- coordenadas obligatorias y posibles ---

  @ParameterizedTest
  @CsvSource(
    delimiter = '|',
    value = {
      "90.1  | -58.38 | latitude  | La latitud va de -90 a 90.",
      "-90.1 | -58.38 | latitude  | La latitud va de -90 a 90.",
      "NaN   | -58.38 | latitude  | Ingresá un número válido.",
      "sur   | -58.38 | latitude  | Ingresá un número válido.",
      "''    | -58.38 | latitude  | Escribí la latitud o marcá el punto en el mapa.",
      "-34.6 | 200    | longitude | La longitud va de -180 a 180.",
      "-34.6 | -180.1 | longitude | La longitud va de -180 a 180.",
      "-34.6 | oeste  | longitude | Ingresá un número válido.",
      "-34.6 | ''     | longitude | Escribí la longitud o marcá el punto en el mapa.",
    }
  )
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldRejectAnImpossibleCoordinateNamingTheFieldAndKeepingWhatWasTyped(
    String latitude,
    String longitude,
    String rejectedField,
    String message
  ) throws Exception {
    String html =
      this.mockMvc.perform(
          post("/admin/places")
            .with(csrf())
            .param("name", "Punto Imposible")
            .param("category", "CAFE")
            .param("latitude", latitude)
            .param("longitude", longitude)
        )
        .andExpect(status().isOk())
        .andExpect(view().name("pages/admin/place-form"))
        .andExpect(model().attributeHasFieldErrors("placeForm", rejectedField))
        .andExpect(model().attributeErrorCount("placeForm", 1))
        .andReturn()
        .getResponse()
        .getContentAsString();

    assertThat(attributeValue(html, "data-" + rejectedField + "-error"), is(message));
    // Un campo vacio no rinde su data-*, y el form lo lee igual como vacio.
    assertThat(html.contains("data-latitude="), is(!latitude.isEmpty()));
    assertThat(html.contains("data-longitude="), is(!longitude.isEmpty()));
    if (!latitude.isEmpty()) {
      assertThat(attributeValue(html, "data-latitude"), is(latitude));
    }
    if (!longitude.isEmpty()) {
      assertThat(attributeValue(html, "data-longitude"), is(longitude));
    }
    assertThat(placeRepository.count(), is((long) seededTotal));
  }

  @ParameterizedTest
  @CsvSource(
    delimiter = '|',
    value = {
      "90        | 180       | 90       | 180",
      "-90       | -180      | -90      | -180",
      "-34,6037  | -58,3816  | -34.6037 | -58.3816",
      "' -34.6 ' | '-58.38 ' | -34.6    | -58.38",
    }
  )
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldAcceptTheLimitsAndAnArgentineDecimalComma(
    String latitude,
    String longitude,
    double storedLatitude,
    double storedLongitude
  ) throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Punto Posible")
          .param("category", "CAFE")
          .param("latitude", latitude)
          .param("longitude", longitude)
      )
      .andExpect(redirectedUrl("/admin/places"));

    Place stored = placeByName("Punto Posible");
    assertThat(stored.getLatitude(), is(storedLatitude));
    assertThat(stored.getLongitude(), is(storedLongitude));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldNotMoveAPlaceToAnImpossiblePointWhenEditing() throws Exception {
    Place place = placeRepository.findAll().getFirst();
    Double latitude = place.getLatitude();

    this.mockMvc.perform(
        post("/admin/places/" + place.getId())
          .with(csrf())
          .param("_method", "PUT")
          .param("name", place.getName())
          .param("category", place.getCategory().name())
          .param("latitude", "10")
          .param("longitude", "200")
      )
      .andExpect(status().isOk())
      .andExpect(model().attribute("isEdit", true))
      .andExpect(model().attributeHasFieldErrors("placeForm", "longitude"));

    assertThat(placeRepository.findById(place.getId()).orElseThrow().getLatitude(), is(latitude));
  }

  /** Una fila anterior a la regla se abre igual y dice que le falta el punto. */
  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldSayThatAStoredPlaceHasNoLocationYet() throws Exception {
    Place place = givenPlace("Lugar Sin Punto", PlaceCategory.CAFE, null);

    this.mockMvc.perform(get("/admin/places/" + place.getId() + "/edit"))
      .andExpect(status().isOk())
      .andExpect(content().string(containsString("Este lugar no tiene ubicación")));
    this.mockMvc.perform(get("/admin/places/new"))
      .andExpect(content().string(not(containsString("Este lugar no tiene ubicación"))));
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
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Cafe Importado Renombrado")
          .param("category", "CAFE")
          .param("externalId", "osm:node/9001")
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"));

    Place stored = placeRepository.findByExternalId("osm:node/9001").orElseThrow();
    assertThat(stored.getName(), is("Cafe Importado Renombrado"));
    assertThat(
      "el segundo envio actualiza la misma fila",
      placeRepository.count(),
      is(seededTotal + 1L)
    );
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

  private Plan givenPlanWithPlace(Place... stops) {
    User owner = userRepository.findByEmail("place-owner@test.com").orElseGet(User::new);
    owner.setEmail("place-owner@test.com");
    owner.setPassword("password123");
    owner.setRole("USER");
    userRepository.save(owner);
    Plan plan = new Plan();
    plan.setName("Itinerary that blocks the delete");
    plan.setAdministrator(owner);
    planRepository.save(plan);
    for (Place place : stops) {
      PlanPlace entry = new PlanPlace();
      entry.setPlace(place);
      entry.setSortOrder(plan.getPlanPlaces().size() + 1);
      plan.addPlanPlace(entry);
    }
    planRepository.save(plan);
    return plan;
  }

  private String placesList(String query) throws Exception {
    return this.mockMvc.perform(get("/admin/places").param("q", query))
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldSendSuccessToastsOnPlaceCreateAndUpdate() throws Exception {
    this.mockMvc.perform(
        post("/admin/places")
          .with(csrf())
          .param("name", "Lugar Con Toast")
          .param("category", "CAFE")
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"))
      .andExpect(flash().attribute("successToast", "Lugar creado."));

    Place created = placeByName("Lugar Con Toast");

    this.mockMvc.perform(
        post("/admin/places/" + created.getId())
          .with(csrf())
          .param("_method", "PUT")
          .param("name", "Lugar Editado Toast")
          .param("category", "CAFE")
          .param("latitude", LATITUDE)
          .param("longitude", LONGITUDE)
      )
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrl("/admin/places"))
      .andExpect(flash().attribute("successToast", "Lugar actualizado."));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldShowFriendlyImageHintWithoutInternalFilePath() throws Exception {
    this.mockMvc.perform(get("/admin/places/new"))
      .andExpect(status().isOk())
      .andExpect(content().string(containsString("se muestra una imagen genérica")))
      .andExpect(content().string(not(containsString("/images/categories/"))));
  }

  /** El form ofrece la ciudad de quien carga, o la del punto importado, y guarda la elegida. */
  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldKeepTheChosenCity() throws Exception {
    this.mockMvc.perform(get("/admin/places/new"))
      .andExpect(content().string(containsString("data-city=\"BUENOS_AIRES\"")));
    this.mockMvc.perform(get("/admin/places/new").param("city", "rome"))
      .andExpect(content().string(containsString("data-city=\"ROME\"")));

    this.mockMvc.perform(savedFrom("/admin/places", "").param("city", "ROME"));
    Place saved = placeByName("Desde el mapa");
    assertThat(saved.getCity(), is(City.ROME));
    this.mockMvc.perform(get("/admin/places/" + saved.getId() + "/edit"))
      .andExpect(content().string(containsString("data-city=\"ROME\"")));

    this.mockMvc.perform(
        savedFrom("/admin/places/" + saved.getId(), "")
          .param("_method", "PUT")
          .param("city", "PARIS")
      );
    assertThat(placeByName("Desde el mapa").getCity(), is(City.PARIS));
  }

  /** El form abierto desde el importador vuelve a la zona que se miraba, se guarde o se cancele. */
  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldGoBackToTheImportedZoneAfterTheForm() throws Exception {
    String zone = "-34.591490,-58.430630,16,restaurant";
    String html =
      this.mockMvc.perform(
          get("/admin/places/new").param("name", "Desde el mapa").param("importView", zone)
        )
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
    assertThat(inputValue(html, "importView"), is(zone));
    assertThat(html, containsString("href=\"/admin/places/import?view=" + zone + "\""));

    this.mockMvc.perform(savedFrom("/admin/places", zone))
      .andExpect(redirectedUrl("/admin/places/import?view=" + zone))
      .andExpect(flash().attribute("successToast", "Lugar creado."));
    this.mockMvc.perform(
        savedFrom("/admin/places/" + placeByName("Desde el mapa").getId(), zone)
          .param("_method", "PUT")
      )
      .andExpect(redirectedUrl("/admin/places/import?view=" + zone));

    // Un rechazo no pierde la vuelta.
    this.mockMvc.perform(
        post("/admin/places").with(csrf()).param("name", "").param("importView", zone)
      )
      .andExpect(status().isOk())
      .andExpect(content().string(containsString("/admin/places/import?view=" + zone)));
  }

  /** Lo mismo desde el aviso de "ya guardado": abrir ese lugar no pierde la zona. */
  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void theLinkToTheSavedPlaceKeepsTheImportedZone() throws Exception {
    String zone = "-34.591490,-58.430630,16,restaurant";
    Place saved = givenSavedPoi("Cafe Importado", "osm:node/9001");

    this.mockMvc.perform(
        get("/admin/places/new").param("externalId", "osm:node/9001").param("importView", zone)
      )
      .andExpect(
        content()
          .string(containsString("/admin/places/" + saved.getId() + "/edit?importView=" + zone))
      );
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void shouldGoBackToTheListWhenTheZoneIsNotOne() throws Exception {
    this.mockMvc.perform(savedFrom("/admin/places", "-34.5,-58.4,16,x&from=//otra"))
      .andExpect(redirectedUrl("/admin/places"));
  }

  private MockHttpServletRequestBuilder savedFrom(String url, String zone) {
    return post(url)
      .with(csrf())
      .param("name", "Desde el mapa")
      .param("category", "BAR")
      .param("latitude", LATITUDE)
      .param("longitude", LONGITUDE)
      .param("importView", zone);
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
