package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThan;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.BoundingBox;
import com.valhalla.e2e.views.PlaceFormPage;
import com.valhalla.e2e.views.PlaceImportPage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * El importador visto desde el navegador. Los dos endpoints se stubbean con {@code
 * page.route}, y el test que prueba la lectura desde la base siembra la fila por JDBC: el navegador
 * nunca sale a internet. El stub tambien es el unico modo de ejercitar el error sin
 * depender de que Overpass este saturado justo en la corrida, y de contar cuantas consultas se
 * hicieron.
 *
 * <p>La distincion que estos tests cuidan es la del cambio: entrar, mover el mapa y recargar leen de
 * la base ({@code /pois}); solo el boton consulta Overpass ({@code /refresh}).
 */
public class PlaceImportE2E extends E2eBase {

  private static final String PARRILLA = "Parrilla del Puerto";

  private static final int PHONE_WIDTH = 390;
  private static final int SMALL_PHONE_WIDTH = 320;
  private static final int PHONE_HEIGHT = 844;

  /** Id con el que el backend marca que un POI ya es una fila de places. */
  private static final String SAVED_PLACE_ID = "0192f0c4-7b3a-7c2e-9f10-2a1b3c4d5e6f";

  /**
   * Tres POIs, cada uno con su categoria: uno completo, uno sin datos opcionales y uno sin
   * coordenadas (no se dibuja). Ninguno es todavia un lugar guardado.
   */
  private static final String FIXTURE_POIS = fixturePois("null");

  /** El mismo fixture, con la parrilla ya convertida en lugar: el importador tiene que marcarlo. */
  private static final String FIXTURE_POIS_SAVED = fixturePois("\"" + SAVED_PLACE_ID + "\"");

  /** Una zona ya cargada: fecha vieja a proposito, para que "hace X" siempre sea pasado. */
  private static final String ENVELOPE_LOADED = envelope(FIXTURE_POIS, "\"2020-01-01T10:00:00Z\"");

  /** La misma zona, con un punto que ya existe en el catalogo. */
  private static final String ENVELOPE_SAVED = envelope(
    FIXTURE_POIS_SAVED,
    "\"2020-01-01T10:00:00Z\""
  );

  /** Zona nunca cargada: hay que distinguirla de una zona cargada sin resultados. */
  private static final String ENVELOPE_EMPTY = envelope("[]", "null");

  @Test
  void shouldReadTheStoredPoisOnEntryWithoutQueryingOverpass() {
    arrange().signInAsAdmin();
    List<String> refreshes = new ArrayList<>();
    stubStored(ENVELOPE_LOADED);
    stubRefresh(ENVELOPE_LOADED, refreshes);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(3);

    assertThat("al entrar no se consulta Overpass", refreshes, hasSize(0));
    assertThat("con resultados aparece el buscador", view.hasSearchInput(), is(true));
    view.waitForFreshnessNotice();
    assertThat(view.freshnessText(), containsString("hace"));
    assertThat(
      "la zona ya cargada se puede actualizar",
      view.buttonLabel(),
      is("Actualizar puntos de esta zona")
    );
  }

  @Test
  void shouldQueryOnlyWhenTheLoadButtonIsPressed() {
    arrange().signInAsAdmin();
    List<String> refreshes = new ArrayList<>();
    stubStored(ENVELOPE_EMPTY);
    stubRefresh(ENVELOPE_LOADED, refreshes);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForNeverLoadedNotice();

    assertThat("al entrar no se consulta nada", refreshes, hasSize(0));
    assertThat("sin puntos no hay buscador", view.hasSearchInput(), is(false));
    assertThat(
      "la zona sin cargar se anuncia",
      view.buttonLabel(),
      is("Cargar puntos de esta zona")
    );

    view.clickLoad();
    view.waitForPois(3);

    assertThat("una sola consulta por click", refreshes, hasSize(1));
    assertThat("con resultados aparece el buscador", view.hasSearchInput(), is(true));
    assertThat(
      "despues de cargar, el boton actualiza",
      view.buttonLabel(),
      is("Actualizar puntos de esta zona")
    );
  }

