package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.SelectOption;
import com.valhalla.e2e.views.PlansPage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * El detalle del plan con la red lenta: qué pasa con un cambio hecho mientras otro se guarda. Lo que
 * se escribe en la ficha de una parada espera su turno; la lista queda bloqueada, y se nota.
 *
 * <p>Los pedidos al itinerario quedan retenidos hasta que el test los suelta, así que "mientras se
 * guarda" dura lo que el test necesita y nunca depende del reloj.
 */
public class PlanSavingE2E extends E2eBase {

  private static final Pattern ITINERARY = Pattern.compile("/api/plans/[^/]+/places");

  /** Las escrituras que la página mandó y el servidor todavía no recibió. */
  private final Deque<Route> held = new ArrayDeque<>();
  private final Deque<Route> heldReads = new ArrayDeque<>();
  private final List<String> writes = new ArrayList<>();
  private boolean holdReads;
  private int inFlight;
  private String planId;

  @BeforeEach
  void openAPlanOnASlowNetwork() {
    arrange().signInAsAdmin();
    planId = arrange().createPlan(PlanDraft.named("Guardado lento E2E").withStops(3));
    open("/plans/" + planId);
    awaitStyles();
    assertThat(page.locator(".place-item")).hasCount(3);
    page.route(ITINERARY, this::hold);
    page.onRequestFinished(request -> {
      if (!"GET".equals(request.method()) && request.url().contains("/api/plans/")) {
        inFlight--;
      }
    });
  }

  /** Dos campos seguidos se guardan los dos, de a uno, y una respuesta no pisa lo que se escribe. */
  @Test
  void loEscritoEnLaFichaMientrasSeGuardaTambienSeGuarda() {
    openStop(0);
    commit(field("visit-duration"), "55");
    awaitHeldWrite();
    commit(field("travel-minutes"), "33");
    commit(field("visit-duration"), "60");
    commit(field("visit-duration"), "65");
    field("visit-time").fill("11:20");
    field("travel-minutes").focus();
    page.keyboard().press("Control+A");
    page.keyboard().type("4");
    awaitLayout();
    assertEquals(1, writes.size(), "el segundo cambio no sale mientras el primero viaja");
    assertThat(page.locator(".visit-editor .saving-note")).isVisible();

    release();
    awaitHeldWrite();
    assertTrue(writes.get(1).contains("\"durationMinutes\":55"), "el segundo parte del primero");
    assertTrue(writes.get(1).contains("\"travelMinutesToNext\":33"), writes.get(1));
    release();
    awaitHeldWrite();
    // El 60 ya no es lo que se quiso guardar: sale directo el 65.
    assertTrue(writes.get(2).contains("\"durationMinutes\":65"), writes.get(2));
    release();
    awaitHeldWrite();
    assertTrue(writes.get(3).contains("\"visitTime\":\"11:20\""), writes.get(3));
    release();
    awaitIdle();
    assertThat(field("travel-minutes")).hasValue("4");
    assertThat(field("travel-minutes")).isFocused();

    page.unrouteAll();
    page.reload();
    openStop(0);
    assertThat(field("visit-duration")).hasValue("65");
    assertThat(field("travel-minutes")).hasValue("33");
    assertThat(field("visit-time")).hasValue("11:20");
  }

  /** Si uno falla, vuelve al valor guardado y se avisa; el que esperaba se guarda igual. */
  @Test
  void siUnCambioDeLaFichaFallaElSiguienteSeGuardaIgual() {
    openStop(0);
    String duration = field("visit-duration").inputValue();
    commit(field("visit-duration"), "55");
    awaitHeldWrite();
    commit(field("travel-minutes"), "33");

    fail("No se guardó la duración.");
    awaitHeldWrite();
    assertTrue(!writes.get(1).contains("\"durationMinutes\":55"), "lo rechazado no se repite");
    release();
    awaitIdle();

    assertThat(page.locator("dialog[open] [role='alert']")).hasText("No se guardó la duración.");
    assertThat(field("visit-duration")).hasValue(duration);
    assertThat(field("travel-minutes")).hasValue("33");
  }

