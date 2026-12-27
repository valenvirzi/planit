package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Las paradas del detalle: cómo se llega a la siguiente, qué pasa cuando un horario fijado no se
 * puede cumplir, qué se edita desde la ficha y cómo vuelve una parada quitada.
 */
public class PlanStopsE2E extends E2eBase {

  private static final String CLOCK_RANGE = "\\d{2}:\\d{2} – \\d{2}:\\d{2}";

  private String planDate;
  private String firstPlaceId;

  @BeforeEach
  void openACarPlan() {
    this.planDate = isoDateIn(30);
    arrange().signInAsAdmin();
    String planId = arrange()
      .createPlan(PlanDraft.named("Paradas E2E").on(this.planDate).by("CAR").withStops(3));
    open("/plans/" + planId);
    awaitStyles();
    assertThat(page.locator(".place-item")).hasCount(3);
  }

  /** [SCH] AC-27: el tramo va entre las dos paradas, con los minutos y el modo que usa el horario. */
  @Test
  void cadaParadaDiceComoSeLlegaALaSiguiente() {
    assertThat(page.locator("[data-plan-mode]")).hasText("Auto");
    Locator legs = page.locator(".stop-leg");
    assertThat(legs).hasCount(2);
    assertThat(legs.first())
      .hasText(Pattern.compile("Hasta la próxima parada: Unos \\d+ min en auto"));
    List<String> screen = legs.allInnerTexts().stream().map(PlanStopsE2E::withoutEstimate).toList();
    assertEquals(printedLegs(), screen, "la hoja impresa y la pantalla hacen la misma cuenta");
    // Quien no elige modo gasta lo del modo del plan: dos tramos en auto son $4.000.
    int byCar = estimatedCost();

    openStop(0);
    saving(() -> page.locator("select[id^='travel-mode']").selectOption("BIKE"));
    saving(() -> commit("travel-minutes", "12"));
    page.keyboard().press("Escape");
    assertThat(legs.first()).hasText(Pattern.compile("parada: 12 min en bici$"));
    assertEquals(byCar - 2000, estimatedCost());
    screen = legs.allInnerTexts().stream().map(PlanStopsE2E::withoutEstimate).toList();
    assertEquals(printedLegs(), screen);

    page.reload();
    assertThat(legs.first()).hasText(Pattern.compile("parada: 12 min en bici$"));
    assertEquals(byCar - 2000, estimatedCost());
    openStop(2);
    assertThat(page.locator("select[id^='travel-mode']")).hasCount(0);
    assertThat(field("travel-minutes")).hasCount(0);
  }

  /** [SCH] AC-28: un horario que no se puede cumplir se guarda igual, y se dice cuál se pisa. */
  @Test
  void fijarUnaHoraQueRompeElOrdenAvisaSinImpedirlo() {
    String firstName = page.locator(".stop-title").first().innerText();
    String warning = "Empieza antes de que termine la parada 1, " + firstName + ".";
    assertThat(page.locator(".schedule-conflict")).hasCount(0);

    openStop(1);
    assertThat(field("visit-date")).hasAttribute("min", this.planDate);
    saving(() -> commit("visit-time", "08:00"));
    assertThat(dialog().locator("[role='status'] .schedule-conflict")).hasText(warning);
    page.keyboard().press("Escape");
    Locator rows = page.locator(".place-item");
    assertThat(rows.nth(1).locator(".schedule-conflict")).hasText(warning);
    assertThat(rows.nth(2).locator(".schedule-conflict")).hasCount(0);
    // La otra parada también lo cuenta: el arreglo puede estar en cualquiera de las dos.
    openStop(0);
    assertThat(dialog().locator(".schedule-conflict")).containsText("empieza antes de que termine");
    page.keyboard().press("Escape");

    page.reload();
    assertThat(rows.nth(1).locator(".schedule-conflict")).hasText(warning);
    openStop(1);
    saving(() -> commit("visit-time", "18:00"));
    assertThat(page.locator(".schedule-conflict")).hasCount(0);

    // Un día anterior al del plan, en la primera parada: no hay con quién chocar y se avisa igual.
    page.keyboard().press("Escape");
    openStop(0);
    saving(() -> commit("visit-date", isoDateIn(20)));
    assertThat(dialog().locator(".schedule-conflict"))
      .hasText("Cae antes de la fecha del plan, el " + dateLabel(this.planDate) + ".");
  }

