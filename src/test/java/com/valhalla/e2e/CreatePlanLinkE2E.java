package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Dialog;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.valhalla.e2e.views.WebPage;
import org.junit.jupiter.api.Test;

/** "Crear plan" abre la creación desde cualquier página: 02-PLC, AC-20. */
public class CreatePlanLinkE2E extends E2eBase {

  private static final String CREATE = "/explore?create";
  private static final String PLACE = "MALBA";

  /** E-10: con teclado y en escritorio, del feed al nombre del plan; cancelar y volver. */
  @Test
  void fromTheFeedTheFormTakesTheFocusAndCancelStaysInExplore() {
    arrange().signInAsAdmin();
    open("/for-you");
    page.locator("main a:has-text('Crear plan')").press("Enter");

    assertThat(name()).isFocused();
    assertThat(page).hasURL(baseUrl() + CREATE);

    page.locator("#plans-aside button:has-text('Cancelar')").click();
    assertThat(name()).hasCount(0);
    assertThat(page).hasURL(baseUrl() + "/explore");
    assertThat(page.locator("#plans-aside button:has-text('Crear plan')")).isFocused();

    page.goBack();
    assertThat(page).hasURL(baseUrl() + "/for-you");
  }

  /** E-11: recargar pregunta si hay algo cargado y, sin nada, vuelve a mostrar el formulario. */
  @Test
  void reloadingKeepsTheFormAndAsksBeforeLosingTheDraft() {
    arrange().signInAsAdmin();
    open(CREATE);
    assertThat(name()).isFocused();
    page.keyboard().type("Borrador");

    Dialog[] asked = new Dialog[1];
    page.onceDialog(dialog -> {
      asked[0] = dialog;
      dialog.dismiss();
    });
    page.evaluate("() => { setTimeout(() => location.reload(), 0); }");
    page.waitForCondition(() -> asked[0] != null);
    assertThat(name()).hasValue("Borrador");

    page.onceDialog(Dialog::accept);
    page.reload();
    assertThat(name()).isFocused();
    assertThat(name()).hasValue("");
  }

  /** E-12: sin cuenta y desde un celular, registrarse termina en el formulario a la vista. */
  @Test
  void aNewAccountLandsOnTheFormOnAPhone() {
    newContext(
      new Browser.NewContextOptions().setViewportSize(320, 640).setIsMobile(true).setHasTouch(true)
    );
    open("/for-you");
    page.locator("main a:has-text('Crear plan')").tap();
    page.click("main a:has-text('Registrate acá')");
    page.fill("#firstName", "Tina");
    page.fill("#lastName", "Prueba");
    page.fill("#email", "tina.crea@test.com");
    page.fill("#password", "password123");
    page.fill("#confirmPassword", "password123");
    page.click("#btn-register");

    assertThat(page).hasURL(baseUrl() + CREATE);
    assertThat(name()).isInViewport();
    assertThat(page.locator("#plans-aside button:has-text('Siguiente')")).isInViewport();
    // Sin abrir el teclado de la pantalla táctil: el foco queda en el paso.
    assertThat(page.getByLabel("Datos del plan", new Page.GetByLabelOptions().setExact(true)))
      .isFocused();
  }

  /** E-13: un lugar en la URL se muestra al lado si entra; uno que no existe no molesta. */
  @Test
  void aPlaceInTheUrlNeverTakesTheFocusFromTheForm() {
    arrange().signInAsAdmin();
    open("/explore");
    String place = String.valueOf(
      page.evaluate(
        "name => fetch('/api/places').then(r => r.json())" +
        ".then(places => places.find(place => place.name === name).id)",
        PLACE
      )
    );
    Locator detail = page.locator("#place-details-aside");

    open(CREATE + "&place=" + place);
    assertThat(detail).containsText(PLACE);
    assertThat(name()).isFocused();

    open(CREATE + "&place=nada");
    awaitMarkers();
    assertThat(name()).isFocused();
    assertThat(detail).hasCount(0);
    assertThat(page.getByText("No encontramos ese lugar")).hasCount(0);

    page.setViewportSize(1024, 768);
    open(CREATE + "&place=" + place);
    awaitMarkers();
    assertThat(name()).isFocused();
    assertThat(detail).hasCount(0);
  }

  private String baseUrl() {
    return new WebPage(page).baseUrl();
  }

  private Locator name() {
    return page.locator("#plan-name");
  }

  private void awaitMarkers() {
    page.locator("#map .leaflet-marker-icon div[data-category]").first().waitFor();
  }
}