  @Test
  void shouldListTheStubbedPoisAndOpenThePrefilledForm() {
    arrange().signInAsAdmin();
    stubStored(ENVELOPE_EMPTY);
    stubRefresh(ENVELOPE_LOADED);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForLoadButton();
    view.clickLoad();
    view.waitForPois(3);

    assertThat(view.statusText(), is("3 puntos encontrados"));
    assertThat("el POI sin coordenadas no tiene marker", view.markerCount(), is(2));

    view.selectPoi(PARRILLA);
    view.waitForPreview();

    assertThat(
      "la fila abre la vista previa, no el alta",
      page.url(),
      containsString("/admin/places/import")
    );
    assertThat("el panel es el del punto elegido", view.previewName(), is(PARRILLA));
    assertThat(view.previewAddress(), is("Av. Corrientes 1234"));
    assertThat(view.previewHours(), is("Todos los días 12:00 a 23:00"));
    assertThat(view.previewPhone(), is("+54 11 4444-5555"));
    assertThat(view.previewWebsite(), is("https://parrilla.example.com"));
    assertThat(view.previewCoordinates(), is("-34.6037, -58.3816"));
    // El color sale del token de RESTAURANT, el mismo que pinta el marker de /explore.
    assertThat(
      "el punto de categoria pinta con su token",
      view.previewCategoryColor(),
      is("rgb(231, 76, 60)")
    );
    assertThat("el punto todavia no es un lugar", view.hasCreateAction(), is(true));

    view.clickEditBeforeCreating();
    view.waitForPath("/admin/places/new");
    page.waitForFunction("() => document.querySelector('#name')?.value === '" + PARRILLA + "'");

    PlaceFormPage form = new PlaceFormPage(page);
    assertThat(form.getName(), is(PARRILLA));
    assertThat("la categoria sugiere la del punto", form.getCategory(), is("RESTAURANT"));
    assertThat(form.getAddress(), is("Av. Corrientes 1234"));
    assertThat(form.getLatitude(), is("-34.6037"));
    assertThat(form.getLongitude(), is("-58.3816"));
    assertThat(form.getOpeningHours(), is("Mo-Su 12:00-23:00"));
    assertThat(form.getPhone(), is("+54 11 4444-5555"));
    assertThat(form.getWebsite(), is("https://parrilla.example.com"));
    assertThat("la identidad del POI viaja al alta", form.getExternalId(), is("osm:way/1"));
  }

  /** El marker abre el mismo panel que la fila: el mapa tampoco navega al alta. */
  @Test
  void shouldPreviewAMarkerWithoutLeavingThePage() {
    arrange().signInAsAdmin();
    stubStored(ENVELOPE_EMPTY);
    stubRefresh(ENVELOPE_LOADED);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForLoadButton();
    view.clickLoad();
    view.waitForPois(3);
    assertThat(view.markerCount(), is(2));

    view.clickFirstMarker();
    view.waitForPreview();

    assertThat("el marker abre la vista previa", view.previewName(), is(PARRILLA));
    assertThat(
      "el click no navega: la pagina sigue en el importador",
      page.url(),
      containsString("/admin/places/import")
    );

    view.closePreview();
    assertThat("el panel se puede cerrar sin dejar nada abierto", view.hasPreview(), is(false));
  }

  /**
   * El punto que ya es un lugar del catalogo se marca en la fila y en el panel, y no ofrece un
   * alta que duplicaria la fila.
   */
  @Test
  void shouldMarkThePoiThatIsAlreadyAPlace() {
    arrange().signInAsAdmin();
    stubStored(ENVELOPE_EMPTY);
    stubRefresh(ENVELOPE_SAVED);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForLoadButton();
    view.clickLoad();
    view.waitForPois(3);

    assertThat("solo la parrilla ya es un lugar", view.savedBadgeCount(), is(1));

    view.selectPoi(PARRILLA);
    view.waitForPreview();

    assertThat(view.previewName(), is(PARRILLA));
    assertThat(view.previewText(), containsString("Ya está guardado"));
    assertThat(
      "el link lleva al lugar que ya existe",
      view.savedPlaceHref(),
      containsString("/admin/places/" + SAVED_PLACE_ID + "/edit?importView=")
    );
    assertThat("no se ofrece crear un lugar que ya existe", view.hasCreateAction(), is(false));
  }

