package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.valhalla.e2e.views.PlansPage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * El borrador del creador de planes de {@code /explore}: lo cargado se ve, se guarda y no se pierde
 * sin preguntar.
 */
public class PlanWizardE2E extends E2eBase {

  private static final String NAME = "Borrador E2E";
  private static final String NOTE = "Reservar mesa";
  private static final int PHONE_W = 390;
  private static final int PHONE_H = 844;

  private PlansPage plans;

  @Test
  void E01_sinHoraDeInicioLasParadasSeVenYElPlanSeCreaConEllas() {
    openWizard();
    fillFirstStep("");
    plans.clickNextStep();
    // En orden inverso al catálogo: si el plan las reordenara solo, el test lo notaría.
    plans.addDraftPlace(1);
    plans.addDraftPlace(0);

    Locator stops = wizard().locator("li");
    assertThat(stops).hasCount(2);
    List<String> names = page.locator("#explore-app > aside article h3").allInnerTexts();
    assertThat(stops.nth(0)).containsText(names.get(1));
    assertThat(stops.nth(1)).containsText(names.get(0));
    assertThat(stops.nth(0)).containsText("Horario por definir");
    assertThat(stops.nth(1)).containsText("Horario por definir");
    assertThat(page.locator("#map .draft-marker")).hasCount(2);
    note().fill(NOTE);

    plans.clickNextStep();
    plans.clickCreate();
    plans.waitForDetailPath();

    Locator saved = page.locator("li.place-item");
    assertThat(saved).hasCount(2);
    assertThat(saved.nth(0)).containsText(names.get(1));
    assertThat(saved.nth(0)).containsText(NOTE);
    assertThat(saved.nth(0)).containsText("Horario por definir");
    assertThat(saved.nth(1)).containsText(names.get(0));
    assertThat(page.locator("#plan-summary")).containsText("Sin hora");
  }

  @Test
  void E02_unaHoraInvalidaSeMarcaEnSuPaso() {
    openWizard();
    // El campo va de cinco en cinco minutos: 10:03 no es un valor posible.
    fillFirstStep("10:03");
    plans.clickNextStep();

    assertThat(wizard()).containsText("Paso 1 de 3");
    assertThat(page.locator("#plan-start-time")).isFocused();
  }

  @Test
  void E03_borrarLaHoraConParadasCargadasLasConserva() {
    loadDraft();
    clickInWizard("Atrás");
    page.fill("#plan-start-time", "");
    plans.clickNextStep();

    assertThat(wizard().locator("li")).hasCount(2);
    assertThat(wizard().locator("li").first()).containsText("Horario por definir");
    assertThat(note()).hasValue(NOTE);
  }

  @Test
  void E04_escapeEnUnaNotaNoTocaElBorrador() {
    loadDraft();
    note().press("Escape");

    assertThat(discardDialog()).isHidden();
    assertDraftIsIntact();
    assertThat(note()).isFocused();
  }

  @Test
  void E05_cerrarConAlgoCargadoPreguntaYSeguirNoPierdeNada() {
    loadDraft();
    Locator close = page.getByLabel("Cerrar el formulario");

    close.click();
    assertThat(discardDialog()).isVisible();
    assertThat(discardDialog())
      .containsText("Vas a perder los datos que cargaste, 2 paradas y sus notas.");
    assertThat(keepButton()).isFocused();
    page.keyboard().press("Enter");
    assertThat(discardDialog()).isHidden();
    assertDraftIsIntact();
    assertThat(close).isFocused();

    // Escape, con el foco en el panel pero fuera de un campo, pregunta lo mismo; un segundo
    // Escape es "Seguir armando".
    Locator back = wizard().locator("button:has-text('Atrás')");
    back.focus();
    page.keyboard().press("Escape");
    assertThat(discardDialog()).isVisible();
    page.keyboard().press("Escape");
    assertThat(discardDialog()).isHidden();
    assertDraftIsIntact();
    assertThat(back).isFocused();

    back.click();
    clickInWizard("Cancelar");
    assertThat(discardDialog()).isVisible();
    keepButton().click();
    assertThat(page.locator("#plan-name")).hasValue(NAME);
  }

