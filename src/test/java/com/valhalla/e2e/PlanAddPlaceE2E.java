package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.WaitUntilState;
import com.valhalla.e2e.views.PlansPage;
import com.valhalla.e2e.views.WebPage;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Sumar un lugar al recorrido desde el detalle (docs/specs/25-STD.md, AC-05): el buscador, el pin
 * del mapa y el teclado llegan al mismo alta, y lo que pasó se dice donde se agregó. También la
 * página antes de que Vue monte y las filas de acciones en una notebook angosta.
 */
public class PlanAddPlaceE2E extends E2eBase {

  private static final String OTHER_PINS =
    "#map .leaflet-marker-icon:has(.custom-map-icon:not(.in-itinerary))";
  private static final String OFFLINE = "Sin conexión. Probá de nuevo.";

  private PlansPage plans;

  @BeforeEach
  void signIn() {
    arrange().signInAsAdmin();
    plans = new PlansPage(page);
  }

  @Test
  void elBuscadorEncuentraPorNombreTipoYDireccionSinAcentos() {
    openPlan(PlanDraft.named("Buscador E2E").withStops(0));
    Locator results = plans.openPlaceSearch();
    Locator search = page.getByLabel("Buscar un lugar");
    Locator status = page.locator("#place-search-status");

    // Muestra unos pocos y dice cuántos faltan. Sin paradas no hay desde dónde medir.
    assertThat(results).hasCount(5);
    assertThat(page.getByText(Pattern.compile("^Hay \\d+ más\\."))).isVisible();
    assertThat(results.first()).not().containsText(" km");

    for (String query : List.of("tortoni", "CAFÉ", "av. de MAYO 825")) {
      search.fill(query);
      assertThat(results.filter(new Locator.FilterOptions().setHasText("Cafe Tortoni")))
        .hasCount(1);
    }
    search.fill("un lugar que no existe");
    assertThat(results).hasCount(0);
    assertThat(status).hasText("Ningún lugar coincide con «un lugar que no existe».");

    // Agregar limpia la búsqueda, y el plan ya tiene desde dónde medir.
    search.fill("tortoni");
    results.first().click();
    assertThat(page.locator(".stop-title")).hasText("Cafe Tortoni");
    assertThat(page.locator("#add-place-panel .notice")).hasText("Se agregó «Cafe Tortoni».");
    assertThat(search).hasValue("");
    assertThat(results.first()).containsText(" km");
    search.fill("tortoni");
    assertThat(results).hasCount(0);

    // El resumen de la ficha aparece con la primera parada, sin recargar.
    assertThat(page.locator(".plan-chip--wide")).containsText("1 parada · 45 min");
  }

  @Test
  void pasarseDelPresupuestoSeAvisaAlLadoDelBuscadorSinMoverLaPagina() {
    onAPhone(390);
    openPlan(PlanDraft.named("Presupuesto corto E2E").withStops(3));
    setBudget("1", "2");
    Locator results = plans.openPlaceSearch();
    Locator notice = page.locator("#add-place-panel .notice--warn");
    page
      .locator("#itinerary-panel")
      .evaluate("panel => panel.scrollIntoView({ behavior: 'instant' })");
    awaitLayout();
    Object before = page.evaluate("() => window.scrollY");

    for (int time = 0; time < 2; time++) {
      String name = results
        .first()
        .locator(".place-result__name")
        .innerText()
        .replaceFirst("Agregar\\s+", "");
      results.first().tap();
      assertThat(notice).containsText("Se agregó «" + name + "».");
      assertThat(notice).containsText("sobre tu presupuesto de $2.");
      assertThat(notice).isInViewport();
      assertThat(page.locator("#add-live")).hasText(notice.innerText());
      awaitIdle();
      assertEquals(before, page.evaluate("() => window.scrollY"), "la página no salta");
    }
    assertThat(page.locator(".place-item")).hasCount(5);
    assertThat(page.locator("#plan-summary [role='alert']")).hasCount(0);
  }

  @ParameterizedTest
  @ValueSource(ints = { 390, 320 })
  void elPinDeUnLugarQueNoEstaEnElPlanLoAgrega(int width) {
    onAPhone(width);
    openPlan(PlanDraft.named("Pin E2E").withStops(3));
    setBudget("1", "2");
    plans.openPlaceSearch();
    page
      .locator("#map")
      .evaluate("map => map.scrollIntoView({ block: 'center', behavior: 'instant' })");
    awaitLayout();

    assertThat(page.locator(OTHER_PINS + "[tabindex]")).hasCount(0);
    openAnOffPlanPin();
    Locator popup = page.locator(".leaflet-popup-content-wrapper");
    Locator add = page.locator(".leaflet-popup button:has-text('Agregar al plan')");
    String name = popup.locator("strong").innerText();
    page.waitForCondition(() -> insideTheMap(popup));

    add.tap();
    Locator stop = page.locator(".place-item").nth(3);
    assertThat(stop.locator(".stop-title")).hasText(name);
    assertThat(stop.locator(".stop-title")).isFocused();
    assertThat(stop.locator(".notice--warn")).containsText("Se agregó «" + name + "».");
    assertThat(stop.locator(".notice--warn")).isInViewport();
    assertThat(page.locator("#add-live")).containsText(name);
    assertThat(page.locator(".leaflet-popup")).hasCount(0);
  }