  @Test
  void shouldFilterThePoisByName() {
    arrange().signInAsAdmin();
    stubStored(ENVELOPE_EMPTY);
    stubRefresh(ENVELOPE_LOADED);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForLoadButton();
    view.clickLoad();
    view.waitForPois(3);

    view.filterByName("PARRILLA");
    view.waitForPois(1);
    assertThat("el filtro no distingue mayusculas", view.poiCount(), is(1));
    assertThat("el mapa muestra solo el punto filtrado", view.markerCount(), is(1));
    assertThat(view.statusText(), is("1 de 3 puntos"));

    view.filterByName("cafe");
    view.waitForPois(1);
    assertThat("el filtro no distingue acentos", view.poiCount(), is(1));
    assertThat("el cafe no tiene coordenadas", view.markerCount(), is(0));

    view.filterByName("zzz");
    view.waitForPois(0);
    assertThat(view.markerCount(), is(0));

    view.filterByName("");
    view.waitForPois(3);
    assertThat("al limpiar el filtro vuelven todos", view.markerCount(), is(2));
  }

  /**
   * Mover el mapa relee la zona visible, pero de la base: el unico camino a Overpass es el boton.
   * Antes cada arrastre era una consulta de 30 s.
   */
  @Test
  void shouldReadTheAreaOnScreenAndOnlyQueryOverpassOnDemand() {
    arrange().signInAsAdmin();
    List<String> reads = new ArrayList<>();
    List<String> refreshes = new ArrayList<>();
    stubStored(ENVELOPE_LOADED, reads);
    stubRefresh(ENVELOPE_LOADED, refreshes);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(3);
    page.waitForCondition(() -> !reads.isEmpty());

    String first = reads.getLast();
    assertThat("la lectura lleva el area visible", hasAllBorders(first), is(true));
    double citySpan = latitudeSpan(first);

    int before = reads.size();
    view.zoomTo(14);
    page.waitForCondition(() -> reads.size() > before);
    assertThat(
      "acercarse relee una zona mas chica",
      latitudeSpan(reads.getLast()),
      lessThan(citySpan)
    );

    int afterZoom = reads.size();
    view.dragMap(600);
    view.dragMap(-600);
    page.waitForCondition(() -> reads.size() > afterZoom);

    assertThat("la lista se mantiene al mover el mapa", view.poiCount(), is(3));
    assertThat("mover el mapa no consulta Overpass", refreshes, hasSize(0));

    view.clickLoad();
    page.waitForCondition(() -> refreshes.size() == 1);
  }

  @Test
  void shouldShowTheErrorMessageWhenTheProxyFails() {
    arrange().signInAsAdmin();
    stubStored(ENVELOPE_EMPTY);
    stubRefresh(502, "{\"error\":\"Overpass is not available right now\"}");

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForLoadButton();
    view.clickLoad();
    view.waitForError();

    assertThat(view.hasError(), is(true));
    assertThat(
      view.errorText(),
      containsString("No se pudieron traer los puntos de OpenStreetMap")
    );
    assertThat("no queda ningun POI en la lista", view.poiCount(), is(0));
  }

