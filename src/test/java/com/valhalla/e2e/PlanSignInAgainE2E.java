package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.valhalla.e2e.views.PlansPage;
import com.valhalla.e2e.views.WebPage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * La sesión vence con el detalle del plan abierto: lo que se había escrito en una parada o en la
 * configuración sigue ahí después de entrar de nuevo, sin guardar, y solo para esa cuenta.
 */
public class PlanSignInAgainE2E extends E2eBase {

  private static final String OWNER = "duenia.sesion@unlam.edu.ar";
  private static final String EDITOR = "editora.sesion@unlam.edu.ar";
  private static final String NOTE = "Llevar abrigo 🧉\ny agua";

  private final List<String> questions = new ArrayList<>();
  private String planId;

  @BeforeEach
  void openAPlan() {
    arrange().registerUser("Editora", "Sesión", EDITOR);
    newContext();
    arrange().registerUser("Dueña", "Sesión", OWNER);
    planId = arrange().createPlan(PlanDraft.named("Volver a entrar E2E").withStops(3));
    openThePlan();
    page.onDialog(dialog -> {
      questions.add(dialog.type());
      dialog.accept();
    });
  }

  /** Lo de la ficha abierta vuelve en la ficha; lo de otra parada, en su fila. */
  @Test
  void loEscritoEnLasParadasSigueAhiAlVolverAEntrar() {
    Locator rows = page.locator(".place-item");
    openStop(1);
    endTheSession();
    commit(page.locator("input[id^='visit-duration']"), "55");
    assertThat(page.locator("#duration-error")).containsText("Tu sesión venció");
    page.keyboard().press("Escape");
    openStop(0);
    commit(note(), NOTE);
    page.locator("#visit-note-error a").click();
    signInAs(OWNER);

    assertEquals(List.of(), questions, "lo escrito espera: irse a entrar no pregunta");
    new WebPage(page).waitForPath("/plans/" + planId);
    assertThat(note()).hasValue(NOTE);
    assertThat(note()).isFocused();
    assertThat(page.locator("#visit-note-error"))
      .hasText("No se guardó la nota. Recuperamos lo que habías escrito.");
    page.locator("dialog[open] button:has-text('Reintentar')").click();
    assertThat(page.locator("dialog[open] .save-status")).hasText("Guardado");
    page.keyboard().press("Escape");

    assertThat(rows.nth(1).locator("[role='alert']"))
      .hasText("No se guardó la duración. Recuperamos lo que habías escrito.");
    rows.nth(1).locator("button:has-text('Reintentar')").click();
    assertThat(page.locator(".save-failure")).hasCount(0);

    page.reload();
    assertThat(rows.first().locator(".stop-description")).hasText("Llevar abrigo 🧉 y agua");
    assertThat(page.locator("dialog[open]")).hasCount(0);
    openStop(1);
    assertThat(page.locator("input[id^='visit-duration']")).hasValue("55");
  }

  /** Un plan puede pasar dos veces por el mismo lugar: lo escrito es de la parada, no del lugar. */
  @Test
  void laNotaDeUnLugarRepetidoVuelveASuParada() {
    planId = createAPlanThatReturnsToItsFirstPlace();
    openThePlan();
    Locator rows = page.locator(".place-item");
    openStop(2);
    endTheSession();
    commit(note(), NOTE);
    assertThat(rows.first().locator("[role='alert']")).hasCount(0);
    page.locator("#visit-note-error a").click();
    signInAs(OWNER);

    new WebPage(page).waitForPath("/plans/" + planId);
    assertThat(note()).hasValue(NOTE);
    page.locator("dialog[open] button:has-text('Reintentar')").click();
    assertThat(page.locator("dialog[open] .save-status")).hasText("Guardado");

    page.reload();
    assertThat(rows.nth(2).locator(".stop-description")).hasText("Llevar abrigo 🧉 y agua");
    assertThat(rows.first().locator(".stop-description")).hasCount(0);
  }