  /** La ficha se abre sin esperar a la red, y lo que llega después no pisa lo que se escribe. */
  @Test
  void laFichaSeAbreEnElActoYLoEscritoSobreviveALaRespuesta() {
    holdReads = true;
    openStop(0);
    page.waitForCondition(() -> !heldReads.isEmpty());
    Locator note = page.locator("textarea[id^='visit-note']");
    note.pressSequentially("Llevar abr");
    page.waitForResponse("**/places", () -> heldReads.poll().resume());
    awaitLayout();
    assertThat(note).hasValue("Llevar abr");
    assertThat(note).isFocused();
    note.pressSequentially("igo");
    holdReads = false;
    note.press("Tab");
    awaitHeldWrite();
    assertTrue(writes.get(0).contains("\"description\":\"Llevar abrigo\""), writes.get(0));
    release();
    awaitIdle();
    assertThat(page.locator(".stop-description").first()).hasText("Llevar abrigo");
  }

  /** Una consulta que llega después de un cambio trae lo de antes: no lo deshace en pantalla. */
  @Test
  void unaConsultaViejaNoPisaUnCambioPosterior() {
    holdReads = true;
    openStop(0);
    page.waitForCondition(() -> !heldReads.isEmpty());
    Route old = heldReads.poll();
    holdReads = false;
    commit(field("visit-duration"), "55");
    awaitHeldWrite();
    release();
    awaitIdle();
    old.fulfill(new Route.FulfillOptions().setContentType("application/json").setBody("[]"));
    awaitLayout();
    assertThat(page.locator("dialog[open] [role='alert']")).hasCount(0);
    assertThat(field("visit-duration")).hasValue("55");
  }

  /** Sin poder consultar, la ficha muestra lo que ya tenía y lo dice. */
  @Test
  void siFallaLaConsultaLaFichaLoDiceYSeSigueUsando() {
    String name = titles().get(1);
    holdReads = true;
    openStop(1);
    page.waitForCondition(() -> !heldReads.isEmpty());
    heldReads.poll().abort();
    assertThat(page.locator("dialog[open] [role='alert']"))
      .containsText("No se pudo consultar si hubo cambios");
    assertThat(page.locator("#place-detail-title")).hasText(name);
  }

  /** Dos "Ver más" seguidos con un guardado en viaje: queda abierta la última que se pidió. */
  @Test
  void ganaElUltimoVerMasAunqueHayaUnGuardadoEnViaje() {
    openStop(0);
    commit(field("visit-duration"), "55");
    awaitHeldWrite();
    page.keyboard().press("Escape");
    page.evaluate(
      "() => { const more = document.querySelectorAll('.stop-details'); more[1].click(); more[2].click(); }"
    );
    Locator title = page.locator("#place-detail-title");
    assertThat(title).hasText(titles().get(2));
    release();
    awaitIdle();
    assertThat(title).hasText(titles().get(2));
    assertThat(field("visit-duration")).not().hasValue("55");
  }

  /** La nota que no se pudo guardar queda escrita: volver a escribirla es lo que más cuesta. */
  @Test
  void laNotaRechazadaQuedaEscrita() {
    openStop(0);
    Locator note = page.locator("textarea[id^='visit-note']");
    note.fill("Llevar abrigo");
    note.press("Tab");
    awaitHeldWrite();
    fail("No se guardó la nota.");
    awaitIdle();
    assertThat(page.locator("dialog[open] [role='alert']")).hasText("No se guardó la nota.");
    assertThat(note).hasValue("Llevar abrigo");
  }

  /** Volver a abrir la ficha con el cambio en viaje muestra lo que se está guardando. */
  @Test
  void laFichaQueSeReabreMuestraElCambioEnViaje() {
    openStop(0);
    commit(field("visit-duration"), "55");
    awaitHeldWrite();
    page.keyboard().press("Escape");
    Locator dialog = page.locator("dialog[aria-labelledby='place-detail-title']");
    assertThat(dialog).isHidden();
    openStop(0);
    assertThat(field("visit-duration")).hasValue("55");

    release();
    awaitIdle();
    assertThat(field("visit-duration")).hasValue("55");
  }