  /**
   * Lo guardado se pinta al entrar y vuelve a aparecer al recargar la pagina, sin una sola
   * consulta: es el punto del cambio. La fila se siembra por JDBC porque llegar a Overpass desde un
   * test esta prohibido.
   */
  @Test
  void shouldRenderTheStoredPoisAgainAfterAReload() {
    arrange().signInAsAdmin();
    ResetDatabase.seedPoi(PARRILLA, -34.6037, -58.3816, "amenity", "restaurant");
    List<String> requested = new ArrayList<>();
    page.onRequest(request -> requested.add(request.url()));

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(1);

    assertThat(view.poiCount(), is(1));
    assertThat("el punto guardado se dibuja", view.markerCount(), is(1));
    assertThat(
      "la lista vino de la base",
      requested.stream().anyMatch(url -> url.contains("/admin/places/import/pois")),
      is(true)
    );

    view.navigateToImport();
    view.waitForPois(1);

    assertThat("recargar pinta lo mismo", view.poiCount(), is(1));
    assertThat("el punto sigue en el mapa", view.markerCount(), is(1));
    assertThat(
      "recargar no consulta Overpass",
      requested.stream().anyMatch(url -> url.contains("/admin/places/import/refresh")),
      is(false)
    );
  }

  /**
   * El alta directa, contra el servidor de verdad: el punto se vuelve un lugar sin salir del mapa,
   * y volver del form deja la misma zona, el mismo zoom y el mismo tipo.
   */
  @Test
  void shouldCreateThePlaceWithoutLeavingTheMap() {
    arrange().signInAsAdmin();
    ResetDatabase.seedPoi(PARRILLA, -34.6037, -58.3816, "amenity", "restaurant");

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(1);
    view.zoomTo(15);
    view.waitForPois(1);
    view.selectPoi(PARRILLA);
    view.waitForPreview();
    view.clickCreateFromPreview();
    view.waitForSavedLink();

    assertThat("la fila queda guardada", view.savedBadgeCount(), is(1));
    assertThat("el foco pasa al link del lugar", view.focusedElement(), is("poi-saved-link"));
    String zone = page.url();
    assertThat(zone, containsString("/admin/places/import?view="));
    assertThat(zone, containsString(",15,restaurant"));

    view.clickSavedLink();
    page.waitForURL("**/admin/places/*/edit**");
    assertThat(new PlaceFormPage(page).getName(), is(PARRILLA));

    page.getByText("Cancelar").click();
    view.waitForPois(1);
    assertThat("cancelar vuelve a la misma zona", page.url(), is(zone));
    assertThat("el lugar sigue guardado", view.savedBadgeCount(), is(1));
  }

  /** Lo elegido con un filtro no se pierde al sacarlo, y un doble click crea una sola vez. */
  @Test
  void shouldCreateTheChosenPoisOnce() {
    arrange().signInAsAdmin();
    List<String> created = new ArrayList<>();
    stubStored(ENVELOPE_LOADED);
    stubCreate(
      200,
      """
      {"results":[
        {"key":"osm:node/2","outcome":"CREATED","placeId":"%s"},
        {"key":"osm:way/1","outcome":"EXISTING","placeId":"%s"}]}
      """.formatted(SAVED_PLACE_ID, SAVED_PLACE_ID),
      created
    );

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(3);
    view.filterByName("bar");
    view.waitForPois(1);
    view.chooseAll();
    view.filterByName("");
    view.waitForPois(3);

    assertThat("solo se eligio lo filtrado", view.createChosenLabel(), is("Crear 1 lugar"));
    view.choose(PARRILLA);
    assertThat(view.createChosenLabel(), is("Crear 2 lugares"));

    view.doubleClickCreateChosen();

    assertThat(view.waitForCreateResult(), is("Se creó 1 lugar. 1 ya estaba en el catálogo."));
    assertThat(
      "viajan las claves y nada mas, una sola vez",
      created,
      contains("key=osm%3Anode%2F2&key=osm%3Away%2F1")
    );
    assertThat("los dos quedan guardados", view.savedBadgeCount(), is(2));
    assertThat("el foco pasa al resultado", view.focusedElement(), is("import-result"));
  }

