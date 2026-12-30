package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.BoundingBox;
import com.valhalla.e2e.views.PlansPage;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * El mapa y el resumen del detalle, en un teléfono: el mapa encuadra las paradas del plan y nada
 * más, y el resumen dice lo mismo que la vista compartida también cuando lo recalcula el
 * navegador.
 *
 * <p>Las paradas salen del catálogo sembrado. Los casos que el catálogo no tiene (dos paradas en
 * el mismo punto, una sin ubicación, un lugar en otra ciudad) se arman sobre la respuesta del
 * servidor, para no dejar lugares nuevos en una base que los demás tests comparten.
 */
public class PlanDetailMapE2E extends E2eBase {

  private static final int PHONE_W = 390;
  private static final int PHONE_H = 844;
  private static final String STOP_PINS = "#map .custom-map-icon.in-itinerary";
  private static final String OTHER_PINS = "#map .custom-map-icon:not(.in-itinerary)";
  private static final Pattern SEEDED_STOPS = Pattern.compile("(itineraryPlaces: )(\\[.*?])(,\\R)");
  private static final Pattern HEADLINE = Pattern.compile("\\d+ paradas? · [^<]*");

  /** Las paradas del mapa, medidas de una sola vez: los pines se redibujan con cada cambio. */
  private static final String MEASURE_PINS =
    """
    () => {
      const map = document.querySelector('#map').getBoundingClientRect();
      return JSON.stringify([...document.querySelectorAll('#map .in-itinerary')].map(pin => {
        const box = pin.getBoundingClientRect();
        return {
          left: box.left - map.left,
          top: box.top - map.top,
          right: map.right - box.right,
          bottom: map.bottom - box.bottom,
          width: box.width
        };
      }));
    }
    """;

  /** Cuánto del mapa ocupan las paradas, de 0 a 1, en la dirección en la que ocupan más. */
  private static final String SPREAD =
    """
    () => {
      const map = document.querySelector('#map').getBoundingClientRect();
      const pins = [...document.querySelectorAll('#map .in-itinerary')]
        .map(pin => pin.getBoundingClientRect());
      const span = side => Math.max(...pins.map(p => p[side])) - Math.min(...pins.map(p => p[side]));
      return Math.max(span('left') / map.width, span('top') / map.height);
    }
    """;

  /** Dónde está un pin adentro del mapa: la distancia de cada lado al borde del mapa. */
  private record Pin(double left, double top, double right, double bottom, double width) {}

  @BeforeEach
  void signInOnAPhone() {
    arrange().signInAsAdmin();
    page.setViewportSize(PHONE_W, PHONE_H);
  }

  /** Un lugar del catálogo en otra ciudad no aleja el mapa, ni siquiera con el picker abierto. */
  @Test
  void elMapaEncuadraSoloLasParadasDelPlan() {
    page.route("**/api/places", PlanDetailMapE2E::addAPlaceInUshuaia);
    openPlan(PlanDraft.named("Mapa E2E").withStops(3));

    assertThat(page.locator(STOP_PINS)).hasCount(3);
    assertThat(page.locator(OTHER_PINS)).hasCount(0);
    assertStopsFillTheMap();

    // Los demás lugares aparecen al elegir uno para agregar, y el encuadre no se mueve.
    List<Pin> before = pins();
    togglePicker();
    assertThat(page.locator("#map [title='Lugar en Ushuaia']")).hasCount(1);
    assertEquals(before, pins(), "abrir el picker no cambia el encuadre");
    togglePicker();
    assertThat(page.locator(OTHER_PINS)).hasCount(0);
  }