  /** [SCH] AC-28: un conflicto que aparece al reordenar se anuncia sin mover el foco. */
  @Test
  void unConflictoQueApareceAlReordenarSeAnuncia() {
    openStop(2);
    saving(() -> commit("visit-time", "18:00"));
    page.keyboard().press("Escape");
    assertThat(page.locator("#conflict-live")).hasText("");
    page.locator(".drag-handle").nth(2).press("Enter");
    page.keyboard().press("ArrowUp");
    page.keyboard().press("ArrowUp");
    saving(() -> page.keyboard().press("Enter"));
    // Fijada a las 18:00 y primera: las demás siguen desde ahí y no hay conflicto.
    assertThat(page.locator("#conflict-live")).hasText("");

    openStop(1);
    saving(() -> commit("visit-time", "09:00"));
    page.keyboard().press("Escape");
    page.locator(".drag-handle").nth(1).press("Enter");
    page.keyboard().press("ArrowDown");
    saving(() -> page.keyboard().press("Enter"));
    assertThat(page.locator("#conflict-live")).containsText("Parada 3");
    assertThat(page.locator("#conflict-live")).containsText("Empieza antes de que termine");
  }

  /** [REO] AC-13: el preview del arrastre respeta el día fijado, también si no es el del plan. */
  @Test
  void elArrastreMuestraElDiaFijadoDeUnaParada() {
    String pinned = isoDateIn(33);
    openStop(1);
    // [DIS] La ficha dice el día siempre; la fila, solo cuando no es el del plan.
    assertThat(dialog().locator(".place-fact:has(dt:text-is('Día'))"))
      .containsText(dateLabel(planDate));
    saving(() -> commit("visit-date", pinned));
    page.keyboard().press("Escape");
    Locator days = page.locator(".itinerary-day h3");
    List<String> saved = days.allInnerTexts();
    assertThat(days.nth(1)).containsText(dateLabel(pinned).substring(0, 5));

    page.locator(".drag-handle").first().press("Enter");
    assertThat(page.locator(".is-dragged")).hasCount(1);
    assertEquals(saved, days.allInnerTexts());
    assertThat(page.locator(".stop-schedule").nth(1)).containsText(dateLabel(pinned));
    page.keyboard().press("Escape");
  }

  /** [STD] AC-06: la hora se cambia desde la hora, y en la ficha editar va antes que leer. */
  @Test
  void laHoraDeLaFilaAbreLaFichaEnEseCampo() {
    Locator time = page.locator(".stop-time").nth(1);
    assertThat(time).hasText(Pattern.compile(CLOCK_RANGE));
    String range = time.innerText().trim();
    assertTrue(
      time.getAttribute("aria-label").startsWith(range),
      "el nombre empieza con lo visible"
    );
    time.press("Enter");
    assertThat(field("visit-time")).isFocused();
    assertTrue(
      dialog().locator(".visit-editor").boundingBox().y <
      dialog().locator(".place-facts").boundingBox().y,
      "el editor va antes que los datos"
    );
    page.keyboard().press("Escape");
    assertThat(time).isFocused();
  }

  /** [SCH] AC-29: la nota se edita con el mismo tope que al crear el plan. */
  @Test
  void laNotaDeUnaParadaSeEditaDesdeLaFicha() {
    openStop(0);
    Locator note = page.locator("textarea[id^='visit-note']");
    assertThat(note).hasAttribute("maxlength", "255");
    assertThat(note).hasAttribute("aria-describedby", "visit-note-help");
    assertThat(page.locator("#visit-note-help"))
      .hasText("Solo la leen quienes participan del plan.");
    saving(() -> {
      note.fill("Llevar abrigo");
      note.press("Tab");
    });
    page.keyboard().press("Escape");
    assertThat(page.locator(".stop-description").first()).hasText("Llevar abrigo");
    page.reload();
    openStop(0);
    assertThat(note).hasValue("Llevar abrigo");
    saving(() -> commit("visit-duration", "50"));
    assertThat(note).hasValue("Llevar abrigo");
    saving(() -> {
      note.fill("");
      note.press("Tab");
    });
    assertThat(page.locator(".stop-description")).hasCount(0);
  }