  @Test
  void shouldKeepTheSelectionWhenTheCreationFails() {
    arrange().signInAsAdmin();
    stubStored(ENVELOPE_LOADED);
    stubCreate(500, "{\"error\":\"x\"}", new ArrayList<>());

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(3);
    view.choose(PARRILLA);
    view.clickCreateChosen();
    view.waitForError();

    assertThat(view.errorText(), is("No se pudieron crear los lugares. Probá de nuevo."));
    assertThat("se puede reintentar", view.createChosenLabel(), is("Crear 1 lugar"));
    assertThat(view.isChosen(PARRILLA), is(true));
    assertThat(view.savedBadgeCount(), is(0));
  }

  /**
   * Al reintentar, el error desaparece y el link al form sube hasta donde estaba el botón: el segundo
   * toque de un doble click no abre el form.
   */
  @Test
  void shouldNotOpenTheFormWhileThePlaceIsBeingCreated() {
    arrange().signInAsAdmin();
    stubStored(ENVELOPE_LOADED);
    List<Route> held = new ArrayList<>();
    page.route("**/admin/places/import/places", held::add);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(3);
    view.selectPoi(PARRILLA);
    view.waitForPreview();
    view.clickCreateFromPreview();
    page.waitForCondition(() -> !held.isEmpty());

    BoundingBox link = page.locator("#poi-edit").boundingBox();
    page.mouse().click(link.x + link.width / 2, link.y + link.height / 2);
    held.get(0).fulfill(new Route.FulfillOptions().setStatus(500).setBody("{}"));

    page.waitForSelector("#poi-preview [role='alert']:has-text('No se pudo crear el lugar')");
    assertThat(page.url(), containsString("/admin/places/import"));
  }

  /** Lo que se cargó o se eligió en una ciudad no aparece, ni se crea, desde otra. */
  @Test
  void shouldLeaveThePoisOfACityBehindWhenChoosingAnother() {
    arrange().signInAsAdmin();
    stubStored(ENVELOPE_LOADED);
    List<Route> refreshes = new ArrayList<>();
    page.route("**/admin/places/import/refresh**", refreshes::add);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(3);
    view.clickLoad();
    page.waitForCondition(() -> !refreshes.isEmpty());
    assertThat("la carga es de esta ciudad", view.canChooseCity(), is(false));

    refreshes
      .get(0)
      .fulfill(
        new Route.FulfillOptions()
          .setContentType("application/json; charset=utf-8")
          .setBody(ENVELOPE_LOADED)
      );
    page.waitForCondition(view::canChooseCity);
    view.chooseAll();

    List<Route> reads = new ArrayList<>();
    page.route("**/admin/places/import/pois**", reads::add);
    view.dragMap(200);
    page.waitForCondition(() -> reads.size() == 1);
    view.chooseCity("Roma");
    reads
      .get(0)
      .fulfill(
        new Route.FulfillOptions()
          .setContentType("application/json; charset=utf-8")
          .setBody(ENVELOPE_LOADED)
      );
    page.waitForCondition(() -> reads.size() == 2);
    assertThat(reads.get(1).request().url(), containsString("city=rome"));
    reads.get(1).fulfill(new Route.FulfillOptions().setStatus(500).setBody("{}"));
    view.waitForError();

    assertThat("los puntos de la otra ciudad no vuelven", view.poiCount(), is(0));
    assertThat("ni queda nada elegido para crear", view.hasCreateChosen(), is(false));
  }

  /** Mover el mapa conserva lo elegido que sigue en la zona y avisa de lo que se fue. */
  @Test
  void shouldTellWhichChosenPoisLeftTheZone() {
    arrange().signInAsAdmin();
    AtomicReference<String> stored = new AtomicReference<>(ENVELOPE_LOADED);
    page.route(
      "**/admin/places/import/pois**",
      route ->
        route.fulfill(
          new Route.FulfillOptions()
            .setContentType("application/json; charset=utf-8")
            .setBody(stored.get())
        )
    );

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(3);
    view.chooseAll();
    assertThat(view.createChosenLabel(), is("Crear 3 lugares"));

    stored.set(envelope(closePois(1), "null"));
    view.dragMap(200);
    view.waitForPois(1);

    assertThat(
      view.waitForSelectionNote(),
      is("2 puntos elegidos ya no están en la lista y salieron de la selección.")
    );
    assertThat("el que sigue en la zona sigue elegido", view.isChosen("Punto 1"), is(true));
    assertThat(view.createChosenLabel(), is("Crear 1 lugar"));
  }

