package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.Media;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * E2E del itinerario imprimible (docs/specs/27-PRINT.md, E-PRINT-01..03): con la media de impresion
 * emulada, la pagina se reduce a la hoja del plan —sin navbar, mapa ni botones—, agrupa por dia y
 * fuerza el tema claro aunque el usuario tenga el oscuro activo.
 */
public class PrintItineraryE2E extends E2eBase {

  private static final String PLAN_NAME = "Itinerario impreso E2E";

  @BeforeEach
  void signIn() {
    arrange().signInAsAdmin();
  }

  @Test
  void E_PRINT_01_printMediaHidesTheChromeAndKeepsTheItinerary() {
    openPlanWithTwoStops();
    String firstStop = page.locator(".stop-title").nth(0).innerText();

    page.emulateMedia(new Page.EmulateMediaOptions().setMedia(Media.PRINT));

    assertThat(page.locator("body > nav")).isHidden();
    assertThat(page.locator("#plan-map")).isHidden();
    assertThat(page.locator("#plan-app")).isHidden();
    assertThat(page.locator("[data-print-plan]")).isHidden();
    assertThat(page.locator("[data-print-sheet]")).isVisible();
    assertThat(page.locator("[data-print-sheet]")).containsText(PLAN_NAME);
    assertThat(page.locator("[data-print-sheet]")).containsText(firstStop);
  }

  @Test
  void E_PRINT_02_aMultiDayPlanPrintsOneHeadingPerDayInItineraryOrder() {
    openPlanWithTwoStops();
    String nextDay = isoDateIn(31);
    pinStopToNextDay(1, nextDay, "10:00");
    page.reload();
    assertThat(page.locator("li.place-item")).hasCount(2);

    page.emulateMedia(new Page.EmulateMediaOptions().setMedia(Media.PRINT));

    assertThat(page.locator("[data-print-sheet] .print-day")).hasCount(2);
    assertThat(page.locator("[data-print-sheet] .print-day-heading")).hasCount(2);
    assertThat(page.locator("[data-print-sheet] .print-day-heading").nth(0)).containsText("Día 1");
    assertThat(page.locator("[data-print-sheet] .print-day-heading").nth(1)).containsText("Día 2");

    List<String> itineraryOrder = page.locator(".stop-title").allInnerTexts();
    List<String> printedOrder = page.locator("[data-print-sheet] .print-stop-name").allInnerTexts();
    assertEquals(itineraryOrder, printedOrder, "el papel respeta el orden del itinerario");
  }

  @Test
  void E_PRINT_03_darkThemeStillPrintsBlackTextOnWhite() {
    openPlanWithTwoStops();
    page.evaluate("() => { window.__beforeToggle = true; }");
    page.click("body > nav button[data-theme-toggle]");
    // El toggle es un POST que vuelve a esta misma pagina: hay que medir la recargada.
    page.waitForFunction("() => !window.__beforeToggle && document.readyState === 'complete'");
    awaitStyles();
    assertThat(page.locator("html")).hasAttribute("data-theme", "dark");

    page.emulateMedia(new Page.EmulateMediaOptions().setMedia(Media.PRINT));

    assertEquals(
      "rgb(0, 0, 0)",
      computedColor(".print-sheet-title"),
      "el titulo impreso sale negro"
    );
    assertEquals(
      "rgb(0, 0, 0)",
      computedColor(".print-stop-name"),
      "las paradas impresas salen negras"
    );
    assertEquals(
      "rgb(255, 255, 255)",
      (String) page.evaluate("() => getComputedStyle(document.body).backgroundColor"),
      "el fondo impreso sale blanco"
    );
    assertEquals(
      "rgb(255, 255, 255)",
      (String) page.evaluate(
        "() => getComputedStyle(document.querySelector('[data-print-sheet]')).backgroundColor"
      ),
      "la hoja impresa sale blanca"
    );
  }

  private String computedColor(String selector) {
    return (String) page.evaluate(
      "selector => getComputedStyle(document.querySelector(selector)).color",
      selector
    );
  }

  private void openPlanWithTwoStops() {
    PlanDraft draft = PlanDraft.named(PLAN_NAME).startingAt("09:00").withStops(2);
    open("/plans/" + arrange().createPlan(draft));
    assertThat(page.locator("li.place-item")).hasCount(2);
    awaitStyles();
  }

  /**
   * Mueve una parada al dia siguiente usando el mismo endpoint del editor de horario. El detalle no
   * expone un input de fecha en la lista; el pin viaja por la API, como en PlanPlaceDetailE2E.
   */
  private void pinStopToNextDay(int index, String isoDate, String time) {
    Object updated = page.evaluate(
      """
      async args => {
        const planId = location.pathname.split('/').pop();
        const url = '/api/plans/' + planId + '/places';
        const entries = await (await fetch(url)).json();
        const header = document.querySelector('meta[name="_csrf_header"]');
        const token = document.querySelector('meta[name="_csrf"]');
        if (!header || !token) {
          throw new Error('Missing CSRF metas');
        }
        const response = await fetch(url + '/' + entries[args.index].id, {
          method: 'PUT',
          headers: { 'Content-Type': 'application/json', [header.content]: token.content },
          body: JSON.stringify({ visitDate: args.date, visitTime: args.time })
        });
        return response.ok;
      }
      """,
      Map.of("index", index, "date", isoDate, "time", time)
    );
    assertTrue(Boolean.TRUE.equals(updated), "el endpoint del itinerario tiene que aceptar el pin");
  }
}