  @Test
  void E06_descartarCierraVaciaYDevuelveElFoco() {
    loadDraft();
    page.getByLabel("Cerrar el formulario").click();
    discardDialog().locator("button:text-is('Descartar')").click();

    assertThat(page.locator("#create-plan-title")).hasCount(0);
    assertThat(page.locator("#map .draft-marker")).hasCount(0);
    Locator create = page.locator("#plans-aside button:has-text('Crear plan')");
    assertThat(create).isFocused();

    create.click();
    assertThat(page.locator("#plan-name")).hasValue("");
    assertThat(page.locator("#plan-date")).hasValue("");
    assertThat(wizard().locator("li")).hasCount(0);
  }

  @Test
  void E07_sinNadaCargadoSeCierraSinPreguntar() {
    openWizard();
    page.getByLabel("Cerrar el formulario").click();
    assertThat(page.locator("#create-plan-title")).hasCount(0);

    // Se abre desde la ficha de un lugar: al cerrar, el foco vuelve a ese botón.
    page
      .locator("#explore-app > aside article button:has-text('Ver detalle')")
      .first()
      .press("Enter");
    Locator fromDetail = page.locator("#place-details-aside button:has-text('Crear un plan')");
    fromDetail.click();
    clickInWizard("Cancelar");
    assertThat(page.locator("#create-plan-title")).hasCount(0);
    assertThat(fromDetail).isFocused();

    fromDetail.click();
    wizard().locator("button:has-text('Siguiente')").press("Escape");
    assertThat(page.locator("#create-plan-title")).hasCount(0);
    assertThat(discardDialog()).isHidden();
  }

  @Test
  void E08_enCelularCambiarDePestanaYVerUnLugarConservanElBorrador() {
    newContext(
      new Browser.NewContextOptions()
        .setViewportSize(PHONE_W, PHONE_H)
        .setIsMobile(true)
        .setHasTouch(true)
    );
    arrange().signInAsAdmin();
    this.plans = new PlansPage(page);
    plans.navigateToExplore();
    openTab("tab-plans");
    page.locator("#plans-aside button:has-text('Crear plan')").tap();
    fillFirstStep("10:00");
    wizard().locator("button:has-text('Siguiente')").tap();
    openTab("tab-places");
    page.locator("#explore-app > aside article button[aria-label^='Agregar ']").first().tap();
    page.locator("#explore-app > aside article button:has-text('Ver detalle')").nth(1).tap();
    page.locator("#place-details-aside button[aria-label='Agregar al plan']").tap();
    page.getByLabel("Cerrar el detalle").tap();
    openTab("tab-plans");
    note().fill(NOTE);
    assertDraftIsIntact();

    page.getByLabel("Cerrar el formulario").tap();
    assertThat(discardDialog()).isVisible();
    keepButton().tap();
    assertDraftIsIntact();
  }

  @Test
  void E09_irseDeLaPaginaPreguntaSoloConAlgoCargado() {
    List<String> asked = new ArrayList<>();
    page.onDialog(dialog -> {
      asked.add(dialog.type());
      dialog.dismiss();
    });
    loadDraft();
    page.evaluate("() => { setTimeout(() => window.location.assign('/plans')); }");
    page.waitForCondition(() -> !asked.isEmpty());
    assertEquals(List.of("beforeunload"), asked);
    assertDraftIsIntact();

    // Crear el plan también sale de la página, y ahí no hay nada que perder.
    plans.clickNextStep();
    plans.clickCreate();
    plans.waitForDetailPath();
    assertEquals(1, asked.size(), "crear el plan no tiene que preguntar");
  }