  @Test
  void shouldGroupThePoisThatFallTogetherAndZoomIn() {
    arrange().signInAsAdmin();
    stubStored(envelope(closePois(4), "null"));

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(4);

    assertThat("los puntos juntos son un grupo", view.groupLabels(), contains("4"));
    assertThat(view.markerCount(), is(0));

    view.clickFirstGroup();
    view.waitForMarkers(4);
    assertThat("de cerca cada punto va suelto", view.groupLabels(), hasSize(0));
  }

  /** Elegir una fila lleva el mapa hasta el punto, sin releer la zona y sin que el panel lo tape. */
  @Test
  void shouldShowTheChosenRowOnTheMapWithoutReadingAgain() {
    arrange().signInAsAdmin();
    List<String> reads = new ArrayList<>();
    stubStored(ENVELOPE_LOADED, reads);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(3);
    view.choose("Bar Sin Datos");
    int readsBefore = reads.size();
    int movesBefore = view.moves();

    view.selectPoi(PARRILLA);
    view.waitForPreview();
    view.waitForMoveAfter(movesBefore);
    view.waitForRingInSight();

    assertThat("el movimiento propio no relee la zona", reads.size(), is(readsBefore));
    assertThat("lo elegido sigue elegido", view.isChosen("Bar Sin Datos"), is(true));
    assertThat("el foco pasa a la vista previa", view.focusedElement(), is(PARRILLA));

    page.keyboard().press("Escape");
    page.waitForFunction("() => !document.querySelector('#poi-preview')");
    assertThat("al cerrar vuelve a la fila", view.focusedElement(), containsString(PARRILLA));

    view.dragMap(200);
    page.waitForCondition(() -> reads.size() > readsBefore);
  }

  /** En celular la lista y el mapa se turnan; elegir una fila lleva al mapa. */
  @Test
  void shouldSwitchBetweenTheListAndTheMapOnAPhone() {
    arrange().signInAsAdmin();
    page.setViewportSize(PHONE_WIDTH, PHONE_HEIGHT);
    stubStored(ENVELOPE_LOADED);

    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForPois(3);
    assertThat("arranca en la lista", view.isListVisible(), is(true));
    assertThat(view.isMapVisible(), is(false));
    assertTitled("con la lista a la vista");

    view.selectPoi(PARRILLA);
    view.waitForPreview();
    view.waitForRingInSight();
    assertThat("la fila abre el mapa", view.isMapVisible(), is(true));
    assertThat(view.isListVisible(), is(false));
    assertTitled("con el mapa a la vista");

    view.closePreview();
    assertThat(
      "el foco queda en la pestaña de la lista",
      view.focusedElement(),
      containsString("tab-list")
    );
    view.openTab("list");
    assertThat(view.isListVisible(), is(true));
    assertThat("la lista sigue como estaba", view.poiCount(), is(3));

    page.setViewportSize(1280, 720);
    assertTitled("en escritorio");
  }