  /**
   * [SCH] AC-06: vaciar la hora y el día, en cualquier orden, vuelve al horario calculado. Con uno
   * solo vacío el campo pasa a decir lo mismo que la fila.
   */
  @Test
  void vaciarElDiaYLaHoraVuelveAlHorarioCalculado() {
    String derived = page.locator(".stop-schedule").nth(1).innerText();
    for (List<String> order : List.of(
      List.of("visit-time", "visit-date"),
      List.of("visit-date", "visit-time")
    )) {
      openStop(1);
      saving(() -> commit("visit-time", "17:00"));
      assertThat(page.locator(".stop-pinned")).hasCount(1);
      saving(() -> commit(order.get(0), ""));
      assertThat(field(order.get(0))).not().hasValue("");
      assertThat(page.locator(".stop-time").nth(1))
        .containsText(field("visit-time").inputValue() + " – ");
      saving(() -> commit(order.get(1), ""));
      assertThat(page.locator(".stop-pinned")).hasCount(0);
      assertThat(field("visit-date")).hasValue(this.planDate);
      page.keyboard().press("Escape");
      assertEquals(derived, page.locator(".stop-schedule").nth(1).innerText());
    }
  }

  /** [SCH] AC-06: el horario fijo se quita de una vez, y la ficha dice cómo quedó la parada. */
  @Test
  void quitarElHorarioFijoVuelveAlHorarioCalculado() {
    String derived = page.locator(".stop-schedule").nth(1).innerText();
    Locator release = dialog().locator("button:has-text('Quitar horario fijo')");
    openStop(1);
    assertThat(release).hasCount(0);
    saving(() -> commit("visit-date", isoDateIn(32)));
    saving(() -> commit("visit-time", "17:00"));
    page.route("**/places/*", Route::abort);
    release.click();
    assertThat(dialog().locator("[role='alert']"))
      .hasText("No se quitó el horario fijo. Sin conexión. Probá de nuevo.");
    assertThat(field("visit-time")).hasValue("17:00");
    page.unrouteAll();

    saving(() -> dialog().locator("button:has-text('Reintentar')").press("Enter"));
    assertThat(dialog().locator("[role='alert']")).hasCount(0);
    assertThat(release).hasCount(0);
    assertThat(page.locator(".stop-pinned")).hasCount(0);
    assertThat(field("visit-date")).hasValue(this.planDate);
    assertThat(field("visit-date")).isFocused();
    String range = page.locator(".stop-time").nth(1).innerText().trim();
    assertThat(dialog().locator(".visit-editor"))
      .containsText(
        "Quitaste el horario fijo. Ahora va el " + dateLabel(this.planDate) + ", " + range + "."
      );
    page.keyboard().press("Escape");
    assertEquals(derived, page.locator(".stop-schedule").nth(1).innerText());
  }

  /** [SCH] AC-30: deshacer devuelve la parada entera a su lugar, también con el teclado. */
  @Test
  void quitarUnaParadaSePuedeDeshacer() {
    openStop(1);
    saving(() -> commit("visit-time", "17:00"));
    saving(() -> commit("visit-duration", "50"));
    saving(() -> commit("travel-minutes", "12"));
    saving(() -> page.locator("select[id^='travel-mode']").selectOption("BUS"));
    saving(() -> {
      page.locator("textarea[id^='visit-note']").fill("Pedir mesa afuera");
      page.keyboard().press("Tab");
    });
    page.keyboard().press("Escape");
    List<String> before = page.locator(".place-item").allInnerTexts();
    String removed = page.locator(".stop-title").nth(1).innerText();

    page.locator(".stop-remove").nth(1).press("Enter");
    assertThat(page.locator(".place-item")).hasCount(2);
    Locator undo = page.locator(".planit-toast-action");
    assertThat(page.locator(".planit-toast[role='status']"))
      .containsText("Quitaste " + removed + ".");
    assertThat(undo).isFocused();
    page.keyboard().press("Enter");
    assertThat(page.locator(".place-item")).hasCount(3);
    awaitIdle();
    assertThat(page.locator(".planit-toast")).hasCount(0);
    assertThat(page.locator(".stop-title").nth(1)).isFocused();
    assertEquals(before, page.locator(".place-item").allInnerTexts());
    page.reload();
    assertThat(page.locator(".place-item")).hasCount(3);
    assertEquals(before, page.locator(".place-item").allInnerTexts());
  }