  @Test
  void E10_elNombreEnBlancoYLaNotaLargaSeFrenanEnSuCampo() {
    openWizard();
    fillFirstStep("10:00");
    page.fill("#plan-name", "   ");
    plans.clickNextStep();
    assertThat(wizard()).containsText("Paso 1 de 3");
    assertThat(page.locator("#plan-name")).isFocused();

    page.fill("#plan-name", NAME);
    plans.clickNextStep();
    plans.addDraftPlace(0);
    assertThat(note()).hasAttribute("maxlength", "255");
  }

  @Test
  void E11_siElServidorRechazaElPlanElBorradorVuelveEntero() {
    loadDraft();
    wizard().getByLabel("Minutos de traslado a la parada siguiente").fill("25");
    String firstStop = wizard().locator("li").first().innerText();
    // Sin el tope del campo, la nota llega al servidor más larga de lo que se puede guardar.
    note().evaluate("field => field.removeAttribute('maxlength')");
    note().fill("n".repeat(300));
    plans.clickNextStep();
    page.check("#plan-public");
    page.selectOption("#permission-inviteInternal", "PARTICIPANTS");
    plans.clickCreate();

    // Con v-cloak la página todavía es la plantilla sin montar.
    assertThat(page.locator("#explore-app:not([v-cloak]) #plans-aside [role='alert']"))
      .containsText("hasta 255 caracteres");
    assertThat(wizard()).containsText("Paso 2 de 3");
    assertThat(note()).isFocused();
    assertThat(note()).hasValue("n".repeat(300));
    assertThat(wizard().locator("li")).hasCount(2);
    assertThat(wizard().locator("li").first())
      .containsText(firstStop.lines().skip(1).findFirst().orElseThrow());
    assertThat(wizard().getByLabel("Minutos de traslado a la parada siguiente")).hasValue("25");

    // Lo restaurado cuenta como borrador: cerrar pregunta antes.
    page.getByLabel("Cerrar el formulario").click();
    assertThat(discardDialog()).isVisible();
    keepButton().click();

    note().fill(NOTE);
    assertDraftIsIntact();
    plans.clickNextStep();
    assertThat(page.locator("#plan-public")).isChecked();
    assertThat(page.locator("#permission-inviteInternal")).hasValue("PARTICIPANTS");
    plans.clickCreate();
    plans.waitForDetailPath();
    assertThat(page.locator("li.place-item")).hasCount(2);
    assertThat(page.locator("li.place-item").first()).containsText(NOTE);
  }

  private void openWizard() {
    arrange().signInAsAdmin();
    this.plans = new PlansPage(page);
    plans.navigateToCreatePlanModal();
  }

  private void fillFirstStep(String startTime) {
    plans.typeName(NAME);
    plans.typeEventDate(isoDateIn(30));
    plans.typeStartTime(startTime);
  }

  /** Un borrador en el paso 2: datos, dos paradas y una nota en la primera. */
  private void loadDraft() {
    openWizard();
    fillFirstStep("10:00");
    plans.clickNextStep();
    plans.addDraftPlace(0);
    plans.addDraftPlace(1);
    note().fill(NOTE);
  }

  private void assertDraftIsIntact() {
    assertThat(wizard()).containsText("Paso 2 de 3");
    assertThat(wizard().locator("li")).hasCount(2);
    assertThat(note()).hasValue(NOTE);
    assertThat(page.locator("#plan-name")).hasValue(NAME);
  }

  private Locator wizard() {
    return page.locator("#plans-aside");
  }

  private Locator note() {
    return wizard().locator("input[aria-label='Nota']").first();
  }

  private Locator discardDialog() {
    return page.locator("#discard-draft-dialog");
  }

  private Locator keepButton() {
    return discardDialog().locator("button:has-text('Seguir armando')");
  }

  private void clickInWizard(String text) {
    wizard().locator("button:has-text('" + text + "')").click();
  }

  private void openTab(String id) {
    page.locator(".explore-tabs label[for='" + id + "']").tap();
  }
}