  @Test
  void conTecladoSeLlegaAlRecorridoYSeAgregaUnLugar() {
    openPlan(PlanDraft.named("Teclado E2E").withStops(2));
    awaitStyles();
    page.keyboard().press("Tab");
    Locator skip = page.locator("a[href='#itinerary-heading']");
    assertThat(skip).isFocused();
    assertEquals(
      true,
      skip.evaluate(
        "link => { const box = link.getBoundingClientRect();" +
        " return link === document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2); }"
      ),
      "el link se ve por encima de la barra"
    );
    page.keyboard().press("Enter");
    page.keyboard().press("Tab");
    assertThat(page.locator("button[aria-controls='add-place-panel']")).isFocused();
    page.keyboard().press("Enter");
    page.keyboard().press("Tab");
    assertThat(page.getByLabel("Buscar un lugar")).isFocused();
    page.keyboard().type("tortoni");
    assertThat(page.locator(".place-result")).hasCount(1);
    page.keyboard().press("Tab");
    page.keyboard().press("Enter");
    assertThat(page.locator(".place-item")).hasCount(3);
    // El botón usado se fue de la lista: se sigue desde el primero que quedó.
    assertThat(page.locator(".place-result").first()).isFocused();
  }

  @Test
  void sinConexionCadaCambioLoDiceDondeSeHizo() {
    openPlan(PlanDraft.named("Sin red E2E").withStops(3));
    Locator results = plans.openPlaceSearch();
    List<String> before = page.locator(".stop-title").allInnerTexts();
    Locator general = page.locator("#plan-summary [role='alert']");
    context.setOffline(true);

    results.first().click();
    assertThat(page.locator("#add-place-panel .notice--danger")).hasText(OFFLINE);
    assertThat(general).hasCount(0);

    Locator failure = page.locator(".place-item").first().locator("[role='alert']");
    page.locator(".stop-remove").first().click();
    assertThat(failure).hasText("No se quitó la parada. " + OFFLINE);
    assertThat(page.locator("#add-place-panel .notice")).hasCount(0);
    Locator handle = page.locator(".drag-handle").first();
    assertThat(handle).isEnabled();
    handle.press("Enter");
    page.keyboard().press("ArrowDown");
    page.keyboard().press("Enter");
    assertThat(failure).hasText("No se guardó el nuevo orden. " + OFFLINE);
    awaitIdle();
    assertEquals(before, page.locator(".stop-title").allInnerTexts());

    context.setOffline(false);
    results.first().click();
    assertThat(page.locator(".place-item")).hasCount(4);
    assertThat(failure).hasCount(0);
    assertThat(general).hasCount(0);
  }

  @Test
  void siElListadoNoLlegaElBuscadorLoDiceYDejaReintentar() {
    page.route("**/api/places", Route::abort);
    openPlan(PlanDraft.named("Sin listado E2E").withStops(1));
    page.locator("button[aria-controls='add-place-panel']").click();
    assertThat(page.locator("#place-search-status"))
      .hasText("No se pudo cargar el listado de lugares.");
    page.unrouteAll();
    page.locator("#add-place-panel button:has-text('Reintentar')").click();
    assertThat(page.locator(".place-result")).hasCount(5);
  }

  /** Con el módulo de la página en viaje se lee todo lo del servidor y nada a medio armar. */
  @Test
  void laFichaYLasParadasSeLeenAntesDeQueLaPaginaResponda() {
    String planId = arrange().createPlan(PlanDraft.named("Lectura temprana E2E").withStops(2));
    List<Route> held = new ArrayList<>();
    page.route("**/pages/plans-detail.js", held::add);
    page.navigate(
      WebPage.serverUrl() + "/plans/" + planId,
      new Page.NavigateOptions().setWaitUntil(WaitUntilState.COMMIT)
    );
    awaitStyles();

    assertThat(page.locator("main h1")).isVisible();
    assertThat(page.locator("main h1")).hasText("Lectura temprana E2E");
    assertThat(page.locator(".plan-chip--wide")).containsText("2 paradas");
    assertThat(page.locator(".stop-preview")).hasCount(2);
    assertThat(page.locator("#participants-heading")).isVisible();
    // Lo que todavía no responde no se ofrece.
    assertThat(page.locator("button[aria-controls='add-place-panel']")).isHidden();
    assertThat(page.locator("#plan-summary button:has-text('Editar')")).isHidden();
    page.waitForCondition(() -> !held.isEmpty());
    String text = page.locator("main").innerText();
    assertFalse(text.contains("{{"), "template crudo a la vista: " + text);
    assertFalse(text.contains("Guardando"), "nada se está guardando: " + text);
    double top = page.locator("#itinerary-panel").boundingBox().y;

    held.get(0).resume();
    assertThat(page.locator(".place-item")).hasCount(2);
    assertThat(page.locator(".stop-preview")).hasCount(0);
    assertThat(page.locator("button[aria-controls='add-place-panel']")).isVisible();
    assertEquals(
      top,
      page.locator("#itinerary-panel").boundingBox().y,
      1.0,
      "el recorrido no se corre"
    );
  }