  /** [SCH] AC-30: dos bajas seguidas vuelven a su orden, y deshacer se puede reintentar. */
  @Test
  void variasBajasSeDeshacenEnCualquierOrdenYSiFallaSeReintenta() {
    List<String> before = page.locator(".stop-title").allInnerTexts();
    page.locator(".stop-remove").first().click();
    assertThat(page.locator(".place-item")).hasCount(2);
    awaitIdle();
    page.locator(".stop-remove").first().click();
    assertThat(page.locator(".place-item")).hasCount(1);
    awaitIdle();
    Locator undo = page.locator(".planit-toast-action");
    assertThat(undo).hasCount(2);

    page.route("**/places/restore", Route::abort);
    undo.first().click();
    assertThat(page.locator(".planit-toast").last())
      .containsText("No se pudo volver a poner " + before.get(0) + ". Sin conexión.");
    assertThat(undo).hasText(new String[] { "Deshacer", "Reintentar" });
    assertThat(page.locator(".place-item")).hasCount(1);
    page.unrouteAll();

    // Quedó último el aviso de la primera parada: se deshace antes que la segunda.
    undo.last().click();
    assertThat(page.locator(".place-item")).hasCount(2);
    awaitIdle();
    assertEquals(
      List.of(before.get(0), before.get(2)),
      page.locator(".stop-title").allInnerTexts()
    );
    undo.first().click();
    assertThat(page.locator(".place-item")).hasCount(3);
    awaitIdle();
    assertEquals(before, page.locator(".stop-title").allInnerTexts());
    page.reload();
    assertThat(page.locator(".stop-title")).hasText(before.toArray(String[]::new));
  }

  /** [SCH] AC-30: un plan puede pasar dos veces por el mismo lugar, y cada parada vuelve a la suya. */
  @Test
  void unaParadaDeUnLugarRepetidoSePuedeDeshacer() {
    returnToTheFirstPlace();
    openStop(3);
    saving(() -> commit("visit-duration", "50"));
    saving(() -> {
      page.locator("textarea[id^='visit-note']").fill("Cerrar donde empezamos");
      page.keyboard().press("Tab");
    });
    page.keyboard().press("Escape");
    List<String> before = page.locator(".place-item").allInnerTexts();
    Locator undo = page.locator(".planit-toast-action");

    removeStop(3);
    page.route("**/places/restore", Route::abort);
    undo.click();
    assertThat(undo).hasText("Reintentar");
    page.unrouteAll();
    undo.click();
    assertThat(page.locator(".place-item")).hasCount(4);
    awaitIdle();
    assertEquals(before, page.locator(".place-item").allInnerTexts());

    // Sin ninguna de las dos en el recorrido, se deshacen en un orden y en el otro.
    for (int firstUndone : new int[] { 0, 1 }) {
      removeStop(3);
      removeStop(0);
      undo.nth(firstUndone).click();
      assertThat(page.locator(".place-item")).hasCount(3);
      awaitIdle();
      undo.click();
      assertThat(page.locator(".place-item")).hasCount(4);
      awaitIdle();
      assertEquals(before, page.locator(".place-item").allInnerTexts());
    }
    page.reload();
    assertThat(page.locator(".place-item")).hasCount(4);
    assertEquals(before, page.locator(".place-item").allInnerTexts());
  }

