package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.Media;
import com.valhalla.e2e.views.PlansPage;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * E2E del itinerario imprimible (docs/specs/27-PRINT.md, E-PRINT-01..04): con la media de impresion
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

  /** La hoja la arma el servidor al cargar: cada cambio guardado sin recargar también llega. */
  @Test
  void E_PRINT_04_theSheetFollowsEveryEditWithoutReloading() {
    openPlanWithTwoStops();
    List<String> original = printedSheet(page);

    Locator handle = page.locator(".drag-handle").first();
    handle.press("Enter");
    handle.press("ArrowDown");
    saving(() -> handle.press("Enter"));
    assertSheetIsUpToDate(original);

    Locator places = new PlansPage(page).openPlaceSearch();
    List<String> reordered = printedSheet(page);
    saving(() -> places.first().click());
    assertSheetIsUpToDate(reordered);

    page.locator(".stop-details").first().click();
    assertThat(page.locator(".visit-editor")).isVisible();
    for (String[] edit : new String[][] {
      { "visit-duration", "45" },
      { "visit-time", "13:15" },
      { "visit-date", isoDateIn(40) },
    }) {
      List<String> previous = printedSheet(page);
      Locator field = page.locator(".visit-editor input[id^='" + edit[0] + "']");
      saving(() -> {
        field.fill(edit[1]);
        field.blur();
      });
      assertSheetIsUpToDate(previous);
      assertThat(page.locator(".stop-remove").first()).isEnabled();
    }
    for (String note : new String[] { "Reservar a nombre de Ada & Grace <3\nPiso 2", "" }) {
      List<String> previous = printedSheet(page);
      Locator field = page.locator(".visit-editor textarea[id^='visit-note']");
      page.waitForResponse(
        response -> "PUT".equals(response.request().method()),
        () -> {
          field.fill(note);
          field.blur();
        }
      );
      assertSheetIsUpToDate(previous);
    }
    page.keyboard().press("Escape");

    for (int left = 2; left >= 0; left--) {
      List<String> previous = printedSheet(page);
      saving(() -> page.locator(".stop-remove").first().click());
      assertSheetIsUpToDate(previous);
      assertThat(page.locator("li.place-item")).hasCount(left);
    }
    assertThat(page.locator(".print-sheet-empty")).hasText("Este plan todavía no tiene lugares.");
  }

  /** Lo que el detalle le avisa a quien edita, el link compartido y las dos hojas lo dicen sin culpas. */
  @Test
  void E_PRINT_05_overlappingStopsAreMarkedInTheSharedLinkAndOnPaper() {
    PlanDraft draft = PlanDraft.named(PLAN_NAME).startingAt("09:00").withStops(2).published();
    String planPath = "/plans/" + arrange().createPlan(draft);
    open(planPath + "/public");
    assertThat(page.locator("[data-plan-stop]")).hasCount(2);
    assertThat(page.getByText("Empieza antes")).hasCount(0);

    open(planPath);
    assertThat(page.locator("li.place-item")).hasCount(2);
    pinStopToNextDay(1, isoDateIn(30), "09:05");
    page.reload();
    assertThat(page.locator(".schedule-conflict")).hasCount(1);
    assertThat(page.locator(".schedule-conflict"))
      .containsText("Empieza antes de que termine la parada 1");
    assertOnlyTheSecondStopOverlapsOnPaper();

    page.setViewportSize(320, 640);
    open(planPath + "/public");
    awaitStyles();
    assertThat(page.locator("[data-plan-stop]").nth(0)).not().containsText("Empieza antes");
    assertThat(page.locator("[data-plan-stop]").nth(1))
      .containsText("Empieza antes de que termine la parada 1");
    assertEquals(
      true,
      page.evaluate("() => document.documentElement.scrollWidth <= window.innerWidth"),
      "la marca entra en 320px"
    );
    assertOnlyTheSecondStopOverlapsOnPaper();
  }

  private void assertOnlyTheSecondStopOverlapsOnPaper() {
    Locator schedules = page.locator("[data-print-sheet] .print-stop-schedule");
    assertThat(schedules.nth(0)).not().containsText("Empieza antes");
    assertThat(schedules.nth(1)).containsText(" · Empieza antes de que termine la parada 1");
  }

  /** Hace un cambio y espera el itinerario recalculado que la página pide después de guardarlo. */
  private void saving(Runnable change) {
    page.waitForResponse(
      response -> "GET".equals(response.request().method()) && response.url().endsWith("/places"),
      change
    );
  }

  /** La hoja cambió y es la misma que el servidor arma para quien abre el plan ahora. */
  private void assertSheetIsUpToDate(List<String> previous) {
    Page reopened = page.context().newPage();
    reopened.navigate(page.url());
    List<String> expected = printedSheet(reopened);
    reopened.close();
    assertNotEquals(previous, expected, "el cambio se tiene que notar en el papel");
    page.waitForCondition(() -> expected.equals(printedSheet(page)));
  }

  private static List<String> printedSheet(Page from) {
    return from
      .locator(
        "[data-print-sheet] :is(.print-day-heading, .print-stop-number, .print-stop-title, " +
        ".print-stop-schedule, .print-stop-address, .print-stop-note, .print-stop-leg)"
      )
      .allTextContents()
      .stream()
      .map(text -> text.replaceAll("\\s+", " ").trim())
      .toList();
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