  /** La configuración se manda como formulario: vuelve a su pestaña, abierta y sin guardar. */
  @Test
  void laConfiguracionEscritaSigueAhiAlVolverAEntrar() {
    PlansPage plans = new PlansPage(page);
    plans.openConfigTab("Presupuesto");
    page.fill("#budget-min", "1000");
    page.fill("#budget-max", "5000");
    page.fill("#budget-notes", "Entradas");
    endTheSession();
    page.locator("#config-presupuesto button[type='submit']").click();
    page.locator("main a[href*='/auth/login']").click();
    signInAs(OWNER);

    assertEquals(List.of(), questions);
    new WebPage(page).waitForPath("/plans/" + planId);
    Locator config = page.locator("#plan-config-dialog");
    assertThat(config).containsText("Recuperamos lo que habías escrito. Todavía no se guardó.");
    assertThat(page.locator("#budget-min")).isVisible();
    assertThat(page.locator("#budget-min")).hasValue("1000");
    assertThat(page.locator("#budget-max")).hasValue("5000");
    assertThat(page.locator("#budget-notes")).hasValue("Entradas");
    page.keyboard().press("Escape");
    assertThat(config).containsText("Si cerrás, se pierden.");
    config.locator("button:has-text('Seguir editando')").click();
    page.locator("#config-presupuesto button[type='submit']").click();
    assertThat(page.locator("#budget-description")).hasText("Entradas");
    assertThat(config).isHidden();
  }

  /** Si en esa pestaña entra otra persona del plan, no ve nada de lo que no se guardó. */
  @Test
  void loEscritoNoSeLeMuestraAOtraCuenta() {
    arrange().invite(planId, EDITOR, "editor");
    newContext();
    arrange().signInAs(EDITOR);
    open(ResetDatabase.invitationLinkOf(EDITOR));
    page.click("button:text-is('Aceptar')");
    new WebPage(page).waitForPath("/plans/" + planId);
    newContext();
    arrange().signInAs(OWNER);
    openThePlan();
    leaveANoteUnsaved();
    signInAs(EDITOR);

    new WebPage(page).waitForPath("/plans/" + planId);
    thenNothingIsWaiting();
    page.keyboard().press("Escape");

    new PlansPage(page).openPlanConfig();
    page.fill("#name", "Lo que escribió la editora");
    endTheSession();
    page.locator("#config-datos button[type='submit']").click();
    page.locator("main a[href*='/auth/login']").click();
    signInAs(OWNER);
    new WebPage(page).waitForPath("/plans/" + planId);
    assertThat(page.locator(".place-item")).hasCount(3);
    assertThat(page.locator("#plan-config-dialog")).isHidden();
    assertThat(page.locator("#name")).hasValue("Volver a entrar E2E");
  }

  /** Cerrar sesión, desde cualquier página, también lo borra. */
  @Test
  void cerrarSesionBorraLoQueHabiaQuedado() {
    leaveANoteUnsaved();
    arrange().signInAs(OWNER);
    open("/plans");
    page.locator("form[action$='/auth/logout']").first().evaluate("form => form.requestSubmit()");
    new WebPage(page).waitForPath("/auth/login");
    arrange().signInAs(OWNER);
    openThePlan();
    thenNothingIsWaiting();
  }

  private String createAPlanThatReturnsToItsFirstPlace() {
    Object detail = page.evaluate(
      """
      async () => {
        const places = await (await fetch('/api/places')).json();
        const body = new URLSearchParams({ name: 'Ida y vuelta E2E', transportMode: 'WALK',
          eventDate: document.getElementById('eventDate').value, eventTime: '10:00' });
        [0, 1, 0].forEach((place, stop) => body.set(`places[${stop}].placeId`, places[place].id));
        const token = document.querySelector('meta[name="_csrf"]').content;
        return (await fetch('/plans', { method: 'POST', body, headers: { 'X-CSRF-TOKEN': token } })).url;
      }
      """
    );
    return String.valueOf(detail).replaceAll(".*/", "");
  }

  private void leaveANoteUnsaved() {
    openStop(0);
    endTheSession();
    commit(note(), NOTE);
    page.locator("#visit-note-error a").click();
    assertThat(page.locator("#btn-login")).isVisible();
  }

  private void thenNothingIsWaiting() {
    openStop(0);
    assertThat(note()).hasValue("");
    assertThat(page.locator(".save-failure")).hasCount(0);
  }

  private void openThePlan() {
    open("/plans/" + planId);
    awaitStyles();
    assertThat(page.locator(".place-item")).hasCount(3);
  }

  private void openStop(int index) {
    page.locator(".stop-details").nth(index).click();
    assertThat(page.locator(".visit-editor")).isVisible();
  }

  private Locator note() {
    return page.locator("textarea[id^='visit-note']");
  }

  private void commit(Locator input, String value) {
    input.fill(value);
    input.press("Tab");
  }

  private void endTheSession() {
    context.clearCookies(new BrowserContext.ClearCookiesOptions().setName("JSESSIONID"));
  }

  private void signInAs(String email) {
    page.fill("#email", email);
    page.fill("#password", Arrange.PASSWORD);
    page.click("#btn-login");
  }
}