  /** [SCH] AC-30: si mientras tanto alguien volvió a agregar ese lugar, deshacer no lo duplica. */
  @Test
  void deshacerNoRepiteUnLugarQueOtroVolvioAAgregar() {
    returnToTheFirstPlace();
    String name = page.locator(".stop-title").first().innerText();
    removeStop(0);
    addTheFirstPlaceElsewhere();
    // La página se entera de lo que agregó el otro con el próximo cambio propio.
    removeStop(0);
    assertThat(page.locator(".place-item")).hasCount(3);

    page.locator(".planit-toast-action").first().click();
    assertThat(page.locator("#plan-summary")).containsText(name + " ya está en el recorrido.");
    assertThat(page.locator(".place-item")).hasCount(3);
  }

  /** [SCH] AC-30: un lugar quitado, agregado de nuevo y vuelto a quitar no está: cualquiera vuelve, una vez. */
  @Test
  void deshacerSirveSiElLugarSeAgregoDeNuevoYTambienSeQuito() {
    String name = page.locator(".stop-title").first().innerText();
    returnToTheFirstPlace();
    // Queda una sola parada de ese lugar, la primera.
    removeStop(3);
    page.reload();
    awaitStyles();
    assertThat(page.locator(".place-item")).hasCount(3);
    List<String> before = page.locator(".stop-title").allInnerTexts();
    Locator undo = page.locator(".planit-toast-action");

    removeStop(0);
    addTheFirstPlaceElsewhere();
    // La página se entera con el próximo cambio propio, que después se deshace.
    removeStop(0);
    assertThat(page.locator(".place-item")).hasCount(2);
    undo.nth(1).click();
    assertThat(page.locator(".place-item")).hasCount(3);
    awaitIdle();
    removeStop(2);

    undo.first().click();
    assertThat(page.locator(".place-item")).hasCount(3);
    awaitIdle();
    assertThat(page.locator(".stop-title")).hasText(before.toArray(String[]::new));

    undo.click();
    assertThat(page.locator("#plan-summary")).containsText(name + " ya está en el recorrido.");
    assertThat(page.locator(".place-item")).hasCount(3);
  }

  /** [STD] AC-24: con el scroll propio de la columna, un pie dice que hay más, y no tapa nada. */
  @Test
  void elRecorridoDiceQueSigueMasAbajo() {
    Locator more = page.locator(".itinerary-more");
    Locator panel = page.locator("#itinerary-panel");
    page.setViewportSize(1440, 760);
    assertThat(more).isVisible();
    assertEquals(
      panel.boundingBox().y + panel.boundingBox().height,
      more.boundingBox().y,
      1.0,
      "el pie va debajo de la lista, no encima"
    );
    panel.evaluate("panel => { panel.scrollTop = panel.scrollHeight; }");
    assertThat(more).hasCount(0);
    panel.evaluate("panel => { panel.scrollTop = 0; }");
    assertThat(more).isVisible();

    page.setViewportSize(390, 844);
    assertThat(more).isHidden();
    page.setViewportSize(1440, 760);
    for (int left = 2; left > 0; left--) {
      page.locator(".stop-remove").first().click();
      assertThat(page.locator(".place-item")).hasCount(left);
      awaitIdle();
    }
    assertThat(more).hasCount(0);
  }

  /** La ficha y la fila entran a 320px sin scroll horizontal y con la hora al alcance del dedo. */
  @Test
  void laFilaYLaFichaEntranEnUnCelularChico() {
    page.setViewportSize(320, 640);
    openStop(1);
    saving(() -> commit("visit-time", "08:00"));
    Object overflow = page.evaluate(
      """
      () => {
        const dialog = document.querySelector('dialog[open]');
        return {
          page: document.documentElement.scrollWidth - window.innerWidth,
          dialog: dialog.scrollWidth - dialog.clientWidth
        };
      }
      """
    );
    assertEquals(Map.of("page", 0, "dialog", 0), overflow);
    assertNotEquals(0, dialog().locator(".schedule-conflict").count());
  }