  /** Reordenar bloquea la lista a la vista hasta que el horario nuevo llegó, y después sigue. */
  @Test
  void laListaQuedaBloqueadaMientrasSeGuardaUnReorden() {
    List<String> original = titles();
    page.locator("button[aria-controls='add-place-panel']").click();
    page.getByLabel("Lugar para agregar al plan").selectOption(new SelectOption().setIndex(1));
    holdReads = true;

    moveFirstStopDown();
    awaitHeldWrite();
    List<String> moved = List.of(original.get(1), original.get(0), original.get(2));
    assertEquals(moved, titles());
    assertListLocked();
    // Arrastrar desde la tarjeta, con mouse, no levanta nada.
    dragWithTheMouseFromTheCard(2, 0);
    assertThat(page.locator(".is-dragged")).hasCount(0);
    assertEquals(moved, titles());

    // El orden ya se guardó, pero el horario nuevo todavía no llegó: soltar acá otra parada la
    // devolvía a su lugar cuando llegaba la respuesta.
    release();
    page.waitForCondition(() -> !heldReads.isEmpty());
    assertListLocked();
    holdReads = false;
    heldReads.poll().resume();
    awaitIdle();
    // El foco vuelve a la manija que lo tenía.
    assertThat(page.locator(".drag-handle").nth(1)).isFocused();

    dragWithTheMouseFromTheCard(2, 0);
    awaitHeldWrite();
    release();
    awaitIdle();
    assertEquals(List.of(original.get(2), original.get(1), original.get(0)), titles());
    page.unrouteAll();
    page.reload();
    assertThat(page.locator(".stop-title").first()).hasText(original.get(2));
  }

  @Test
  void unReordenRechazadoVuelveAlOrdenGuardadoYDesbloqueaLaLista() {
    List<String> original = titles();
    moveFirstStopDown();
    awaitHeldWrite();
    fail("No se guardó el orden.");
    awaitIdle();

    assertThat(page.locator("#plan-summary [role='alert']")).hasText("No se guardó el orden.");
    assertEquals(original, titles());
    assertThat(page.locator(".drag-handle").first()).isEnabled();
  }

  /** El orden se guardó y lo que falló es traer el horario: no se deshace, y se dice. */
  @Test
  void siFallaTraerElHorarioElOrdenGuardadoQueda() {
    List<String> original = titles();
    holdReads = true;
    moveFirstStopDown();
    awaitHeldWrite();
    release();
    page.waitForCondition(() -> !heldReads.isEmpty());
    heldReads.poll().abort();
    awaitIdle();

    assertThat(page.locator("#plan-summary [role='alert']")).containsText("El cambio se guardó");
    assertEquals(List.of(original.get(1), original.get(0), original.get(2)), titles());
  }

  /** Una parada levantada con el teclado se baja, y se anuncia, si se hace otro cambio. */
  @Test
  void quitarUnaParadaConOtraLevantadaNoDejaLaListaAMedias() {
    List<String> original = titles();
    page.locator(".drag-handle").first().press("Enter");
    page.keyboard().press("ArrowDown");
    page.locator(".stop-remove").last().click();
    awaitHeldWrite();
    assertThat(page.locator("#reorder-live")).hasText("Reorden cancelado.");
    assertEquals(original, titles());
    release();
    assertThat(page.locator(".place-item")).hasCount(2);
    awaitIdle();
    assertEquals(original.subList(0, 2), titles());
  }

  /** El lugar elegido mientras se agrega el anterior queda elegido. */
  @Test
  void elegirElProximoLugarMientrasSeAgregaElAnteriorNoSePierde() {
    page.locator("button[aria-controls='add-place-panel']").click();
    Locator picker = page.getByLabel("Lugar para agregar al plan");
    Locator add = page.locator("#add-place-panel button");
    picker.selectOption(new SelectOption().setIndex(1));
    add.click();
    awaitHeldWrite();
    assertThat(add).isDisabled();
    String next = picker.selectOption(new SelectOption().setIndex(3)).get(0);
    release();
    assertThat(page.locator(".place-item")).hasCount(4);
    awaitIdle();
    assertThat(picker).hasValue(next);
    assertThat(add).isEnabled();
  }

  /** El nombre de un plan sorpresa se confirma con Enter aunque haya otro cambio en viaje. */
  @Test
  void elNombreConfirmadoMientrasSeGuardaOtraCosaTambienSeGuarda() {
    new PlansPage(page).openConfigTab("Presupuesto");
    page.fill("#budget-min", "1000");
    page.fill("#budget-max", "90000");
    page.fill("#budget-notes", "Sorprendeme: prueba");
    page.locator("button:has-text('Guardar presupuesto')").click();
    page.getByLabel("Editar el nombre del plan").waitFor();
    awaitStyles();
    if (page.locator("#plan-config-dialog").isVisible()) {
      page.keyboard().press("Escape");
    }

    moveFirstStopDown();
    awaitHeldWrite();
    page.getByLabel("Editar el nombre del plan").click();
    Locator name = page.locator("input[aria-label='Nombre del plan']");
    name.fill("Nombre nuevo");
    name.press("Enter");
    awaitLayout();
    assertThat(page.locator(".plan-header form button[type='submit']")).hasText("Guardando…");
    release();
    assertThat(page.locator(".plan-header h2")).hasText("Nombre nuevo");
    assertThat(page.locator(".plan-header h2")).isVisible();
    awaitIdle();
    page.unrouteAll();
    page.reload();
    assertThat(page.locator(".plan-header h2")).hasText("Nombre nuevo");
  }