  /** Quien mueve el mapa lo encuentra donde lo dejó, hasta que cambian las paradas. */
  @Test
  void elMapaVuelveAlRecorridoCuandoCambianLasParadas() {
    openPlan(PlanDraft.named("Mapa que se mueve E2E").withStops(3));
    assertStopsFillTheMap();
    double framed = spread();

    page.locator("#map .leaflet-control-zoom-out").click();
    awaitSpreadBelow(framed * 0.6);
    // Leaflet termina el zoom por su cuenta y pisa cualquier encuadre que haya entrado antes.
    page.waitForFunction("() => !document.querySelector('#map .leaflet-zoom-anim')");
    page.setViewportSize(PHONE_W - 30, PHONE_H);
    awaitLayout();
    awaitLayout();
    assertTrue(spread() < framed * 0.6, "cambiar el ancho no le saca el mapa de las manos");

    page.locator(".stop-remove").last().click();
    assertThat(page.locator(STOP_PINS)).hasCount(2);
    assertStopsFillTheMap();

    new PlansPage(page).addFirstOfferedPlace();
    assertThat(page.locator(STOP_PINS)).hasCount(3);
    assertStopsFillTheMap();
  }

  /** El mapa está en medio de la página: el dedo que la recorre no puede quedar atrapado en él. */
  @Test
  void unDedoSobreElMapaDesplazaLaPaginaYDosMuevenElMapa() {
    Browser.NewContextOptions phone = new Browser.NewContextOptions()
      .setViewportSize(PHONE_W, PHONE_H)
      .setIsMobile(true)
      .setHasTouch(true);
    newContext(phone);
    arrange().signInAsAdmin();
    String planId = openPlan(PlanDraft.named("Mapa con el dedo E2E").withStops(3).published());
    new MapTouch(page, "#map").assertOneFingerScrollsThePageAndTwoMoveTheMap();
    assertThat(page.getByText("Usá dos dedos para mover el mapa.")).isVisible();

    // Quien participa sin editar ve el mismo mapa.
    newContext(phone);
    arrange().registerUser("Carla", "Perez", "carla@unlam.edu.ar");
    open("/plans/" + planId + "/public");
    page.locator("[data-plan-actions] button:has-text('Unirme al plan')").tap();
    new PlansPage(page).waitForDetailPath();
    awaitStyles();
    assertThat(page.locator(".drag-handle")).hasCount(0);
    new MapTouch(page, "#map").assertOneFingerScrollsThePageAndTwoMoveTheMap();
  }

  /** Con mouse no cambia nada: arrastrar mueve el mapa. */
  @Test
  void conMouseElMapaSeSigueArrastrando() {
    openPlan(PlanDraft.named("Mapa con mouse E2E").withStops(3));
    Locator map = page.locator("#map");
    map.evaluate("map => map.scrollIntoView({ block: 'center', behavior: 'instant' })");
    awaitLayout();
    double before = pins().get(0).top();
    BoundingBox box = map.boundingBox();
    page.mouse().move(box.x + 20, box.y + box.height - 40);
    page.mouse().down();
    page.mouse().move(box.x + 20, box.y + box.height - 100, new Mouse.MoveOptions().setSteps(6));
    page.mouse().up();
    awaitLayout();
    assertTrue(pins().get(0).top() < before - 30, "el mapa acompaña al mouse");
    assertThat(page.getByText("Usá dos dedos para mover el mapa.")).isHidden();
  }

  /** El nombre de cada pin sigue a la lista: al quitar una parada, las de abajo cambian de número. */
  @Test
  void losPinesSeLlamanComoLasParadasTambienCuandoCambian() {
    openPlan(PlanDraft.named("Mapa con nombres E2E").withStops(3));
    assertPinsNamedAfterTheList(3);

    page.locator(".stop-remove").first().click();
    assertPinsNamedAfterTheList(2);

    page.locator(".drag-handle").first().press("Enter");
    page.keyboard().press("ArrowDown");
    page.waitForResponse("**/reorder", () -> page.keyboard().press("Enter"));
    assertPinsNamedAfterTheList(2);
  }