  @ParameterizedTest
  @ValueSource(ints = { 1024, 1100, 1247, 1279 })
  void enUnaPantallaAngostaLasAccionesNoSeParten(int width) {
    page.setViewportSize(width, 768);
    openPlan(
      PlanDraft
        .named("Un nombre bastante largo para la cabecera de un plan de fin de semana")
        .withStops(2)
    );
    awaitStyles();
    assertThat(page.locator(".place-item")).hasCount(2);
    Object rows = page.evaluate(
      """
      () => [...document.querySelectorAll('.stop-actions, .plan-primary-actions')].map(row => {
        const middles = [...row.children].map(child => {
          const box = child.getBoundingClientRect();
          return (box.top + box.bottom) / 2;
        });
        return Math.max(...middles) - Math.min(...middles) < 6 && row.scrollWidth <= row.clientWidth;
      })
      """
    );
    assertEquals(List.of(true, true, true), rows);
  }

  /** Un solo título principal, el nombre del plan, y ningún salto de nivel debajo. */
  @Test
  void elNombreDelPlanEsElTituloPrincipal() {
    openPlan(PlanDraft.named("Títulos E2E").withStops(6));
    assertThat(page.locator(".place-item")).hasCount(6);
    List<?> levels = (List<?>) page.evaluate(
      "() => [...document.querySelectorAll('h1, h2, h3, h4, h5, h6')]" +
      ".filter(title => title.checkVisibility()).map(title => Number(title.tagName[1]))"
    );
    assertEquals(1, levels.get(0));
    assertEquals(1, levels.stream().filter(level -> level.equals(1)).count());
    for (int next = 1; next < levels.size(); next++) {
      int jump = (Integer) levels.get(next) - (Integer) levels.get(next - 1);
      assertTrue(jump <= 1, "un título se saltea un nivel: " + levels);
    }
  }

  private void openPlan(PlanDraft draft) {
    open("/plans/" + arrange().createPlan(draft));
  }

  private void onAPhone(int width) {
    newContext(
      new Browser.NewContextOptions()
        .setViewportSize(width, 844)
        .setIsMobile(true)
        .setHasTouch(true)
    );
    signIn();
  }

  private void setBudget(String minimum, String maximum) {
    plans.openConfigTab("Presupuesto");
    page.fill("#budget-min", minimum);
    page.fill("#budget-max", maximum);
    page.locator("button:has-text('Guardar presupuesto')").click();
    assertThat(page.locator("#plan-config-dialog")).isHidden();
    assertThat(page.locator("#itinerary-over-budget")).isVisible();
  }

  /** Toca un pin ajeno al plan que se vea entero, lejos de los botones de zoom. */
  private void openAnOffPlanPin() {
    Object pin = page.evaluate(
      """
      selector => {
        const map = document.querySelector('#map').getBoundingClientRect();
        const point = [...document.querySelectorAll(selector)].map(icon => {
          const box = icon.getBoundingClientRect();
          return { icon, x: box.x + box.width / 2, y: box.y + box.height / 2 };
        }).find(({ icon, x, y }) => x > map.left + 60 && x < map.right - 20 && y > map.top + 20
          && y < map.bottom - 30 && icon.contains(document.elementFromPoint(x, y)));
        return [point.x, point.y];
      }
      """,
      OTHER_PINS
    );
    List<?> point = (List<?>) pin;
    page
      .touchscreen()
      .tap(((Number) point.get(0)).doubleValue(), ((Number) point.get(1)).doubleValue());
    assertThat(page.locator(".leaflet-popup")).isVisible();
  }

  private boolean insideTheMap(Locator popup) {
    return Boolean.TRUE.equals(
      popup.evaluate(
        """
        popup => {
          const box = popup.getBoundingClientRect();
          const map = document.querySelector('#map').getBoundingClientRect();
          const zoom = document.querySelector('.leaflet-control-zoom').getBoundingClientRect();
          return box.left >= zoom.right && box.right <= map.right && box.top >= map.top
            && box.bottom <= map.bottom;
        }
        """
      )
    );
  }

  private void awaitIdle() {
    assertThat(page.locator(".itinerary-list").first()).hasAttribute("aria-busy", "false");
  }
}