  /** Irse con un cambio sin guardar lo perdería: el navegador pregunta. Sin cambios, no. */
  @Test
  void salirConUnCambioSinGuardarPreguntaAntes() {
    List<String> questions = new ArrayList<>();
    page.onDialog(dialog -> {
      questions.add(dialog.type());
      dialog.dismiss();
    });
    openStop(0);
    commit(field("visit-duration"), "55");
    awaitHeldWrite();
    page.keyboard().press("Escape");
    page.locator("nav a[href$='/plans']").first().click();
    page.waitForCondition(() -> !questions.isEmpty());
    assertEquals(List.of("beforeunload"), questions);
    assertTrue(page.url().endsWith("/plans/" + planId), "quedarse no pierde la página");

    release();
    awaitIdle();
    page.locator("nav a[href$='/plans']").first().click();
    page.waitForURL("**/plans");
    assertEquals(1, questions.size(), "con todo guardado se sale sin preguntas");
  }

  private void hold(Route route) {
    if ("GET".equals(route.request().method())) {
      if (holdReads) {
        heldReads.add(route);
      } else {
        route.resume();
      }
      return;
    }
    inFlight++;
    assertEquals(1, inFlight, "nunca hay dos escrituras a la vez");
    writes.add(String.valueOf(route.request().postData()));
    held.add(route);
  }

  private void awaitHeldWrite() {
    page.waitForCondition(() -> !held.isEmpty());
  }

  private void release() {
    held.poll().resume();
  }

  private void fail(String message) {
    held
      .poll()
      .fulfill(
        new Route.FulfillOptions()
          .setStatus(500)
          .setContentType("application/json")
          .setBody("{\"error\":\"" + message + "\"}")
      );
  }

  private void awaitIdle() {
    assertThat(page.locator(".itinerary-list").first()).hasAttribute("aria-busy", "false");
  }

  private void assertListLocked() {
    assertThat(page.locator(".itinerary-list").first()).hasAttribute("aria-busy", "true");
    assertThat(page.locator("#itinerary-panel .saving-note")).isVisible();
    assertThat(page.locator(".drag-handle:not(:disabled)")).hasCount(0);
    assertThat(page.locator(".stop-remove:not(:disabled)")).hasCount(0);
    assertThat(page.locator("#add-place-panel button")).isDisabled();
  }

  private List<String> titles() {
    return page.locator(".stop-title").allInnerTexts();
  }

  private void openStop(int index) {
    page.locator(".stop-details").nth(index).click();
    assertThat(page.locator(".visit-editor")).isVisible();
  }

  private Locator field(String id) {
    return page.locator("input[id^='" + id + "']");
  }

  /** Escribe y sale del campo con Tab, que es cuando el cambio queda confirmado. */
  private void commit(Locator input, String value) {
    input.fill(value);
    input.press("Tab");
  }

  private void moveFirstStopDown() {
    page.locator(".drag-handle").first().press("Enter");
    page.keyboard().press("ArrowDown");
    assertThat(page.locator("#reorder-live")).containsText("posición 2 de 3");
    page.keyboard().press("Enter");
  }

  private void dragWithTheMouseFromTheCard(int from, int to) {
    page
      .locator(".place-item")
      .nth(to)
      .evaluate("row => row.scrollIntoView({ block: 'start', behavior: 'instant' })");
    BoundingBox card = page.locator(".place-item .stop-tags").nth(from).boundingBox();
    BoundingBox target = page.locator(".place-item").nth(to).boundingBox();
    page.mouse().move(card.x + card.width - 4, card.y + card.height / 2);
    page.mouse().down();
    page.mouse().move(target.x + target.width / 2, target.y + 5);
    awaitLayout();
    page.mouse().up();
  }
}
