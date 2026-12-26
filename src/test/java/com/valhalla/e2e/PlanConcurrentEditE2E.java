package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.valhalla.e2e.views.WebPage;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * [REO] AC-16: otra persona agregó o quitó paradas mientras esta página seguía abierta. El cambio
 * que se intenta no se guarda, pero la página muestra el recorrido de ahora sin recargar.
 */
public class PlanConcurrentEditE2E extends E2eBase {

  private static final String CHANGED =
    "El recorrido cambió mientras tanto. Ya cargamos la versión nueva.";
  private static final Pattern ITINERARY = Pattern.compile("/api/plans/[^/]+/places");

  private Page other;

  @BeforeEach
  void openTheSamePlanTwice() {
    arrange().signInAsAdmin();
    String planId = arrange().createPlan(PlanDraft.named("De a dos E2E").withStops(4));
    other = context.newPage();
    for (Page tab : List.of(other, page)) {
      tab.navigate(WebPage.serverUrl() + "/plans/" + planId);
      assertThat(tab.locator(".place-item")).hasCount(4);
    }
    awaitStyles();
  }

  /** El orden se arma con paradas que ya no son: quedan las de ahora, también en papel. */
  @Test
  void reordenarSobreUnRecorridoQueCambioMuestraElNuevo() {
    String distance = summary().innerText();
    removeInTheOtherTab(3);
    page.locator(".drag-handle").nth(1).press("Enter");
    page.keyboard().press("ArrowUp");
    page.keyboard().press("Enter");

    assertThat(notice()).hasText(CHANGED);
    assertSameItineraryAsTheOtherTab(3);
    assertThat(summary()).not().hasText(distance);
  }

  /** Quitar algo que ya no está: el foco no se pierde con la fila. */
  @Test
  void quitarUnaParadaQueYaNoEstaMuestraElRecorridoNuevo() {
    removeInTheOtherTab(1);
    page.locator(".place-item").nth(1).locator("button[aria-label^='Quitar']").press("Enter");

    assertThat(notice()).hasText(CHANGED);
    assertSameItineraryAsTheOtherTab(3);
    assertThat(page.locator("#itinerary-heading")).isFocused();
  }

  /** Con otro cambio en espera sobre la misma parada: se dice una vez y no sale nada de más. */
  @Test
  void editarUnaParadaQueYaNoEstaCierraSuFichaYDescartaLoQueEsperaba() {
    page.locator(".stop-details").nth(1).click();
    assertThat(page.locator(".visit-editor")).isVisible();
    removeInTheOtherTab(1);
    Deque<Route> held = new ArrayDeque<>();
    int[] writes = { 0 };
    page.route(
      ITINERARY,
      route -> {
        if ("GET".equals(route.request().method())) {
          route.resume();
          return;
        }
        writes[0]++;
        held.add(route);
      }
    );
    commit("visit-duration", "55");
    commit("travel-minutes", "33");
    page.waitForCondition(() -> !held.isEmpty());
    held.poll().resume();

    assertThat(notice()).hasText(CHANGED);
    assertThat(page.locator("dialog[open]")).hasCount(0);
    assertThat(page.locator("#itinerary-heading")).isFocused();
    assertSameItineraryAsTheOtherTab(3);
    assertEquals(1, writes[0], "el segundo cambio era de una parada que ya no está");
  }

  /** La nota escrita para una parada que otra persona quitó no se guarda, pero no se pierde. */
  @Test
  void laNotaDeUnaParadaQueYaNoEstaSeDevuelveEnElAviso() {
    String name = page.locator(".stop-title").nth(1).innerText();
    page.locator(".stop-details").nth(1).click();
    Locator note = page.locator("textarea[id^='visit-note']");
    assertThat(note).isVisible();
    removeInTheOtherTab(1);
    note.fill("Pedir mesa afuera");
    note.press("Tab");
    assertThat(notice())
      .hasText(
        CHANGED +
        " " +
        name +
        " ya no está y la nota que escribiste no se guardó: «Pedir mesa afuera»."
      );
  }

  /** Si tampoco se puede traer lo nuevo, el aviso no promete que ya está cargado. */
  @Test
  void siNoSePuedeCargarLoNuevoPideRecargar() {
    removeInTheOtherTab(1);
    page.route(
      ITINERARY,
      route -> {
        if ("GET".equals(route.request().method())) {
          route.abort();
        } else {
          route.resume();
        }
      }
    );
    page.locator(".place-item").nth(1).locator("button[aria-label^='Quitar']").click();
    assertThat(page.locator("[role='alert']:visible"))
      .hasText(
        "El recorrido cambió mientras tanto y no pudimos cargar la versión nueva. Recargá la página."
      );
  }

  /** Lo que agregó la otra persona aparece aunque el cambio propio sí se haya guardado. */
  @Test
  void unaParadaAgregadaPorOtroApareceAlGuardarUnCambioPropio() {
    other.locator("[aria-controls='add-place-panel']").click();
    other.locator(".place-result").first().click();
    assertThat(other.locator(".place-item")).hasCount(5);
    page.locator(".place-item").nth(0).locator("button[aria-label^='Quitar']").click();

    assertThat(notice()).hasText(CHANGED);
    assertThat(page.locator(".place-item")).hasCount(4);
    assertThat(page.locator(".planit-toast")).containsText("Quitaste");
  }

  private Locator summary() {
    return page.locator(".plan-chip:has-text('Itinerario') .plan-chip__value");
  }

  private Locator notice() {
    return page.locator("#itinerary-panel > [role='alert']");
  }

  private void removeInTheOtherTab(int index) {
    int before = other.locator(".place-item").count();
    other.locator(".place-item").nth(index).locator("button[aria-label^='Quitar']").click();
    assertThat(other.locator(".place-item")).hasCount(before - 1);
    assertThat(other.locator(".itinerary-list").first()).hasAttribute("aria-busy", "false");
  }

  private void assertSameItineraryAsTheOtherTab(int stops) {
    assertThat(page.locator(".place-item")).hasCount(stops);
    assertThat(page.locator(".itinerary-list").first()).hasAttribute("aria-busy", "false");
    for (String part : List.of(".stop-title", ".stop-leg", ".print-stop-leg")) {
      assertEquals(
        other.locator(part).allTextContents(),
        page.locator(part).allTextContents(),
        part
      );
    }
  }

  private void commit(String field, String value) {
    Locator input = page.locator("input[id^='" + field + "']");
    input.fill(value);
    input.press("Tab");
  }
}