  /** [SCH] AC-13: lo fijado a mano se corre con el plan, y volver a la fecha de antes lo restaura. */
  @Test
  void cambiarLaFechaDelPlanCorreLasParadasFijadas() {
    openStop(1);
    saving(() -> commit("visit-time", "15:00"));
    page.keyboard().press("Escape");
    openStop(2);
    saving(() -> commit("visit-date", isoDateIn(31)));
    page.keyboard().press("Escape");
    List<String> hours = page.locator(".stop-time").allInnerTexts();

    moveThePlanTo(isoDateIn(37));
    assertThat(page.locator(".planit-toast"))
      .containsText("Cambios guardados. Las 2 paradas con horario fijo se corrieron 7 días");
    assertThat(page.locator(".itinerary-day h3").first()).containsText(dayMonth(37));
    assertThat(page.locator(".itinerary-day h3").last()).containsText(dayMonth(38));
    assertThat(page.locator(".schedule-conflict")).hasCount(0);
    assertEquals(hours, page.locator(".stop-time").allInnerTexts());

    moveThePlanTo(this.planDate);
    assertThat(page.locator(".itinerary-day h3").first()).containsText(dayMonth(30));
    assertThat(page.locator(".itinerary-day h3").last()).containsText(dayMonth(31));
    assertEquals(hours, page.locator(".stop-time").allInnerTexts());
  }

  private void moveThePlanTo(String isoDate) {
    page.locator("[data-dialog='plan-config-dialog']").first().click();
    page.locator("#eventDate").fill(isoDate);
    page.waitForNavigation(() -> page.locator("#config-datos button[type='submit']").click());
    awaitStyles();
    assertThat(page.locator(".place-item")).hasCount(3);
    assertThat(page.locator("#eventDate")).hasValue(isoDate);
  }

  /** Suma al final, por la API, el lugar de la primera parada. */
  private void addTheFirstPlaceElsewhere() {
    page.evaluate(
      """
      async (placeId) => {
        const token = document.querySelector('meta[name="_csrf"]').content;
        await fetch(PLAN_DETAIL_SEED.itineraryUrl + '?placeId=' + placeId,
          { method: 'POST', headers: { 'X-CSRF-TOKEN': token } });
      }
      """,
      this.firstPlaceId
    );
  }

  private void returnToTheFirstPlace() {
    this.firstPlaceId =
      (String) page.evaluate(
        "async () => (await (await fetch(PLAN_DETAIL_SEED.itineraryUrl)).json())[0].placeId"
      );
    addTheFirstPlaceElsewhere();
    page.reload();
    awaitStyles();
    assertThat(page.locator(".place-item")).hasCount(4);
  }

  private void removeStop(int index) {
    saving(() -> page.locator(".stop-remove").nth(index).click());
  }

  private static String dayMonth(int daysAhead) {
    return dateLabel(isoDateIn(daysAhead)).substring(0, 5);
  }

  private Locator dialog() {
    return page.locator("dialog[aria-labelledby='place-detail-title']");
  }

  private Locator field(String id) {
    return page.locator("input[id^='" + id + "']");
  }

  private void openStop(int index) {
    page.locator(".stop-details").nth(index).click();
    assertThat(page.locator(".visit-editor")).isVisible();
  }

  private void commit(String id, String value) {
    Locator input = field(id);
    input.fill(value);
    input.press("Tab");
  }

  /** Hace un cambio y espera a que se guarde y a que llegue el horario nuevo. */
  private void saving(Runnable change) {
    page.waitForResponse(
      response -> !"GET".equals(response.request().method()) && response.ok(),
      change
    );
    awaitIdle();
  }

  private void awaitIdle() {
    assertThat(page.locator(".itinerary-list").first()).hasAttribute("aria-busy", "false");
  }

  private int estimatedCost() {
    return Integer.parseInt(page.locator("#itinerary-estimated-cost").innerText().replace(".", ""));
  }

  private List<String> printedLegs() {
    return page
      .locator(".print-stop-leg")
      .allTextContents()
      .stream()
      .map(leg -> leg.replace("→ ", "").trim())
      .toList();
  }

  private static String withoutEstimate(String leg) {
    return leg.replaceFirst("(?s)^Hasta la próxima parada:\\s*(Unos )?", "").trim();
  }
}