  /** Un título principal, y uno solo, para quien recorre la página por encabezados. */
  private void assertTitled(String when) {
    assertThat(
      "el título " + when,
      page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setLevel(1)).allTextContents(),
      contains("Importar del mapa")
    );
  }

  /**
   * En un celular la zona de siempre puede no tener nada a la vista: sin una zona pedida, se abre el
   * mapa donde hay puntos guardados, con su tipo elegido. En escritorio la vista no cambia.
   */
  @Test
  void shouldOpenOnTheStoredPoisOnAPhone() {
    arrange().signInAsAdmin();
    ResetDatabase.seedPoi("Café de Liniers", -34.6425, -58.5195, "amenity", "cafe");
    PlaceImportPage view = new PlaceImportPage(page);
    view.navigateToImport();
    view.waitForLoadButton();
    assertThat("en escritorio, la zona de siempre", page.url(), containsString(",13,restaurant"));

    for (int width : new int[] { PHONE_WIDTH, SMALL_PHONE_WIDTH }) {
      page.setViewportSize(width, PHONE_HEIGHT);
      view.navigateToImport();
      view.waitForPois(1);
      assertThat("se ve el mapa", view.isMapVisible(), is(true));
      assertThat(view.isListVisible(), is(false));
      assertThat(view.markerCount(), is(1));
      assertThat("con el tipo que hay", page.url(), containsString(",cafe"));
      view.clickFirstMarker();
      view.waitForPreview();
      assertThat(view.previewName(), is("Café de Liniers"));
    }

    page.navigate(view.baseUrl() + "/admin/places/import?view=-34.6037,-58.3816,13,restaurant");
    view.waitForPois(0);
    assertThat("una zona pedida se respeta", page.url(), containsString("-34.6037,-58.3816,13"));
    assertThat("sin puntos, la lista dice cómo cargarlos", view.isListVisible(), is(true));
  }

  /** Lo que se entiende se traduce; una sola parte rara deja el texto original entero. */
  @Test
  void shouldReadTheOpeningHoursInSpanish() {
    arrange().signInAsAdmin();
    stubStored(ENVELOPE_EMPTY);
    new PlaceImportPage(page).navigateToImport();

    Map<String, String> expected = Map.ofEntries(
      Map.entry("Mo-Th,Su 06:00-02:00", "Lun a jue y dom 06:00 a 02:00"),
      Map.entry("Mo-Su 12:00-23:00", "Todos los días 12:00 a 23:00"),
      Map.entry("24/7", "Abierto las 24 horas"),
      Map.entry("Tu off", "Mar cerrado"),
      Map.entry(
        "Mo-Fr 08:00-20:00; Sa 09:00-13:00; PH off",
        "Lun a vie 08:00 a 20:00; sáb 09:00 a 13:00; feriados cerrado"
      ),
      Map.entry(
        "Tu-Sa 12:00-16:00, 20:30-00:00; Mo 12:00-16:00",
        "Mar a sáb 12:00 a 16:00 y 20:30 a 00:00; lun 12:00 a 16:00"
      ),
      Map.entry("Mo-Fr 09:00-18:00, Sa 10:00-14:00", "Lun a vie 09:00 a 18:00; sáb 10:00 a 14:00"),
      Map.entry("Fr-Sa,Mo 10:00-26:00", "Vie, sáb y lun 10:00 a 02:00"),
      Map.entry("18:00+", "Desde 18:00"),
      Map.entry("Mo-Fr sunrise-sunset", "Mo-Fr sunrise-sunset"),
      Map.entry("Mo-Fr 09:00-18:00; Jan off", "Mo-Fr 09:00-18:00; Jan off"),
      Map.entry("consultar", "consultar")
    );
    expected.forEach((raw, readable) ->
      assertThat(
        page.evaluate(
          "async (raw) =>" + " (await import('/js/lib/opening-hours.js')).readableHours(raw)",
          raw
        ),
        is(readable)
      )
    );
  }

  /** Puntos a pocos metros uno del otro: de lejos son un solo grupo. */
  private static String closePois(int count) {
    return IntStream
      .rangeClosed(1, count)
      .mapToObj(number ->
        """
        {"name":"Punto %d","latitude":%s,"longitude":-58.3816,"category":"BAR",
         "externalId":"osm:node/%d","savedPlaceId":null}
        """.formatted(number, -34.6037 - number * 0.0004, number + 1)
      )
      .collect(Collectors.joining(",", "[", "]"));
  }

  /** El sobre que devuelven los dos endpoints: `pois` y `fetchedAt` (null = zona nunca cargada). */
  private static String envelope(String pois, String fetchedAt) {
    return "{\"pois\":" + pois + ",\"fetchedAt\":" + fetchedAt + "}";
  }

  /**
   * Los tres POIs del stub, con la forma que manda el backend: categoria del enum e identidad del
   * POI en {@code externalId}, sin los viejos {@code osmType}/{@code osmId}.
   *
   * @param savedPlaceId id del lugar que ya representa a la parrilla, o {@code null} en JSON
   */
  private static String fixturePois(String savedPlaceId) {
    return """
    [
      {
        "name": "Parrilla del Puerto",
        "address": "Av. Corrientes 1234",
        "latitude": -34.6037,
        "longitude": -58.3816,
        "openingHours": "Mo-Su 12:00-23:00",
        "phone": "+54 11 4444-5555",
        "website": "https://parrilla.example.com",
        "category": "RESTAURANT",
        "externalId": "osm:way/1",
        "savedPlaceId": %s
      },
      {
        "name": "Bar Sin Datos",
        "address": null,
        "latitude": -34.61,
        "longitude": -58.37,
        "openingHours": null,
        "phone": null,
        "website": null,
        "category": "BAR",
        "externalId": "osm:node/2",
        "savedPlaceId": null
      },
      {
        "name": "Café Sin Coordenadas",
        "address": "Av. Rivadavia 100",
        "latitude": null,
        "longitude": null,
        "openingHours": null,
        "phone": null,
        "website": null,
        "category": "CAFE",
        "externalId": "osm:node/3",
        "savedPlaceId": null
      }
    ]
    """.formatted(savedPlaceId);
  }

  private boolean hasAllBorders(String url) {
    return Stream
      .of("south", "west", "north", "east")
      .allMatch(name -> urlParam(url, name) != null && !urlParam(url, name).isBlank());
  }

  private double latitudeSpan(String url) {
    return Math.abs(
      Double.parseDouble(urlParam(url, "north")) - Double.parseDouble(urlParam(url, "south"))
    );
  }

  /** Valor crudo de un query param: los numeros no necesitan decodificacion. */
  private String urlParam(String url, String name) {
    for (String pair : url.substring(url.indexOf('?') + 1).split("&")) {
      int separator = pair.indexOf('=');
      if (separator > 0 && pair.substring(0, separator).equals(name)) {
        return pair.substring(separator + 1);
      }
    }
    return null;
  }

  /** Stub de la lectura: la vista pinta lo que le contesten, sin pasar por la base. */
  private void stubStored(String body) {
    stubStored(body, new ArrayList<>());
  }

  /** Igual que {@link #stubStored}, guardando cada URL pedida. */
  private void stubStored(String body, List<String> requested) {
    stub("**/admin/places/import/pois**", 200, body, requested);
  }

  private void stubRefresh(String body) {
    stubRefresh(200, body, new ArrayList<>());
  }

  private void stubRefresh(String body, List<String> requested) {
    stubRefresh(200, body, requested);
  }

  /** Stub de la ingesta: es el unico endpoint que en produccion habla con Overpass. */
  private void stubRefresh(int status, String body) {
    stubRefresh(status, body, new ArrayList<>());
  }

  private void stubRefresh(int status, String body, List<String> requested) {
    stub("**/admin/places/import/refresh**", status, body, requested);
  }

  /** Stub de la creacion, guardando el cuerpo de cada pedido. */
  private void stubCreate(int status, String body, List<String> bodies) {
    page.route(
      "**/admin/places/import/places",
      route -> {
        bodies.add(route.request().postData());
        route.fulfill(
          new Route.FulfillOptions()
            .setStatus(status)
            .setContentType("application/json; charset=utf-8")
            .setBody(body)
        );
      }
    );
  }

  private void stub(String pattern, int status, String body, List<String> requested) {
    page.route(
      pattern,
      route -> {
        requested.add(route.request().url());
        route.fulfill(
          new Route.FulfillOptions()
            .setStatus(status)
            .setContentType("application/json; charset=utf-8")
            .setBody(body)
        );
      }
    );
  }
}
