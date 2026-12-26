package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Locator;
import com.valhalla.e2e.views.WebPage;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** "Otra sugerencia" en el detalle de un plan sorpresa: cambia las paradas de ese mismo plan. */
public class SurprisePlanE2E extends E2eBase {

  private String planPath;

  @BeforeEach
  void openASurprisePlan() {
    arrange().signInAsAdmin();
    planPath = "/plans/" + arrange().createSurprisePlan("mixto", "90000");
    openPlan();
    assertThat(stops()).hasCount(3);
  }

  @Test
  void conElTecladoCambiaLasParadasYElFocoQuedaEnElRecorrido() {
    List<String> before = titles();

    suggestButton().focus();
    page.keyboard().press("Enter");

    page.waitForURL("**" + planPath + "#itinerary-heading");
    assertThat(page.locator("#itinerary-heading")).isFocused();
    assertThat(page.getByText("Cambiamos las paradas")).isVisible();
    List<String> after = titles();
    assertFalse(after.isEmpty());
    assertTrue(Collections.disjoint(before, after), before + " / " + after);
  }

  @Test
  void preguntaSoloSiSePierdeAlgoCargadoAMano() {
    List<String> before = titles();
    stops().first().click();
    Locator note = page.locator("textarea[id^='visit-note']");
    note.fill("Entradas a nombre de Ana");
    page.waitForResponse(
      response -> "PUT".equals(response.request().method()),
      () -> note.press("Tab")
    );
    openPlan();

    suggestButton().click();
    Locator dialog = page.locator("#confirm-dialog");
    assertThat(dialog).containsText("¿Cambiar las paradas?");
    page.keyboard().press("Escape");
    assertThat(dialog).isHidden();
    assertThat(suggestButton()).isEnabled();
    assertThat(suggestButton()).isFocused();
    assertEquals(before, titles());

    suggestButton().click();
    page.locator("#confirm-dialog-accept").click();
    page.waitForURL("**" + planPath + "#itinerary-heading");
    awaitStyles();
    assertTrue(Collections.disjoint(before, titles()));
  }

  @Test
  void siNoHayOtrosLugaresLoDiceAlLadoDelBoton() {
    // Con presupuesto cero solo entran los lugares gratis: la segunda vez ya no queda ninguno.
    planPath = "/plans/" + arrange().createSurprisePlan("aire_libre", "0");
    openPlan();
    // Gratis para dos sigue siendo gratis: lo dice cada parada, y el presupuesto una sola vez.
    assertThat(page.locator("#itinerary-estimate-free")).isVisible();
    assertThat(page.locator("#itinerary-estimate-amount")).isHidden();
    assertThat(page.locator(".stop-tags .badge-app:text-is('Gratis')")).hasCount(titles().size());
    List<String> before = titles();
    for (int tries = 0; tries < 2 && !page.locator("#surprise-notice").isVisible(); tries++) {
      before = titles();
      page.waitForNavigation(() -> suggestButton().click());
      awaitStyles();
    }

    assertThat(page.locator("#surprise-notice")).containsText("No cambiamos nada");
    assertThat(page.locator("#surprise-notice")).isFocused();
    assertEquals(before, titles());
  }

  @Test
  void dosPedidosALaVezNoSumanSusParadas() {
    Object statuses = page.evaluate(
      """
      async (url) => {
        const form = document.querySelector('form[action$="/surprise"]');
        const send = () => fetch(url, { method: 'POST', body: new URLSearchParams(new FormData(form)) });
        const answers = await Promise.all([send(), send(), send()]);
        return answers.map((answer) => answer.status).join();
      }
      """,
      WebPage.serverUrl() + planPath + "/surprise"
    );
    assertEquals("200,200,200", statuses);

    openPlan();
    int count = titles().size();
    assertTrue(count >= 1 && count <= 3, "quedaron " + count + " paradas");
    assertEquals(count, titles().stream().distinct().count());
  }

  private void openPlan() {
    open(planPath);
    awaitStyles();
    assertThat(suggestButton()).isVisible();
  }

  private Locator suggestButton() {
    return page.locator("form[action$='/surprise'] button");
  }

  private Locator stops() {
    return page.locator(".stop-details");
  }

  private List<String> titles() {
    assertThat(stops().first()).isVisible();
    return page.locator(".stop-title").allInnerTexts();
  }
}