  /** Dos paradas en el mismo punto se ven las dos, y una sin ubicación no rompe el mapa. */
  @Test
  void lasParadasQueCompartenPuntoSeVenTodasYLasQueNoTienenUnoNoMolestan() {
    String planId = arrange().createPlan(PlanDraft.named("Mapa difícil E2E").withStops(4));
    page.route(
      "**/plans/" + planId,
      route ->
        patchStops(
          route,
          stops -> {
            JsonObject first = stops.get(0).getAsJsonObject();
            JsonObject second = stops.get(1).getAsJsonObject();
            second.add("latitude", first.get("latitude"));
            second.add("longitude", first.get("longitude"));
            stops.get(2).getAsJsonObject().add("latitude", JsonNull.INSTANCE);
            stops.get(2).getAsJsonObject().add("longitude", JsonNull.INSTANCE);
          }
        )
    );
    open("/plans/" + planId);
    awaitStyles();

    assertThat(page.locator(STOP_PINS)).hasText(new String[] { "1", "2", "4" });
    List<String> names = stopNames();
    assertThat(page.locator("#map .leaflet-marker-icon").last())
      .hasAccessibleName("Parada 4: " + names.get(3));
    List<Pin> pins = pins();
    assertTrue(
      pins.get(1).left() >= pins.get(0).left() + pins.get(0).width(),
      "las dos paradas del mismo punto van una al lado de la otra"
    );
    assertStopsInsideTheMap();
  }

  /** Un solo lugar no tiene área que ajustar: el mapa queda centrado en él, con el barrio a la vista. */
  @Test
  void unaSolaParadaQuedaCentradaSinAcercarseDeMas() {
    page.route(
      "https://*.tile.openstreetmap.org/**",
      route -> route.fulfill(new Route.FulfillOptions().setStatus(204))
    );
    openPlan(PlanDraft.named("Mapa de una parada E2E"));

    assertThat(page.locator(STOP_PINS)).hasCount(1);
    assertStopsInsideTheMap();
    String tile = page.locator("#map img.leaflet-tile").first().getAttribute("src");
    assertTrue(tile.contains("/16/"), "el acercamiento tiene tope: " + tile);
  }

  /**
   * El detalle recalcula el resumen y la vista compartida lo recibe del servidor: los mismos
   * kilómetros y el mismo tiempo, escritos igual, durante el arrastre y con un traslado fijado a
   * mano.
   */
  @Test
  void elResumenDelDetalleDiceLoMismoQueLaVistaCompartida() {
    String planId = openPlan(PlanDraft.named("Resumen E2E").withStops(4).published());
    Locator chip = page.locator(".plan-chip--wide .plan-chip__value");
    assertThat(chip).hasText(sharedHeadline(planId));

    fixTheFirstLeg(planId, 97);
    page.reload();
    awaitStyles();
    String original = sharedHeadline(planId);
    assertTrue(original.endsWith(" km"), "el resumen tiene que medir la distancia: " + original);
    assertThat(chip).hasText(original);

    // Levantar una parada sin moverla: el resumen ya es el del navegador y no cambia.
    Locator handle = page.locator(".drag-handle").first();
    handle.press("Enter");
    assertThat(page.locator(".drag-summary")).hasText(original);
    handle.press("ArrowDown");
    handle.press("ArrowDown");
    assertThat(page.locator("#reorder-live")).containsText("posición 3 de 4");
    String preview = page.locator(".drag-summary").innerText().trim();
    assertNotEquals(original, preview, "otro orden, otro recorrido");
    assertThat(chip).hasText(preview);

    page.waitForResponse("**/reorder", () -> page.keyboard().press("Enter"));
    assertThat(page.locator(".drag-handle").first()).isEnabled();
    assertThat(chip).hasText(preview);
    assertEquals(preview, sharedHeadline(planId), "el servidor confirma lo que mostró el arrastre");
  }

  private String openPlan(PlanDraft draft) {
    String planId = arrange().createPlan(draft);
    open("/plans/" + planId);
    awaitStyles();
    assertThat(page.locator(STOP_PINS)).hasCount(draft.stops());
    return planId;
  }

  private void assertPinsNamedAfterTheList(int stops) {
    Locator pins = page.locator("#map .leaflet-marker-icon");
    assertThat(pins).hasCount(stops);
    assertThat(page.locator(".place-item")).hasCount(stops);
    List<String> names = stopNames();
    for (int i = 0; i < stops; i++) {
      assertThat(pins.nth(i)).hasAccessibleName("Parada " + (i + 1) + ": " + names.get(i));
    }
  }

  private List<String> stopNames() {
    return page
      .locator(".place-item .stop-title")
      .allInnerTexts()
      .stream()
      .map(String::trim)
      .toList();
  }

  private void togglePicker() {
    page.locator("button[aria-controls='add-place-panel']").click();
  }

  /** El resumen tal como sale del servidor en la vista compartida, sin que lo toque ningún JS. */
  private String sharedHeadline(String planId) {
    APIResponse response = context
      .request()
      .get(page.url().replaceAll("/plans/.*", "/plans/" + planId + "/public"));
    Matcher headline = HEADLINE.matcher(response.text());
    assertTrue(headline.find(), "la vista compartida tiene que mostrar el resumen");
    return headline.group().trim();
  }

  private void fixTheFirstLeg(String planId, int minutes) {
    Object saved = page.evaluate(
      """
      async ([planId, minutes]) => {
        const url = '/api/plans/' + planId + '/places';
        const [entry] = await (await fetch(url)).json();
        const meta = name => document.querySelector('meta[name="' + name + '"]').content;
        const response = await fetch(url + '/' + entry.id, {
          method: 'PUT',
          headers: { 'Content-Type': 'application/json', [meta('_csrf_header')]: meta('_csrf') },
          body: JSON.stringify({
            durationMinutes: entry.durationMinutes,
            travelMinutesToNext: minutes
          })
        });
        return response.ok;
      }
      """,
      List.of(planId, minutes)
    );
    assertEquals(Boolean.TRUE, saved, "el traslado a mano tiene que guardarse");
  }

  private List<Pin> pins() {
    return List.of(new Gson().fromJson((String) page.evaluate(MEASURE_PINS), Pin[].class));
  }

  private void assertStopsInsideTheMap() {
    for (Pin pin : pins()) {
      assertTrue(
        Stream.of(pin.left(), pin.top(), pin.right(), pin.bottom()).allMatch(gap -> gap >= 0),
        "todas las paradas entran enteras en el mapa: " + pin
      );
    }
  }

  /** Entran todas, y ocupan el mapa: encuadrar el catálogo las dejaba juntas en un rincón. */
  private void assertStopsFillTheMap() {
    awaitLayout();
    assertStopsInsideTheMap();
    assertTrue(spread() > 0.33, "las paradas ocupan el mapa, y ocupan " + spread());
  }

  private double spread() {
    return ((Number) page.evaluate(SPREAD)).doubleValue();
  }

  private void awaitSpreadBelow(double limit) {
    page.waitForFunction("limit => (" + SPREAD + ")() < limit", limit);
  }

  private static void addAPlaceInUshuaia(Route route) {
    APIResponse response = route.fetch();
    JsonArray places = JsonParser.parseString(response.text()).getAsJsonArray();
    JsonObject far = new JsonObject();
    far.addProperty("id", "0192f0a1-0000-7000-8000-0000000000ff");
    far.addProperty("name", "Lugar en Ushuaia");
    far.addProperty("category", "PARK");
    far.addProperty("latitude", -54.8);
    far.addProperty("longitude", -68.3);
    places.add(far);
    route.fulfill(new Route.FulfillOptions().setResponse(response).setBody(places.toString()));
  }

  /** Cambia las paradas que la página entrega al mapa, sin tocar la base. */
  private static void patchStops(Route route, Consumer<JsonArray> change) {
    APIResponse response = route.fetch();
    Matcher seed = SEEDED_STOPS.matcher(response.text());
    assertTrue(seed.find(), "la página tiene que entregar sus paradas");
    JsonArray stops = JsonParser.parseString(seed.group(2)).getAsJsonArray();
    change.accept(stops);
    route.fulfill(
      new Route.FulfillOptions()
        .setResponse(response)
        .setBody(seed.replaceFirst(Matcher.quoteReplacement(seed.group(1) + stops + seed.group(3))))
    );
  }
}
