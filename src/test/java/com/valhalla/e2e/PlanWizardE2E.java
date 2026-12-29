package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.options.AriaRole;
import com.valhalla.e2e.views.PlansPage;
import com.valhalla.e2e.views.WebPage;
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

  /** Lo que la vista toma por un doble toque (DOUBLE_TAP_MS), con margen. */
  private static final int PAST_DOUBLE_TAP = 800;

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
    openWizardOnPhone();
    fillFirstStep("10:00");
    wizard().locator("button:has-text('Siguiente')").tap();
    openTab("tab-places");
    page.locator("#explore-app > aside article button[aria-label^='Agregar ']").first().tap();
    page.locator("#explore-app > aside article button:has-text('Ver detalle')").nth(1).tap();
    page.locator("#place-details-aside button:has-text('Agregar al plan')").tap();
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
  void E09_irseDeLaPaginaNoPreguntaPorqueElBorradorEspera() {
    List<String> asked = new ArrayList<>();
    page.onDialog(dialog -> {
      asked.add(dialog.type());
      dialog.accept();
    });
    loadDraft();
    page.navigate(new WebPage(page).baseUrl() + "/plans");
    page.goBack();
    assertThat(wizard()).containsText("Recuperamos el plan que estabas armando.");
    assertDraftIsIntact();

    plans.clickNextStep();
    plans.clickCreate();
    plans.waitForDetailPath();
    assertEquals(List.of(), asked);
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
    wizard().getByLabel("Traslado a la siguiente (min)").fill("25");
    String firstStop = wizard().locator("li").first().innerText();
    // Sin el tope del campo, la nota llega al servidor más larga de lo que se puede guardar.
    note().evaluate("field => field.removeAttribute('maxlength')");
    note().fill("n".repeat(300));
    plans.clickNextStep();
    page.check("#plan-public");
    advanced().click();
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
    assertThat(wizard().getByLabel("Traslado a la siguiente (min)")).hasValue("25");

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

  @Test
  void E12_agregarUnLugarSeVeYSeAnunciaDesdeElPrimerPaso() {
    openWizard();
    assertThat(page.locator("#draft-count")).hasCount(0);
    Locator first = addButton(0);
    assertThat(first).hasAttribute("aria-label", "Agregar " + placeName(0) + " al plan");

    first.click();
    assertThat(wizard()).containsText("Paso 1 de 3");
    assertThat(page.locator("#draft-count")).hasText("1 parada");
    assertThat(first).hasText("1");
    assertThat(first)
      .hasAttribute("aria-label", "Agregar " + placeName(0) + " otra vez: ya está en la parada 1");
    assertThat(first).isFocused();
    assertThat(draftStatus()).hasText(placeName(0) + " se agregó al plan: es la parada 1.");

    addButton(1).press("Enter");
    assertThat(page.locator("#draft-count")).hasText("2 paradas");
    assertThat(addButton(1)).hasText("2");
    assertThat(addButton(1)).isFocused();
    assertThat(draftStatus()).hasText(placeName(1) + " se agregó al plan: es la parada 2.");

    // Quitar la primera renumera la otra y le devuelve el "+" a la tarjeta.
    fillFirstStep("10:00");
    plans.clickNextStep();
    wizard().getByLabel("Quitar " + placeName(0)).click();
    assertThat(page.locator("#draft-count")).hasText("1 parada");
    assertThat(first).hasText("");
    assertThat(addButton(1)).hasText("1");
    assertThat(draftStatus()).hasText("");
  }

  @Test
  void E13_enCelularLoAgregadoSeVeSinSalirDeLugares() {
    openWizardOnPhone();
    openTab("tab-places");
    addButton(0).tap();
    addButton(1).tap();

    assertThat(wizard()).isHidden();
    assertThat(page.getByLabel("Planes 2 paradas")).hasCount(1);
    assertThat(page.locator(".explore-tabs label[for='tab-plans'] .badge-app")).isVisible();
    assertThat(addButton(1)).hasText("2");
    // El panel del wizard está oculto: el anuncio tiene que salir de una región que no lo esté.
    assertThat(draftStatus()).containsText("es la parada 2");
    assertEquals(
      "visible",
      draftStatus().evaluate("region => getComputedStyle(region).visibility")
    );
  }

  @Test
  void E14_elMismoLugarOtraVezSeConfirmaYUnDobleToqueNoLoDuplica() {
    openWizard();
    addButton(0).dblclick();
    page.waitForTimeout(PAST_DOUBLE_TAP);
    assertThat(repeatDialog()).isHidden();
    assertThat(page.locator("#draft-count")).hasText("1 parada");

    addButton(0).click();
    assertThat(repeatDialog()).containsText(placeName(0) + " ya está en la parada 1.");
    assertThat(repeatDialog().locator("button:has-text('Dejarlo como está')")).isFocused();
    // El segundo toque de un doble toque puede caer sobre la confirmación recién abierta.
    repeatButton().click();
    assertThat(repeatDialog()).isVisible();
    page.keyboard().press("Escape");
    assertThat(repeatDialog()).isHidden();
    assertThat(addButton(0)).isFocused();
    assertThat(page.locator("#draft-count")).hasText("1 parada");

    page.waitForTimeout(PAST_DOUBLE_TAP);
    addButton(0).click();
    page.waitForTimeout(PAST_DOUBLE_TAP);
    repeatButton().click();
    assertThat(repeatDialog()).isHidden();
    assertThat(page.locator("#draft-count")).hasText("2 paradas");
    assertThat(addButton(0)).hasText("1, 2");
    assertThat(addButton(0)).isFocused();

    // La ficha del lugar dice lo mismo y pregunta igual.
    placeCard(0).locator("button:has-text('Ver detalle')").press("Enter");
    Locator detail = page.locator("#place-details-aside");
    assertThat(detail).containsText("Ya está en las paradas 1 y 2 del plan que estás creando.");
    Locator again = detail.locator("button:has-text('Agregar otra vez')");
    again.click();
    assertThat(repeatDialog()).isVisible();
    page.keyboard().press("Escape");
    assertThat(again).isFocused();
    assertThat(page.locator("#draft-count")).hasText("2 paradas");
  }

  @Test
  void E15_elPanelQueTapaElDetalleQuedaFueraDelTeclado() {
    openWizard();
    addButton(0).click();
    page.setViewportSize(1024, 768);
    assertInert(false);
    placeCard(1).locator("button:has-text('Ver detalle')").press("Enter");
    assertThat(page.locator("#place-details-aside")).isVisible();
    assertInert(true);
    for (int presses = 0; presses < 25; presses++) {
      page.keyboard().press("Tab");
      assertEquals(
        false,
        page.evaluate("() => !!document.activeElement.closest('#plans-aside')"),
        "el foco no entra en el panel tapado"
      );
    }

    // Escape cierra lo que está arriba, aunque el foco no esté en ningún control.
    page.evaluate("() => document.activeElement.blur()");
    page.keyboard().press("Escape");
    assertThat(page.locator("#place-details-aside")).hasCount(0);
    assertThat(discardDialog()).isHidden();
    assertInert(false);

    // Con los dos a la vista, achicar la ventana tapa el panel y se lleva el foco de ahí.
    page.setViewportSize(1280, 800);
    placeCard(1).locator("button:has-text('Ver detalle')").press("Enter");
    assertInert(false);
    page.locator("#plan-name").focus();
    page.setViewportSize(1279, 800);
    assertInert(true);
    assertThat(page.locator("#place-details-aside h2")).isFocused();
    page.setViewportSize(PHONE_W, PHONE_H);
    assertInert(false);
    page.setViewportSize(1280, 800);
    assertInert(false);
  }

  @Test
  void E16_abrirElFormularioDesdeElDetalleNoLoDejaBloqueado() {
    arrange().signInAsAdmin();
    this.plans = new PlansPage(page);
    page.setViewportSize(1024, 768);
    plans.navigateToExplore();
    placeCard(0).locator("button:has-text('Ver detalle')").press("Enter");
    assertInert(true);
    page.locator("#place-details-aside button:has-text('Crear un plan')").click();
    assertThat(page.locator("#plan-name")).isFocused();
    assertInert(false);
  }

  @Test
  void E17_losPermisosAvanzadosArrancanCerradosYSeAbrenSiHayAlgoQueCorregir() {
    loadDraft();
    plans.clickNextStep();
    Locator visibility = wizard().getByRole(AriaRole.SWITCH);
    assertThat(visibility).not().isChecked();
    assertThat(wizard().locator(".visibility-state--private")).isVisible();
    visibility.check();
    assertThat(wizard().locator(".visibility-state--public")).isVisible();
    assertThat(wizard().locator(".visibility-state--private")).isHidden();

    Locator invite = wizard().getByLabel("Quién puede invitar dentro de la app");
    assertThat(invite).isHidden();
    advanced().press("Enter");
    assertThat(invite).isVisible();
    assertThat(invite).hasValue("EDITORS");
    // Un valor que el servidor no conoce, con el bloque cerrado otra vez.
    invite.evaluate("field => { field.add(new Option('Otro', 'OTRO')); field.value = 'OTRO'; }");
    advanced().press("Enter");
    assertThat(invite).isHidden();
    plans.clickCreate();

    assertThat(page.locator("#explore-app:not([v-cloak]) #plans-aside [role='alert']"))
      .containsText("formato inválido. Lo que cargaste");
    assertThat(wizard()).containsText("Paso 3 de 3");
    assertThat(invite).isVisible();
    assertThat(invite).isFocused();
    assertThat(visibility).isChecked();
    invite.selectOption("OWNER");
    plans.clickCreate();
    plans.waitForDetailPath();
    plans.openPlanConfig();
    assertThat(page.locator("#permission-inviteInternal")).hasValue("OWNER");
    assertThat(page.locator("#permission-inviteByEmail")).hasValue("OWNER");
  }

  @Test
  void E18_mientrasSeCreaNoSeTocaNiSeMandaOtraVez() {
    loadDraft();
    plans.clickNextStep();
    List<Route> sent = new ArrayList<>();
    page.route("**/api/plans", route -> sent.add(route));
    plans.clickCreate();
    page.waitForCondition(() -> sent.size() == 1);

    assertThat(wizard().locator("button[type='submit']")).hasText("Creando…");
    assertThat(wizard().locator("button[type='submit']")).isDisabled();
    assertThat(page.getByLabel("Cerrar el formulario")).isDisabled();
    // Enter en un campo envía el formulario aunque el botón esté apagado.
    page.evaluate("() => document.querySelector('#plan-name').form.requestSubmit()");
    page.locator("#create-plan-title").press("Escape");
    addButton(2).click();
    assertThat(discardDialog()).isHidden();
    assertThat(page.locator("#draft-count")).hasText("2 paradas");
    assertEquals(1, sent.size());

    sent.get(0).resume();
    plans.waitForDetailPath();
    assertThat(page.locator("li.place-item")).hasCount(2);
  }

  @Test
  void E19_enCelularSeAgreganVariosLugaresYSeVuelveAlPlan() {
    openWizardOnPhone();
    fillFirstStep("10:00");
    wizard().locator("button:has-text('Siguiente')").tap();
    Locator addPlaces = wizard().locator("button:has-text('Agregar lugares')");
    addPlaces.tap();
    assertThat(wizard()).isHidden();
    assertThat(page.locator("#explore-app > aside h2")).isFocused();
    Locator back = page.locator("button:has-text('Volver al plan')");
    assertThat(back).hasText("Volver al plan");

    addButton(0).tap();
    addButton(1).tap();
    addButton(5).tap();
    assertThat(back).hasText("Volver al plan (3 paradas)");
    assertThat(back).isInViewport();
    assertThat(draftStatus()).containsText("es la parada 3");
    back.tap();

    assertThat(wizard()).containsText("Paso 2 de 3");
    assertThat(wizard().locator("li")).hasCount(3);
    assertThat(wizard().getByLabel("Lugares", new Locator.GetByLabelOptions().setExact(true)))
      .isFocused();
    // Con paradas cargadas el botón sigue ahí, para sumar más.
    assertThat(addPlaces).isVisible();
    page.setViewportSize(1280, 800);
    assertThat(addPlaces).isHidden();
    assertThat(back).isHidden();
  }

  @Test
  void E20_enCelularElPrimerPasoSeVeEnteroOAvisaQueSigue() {
    openWizardOnPhone();
    Locator more = wizard().locator(".step-more");
    assertThat(page.locator("#plan-transport"))
      .isInViewport(new LocatorAssertions.IsInViewportOptions().setRatio(1));
    assertThat(more).isHidden();

    page.setViewportSize(320, 640);
    assertThat(more).isVisible();
    Locator next = wizard().locator("button:has-text('Siguiente')");
    assertThat(next).isInViewport(new LocatorAssertions.IsInViewportOptions().setRatio(1));
    page.locator("#plan-transport").focus();
    assertThat(page.locator("#plan-transport")).isInViewport();
    assertThat(more).isHidden();
  }

  /** Sin sesión: el mapa lo mira cualquiera, y en celular la lista que dice lo mismo está cerrada. */
  @Test
  void E21_enCelularElMapaDiceSiCargaSiFallaOSiNoHayNada() {
    newContext(new Browser.NewContextOptions().setViewportSize(PHONE_W, PHONE_H).setHasTouch(true));
    List<String> asked = new ArrayList<>();
    page.onRequest(request -> {
      if (request.url().contains("/api/")) asked.add(request.url().replaceAll(".*/api/", ""));
    });
    List<Route> waiting = new ArrayList<>();
    page.route("**/api/places", route -> waiting.add(route));
    open("/explore");
    Locator notice = page.locator("#map-notice");
    assertThat(notice).hasText("Cargando lugares…");
    assertThat(notice).isVisible();
    page.waitForCondition(() -> asked.size() == 3);
    assertEquals("places", asked.get(0), "los lugares no esperan a otra respuesta");
    openTab("tab-places");
    assertThat(notice).isHidden();
    openTab("tab-plans");
    waiting.get(0).resume();
    assertThat(notice).hasCount(0);

    openTab("tab-places");
    page.getByLabel("Buscar lugares").fill("zzz");
    page.locator("#explore-app > aside label[title='Cerrar el panel']").first().tap();
    assertThat(notice).hasText("Ningún lugar coincide con los filtros.");
    assertThat(notice).isVisible();

    page.unroute("**/api/places");
    page.route("**/api/places", Route::abort);
    page.reload();
    page.locator(".explore-error").getByLabel("Cerrar aviso").click();
    assertThat(notice).hasText("No se pudieron cargar los lugares. Recargá la página.");
    page.setViewportSize(1280, 800);
    assertThat(notice).isHidden();
  }

  /** Cada control repetido dice de qué parada es, con el nombre tal cual lo escribieron. */
  @Test
  void E22_losControlesDeCadaParadaLaNombran() {
    String written = "<b>MALBA</b> {{ 7 * 7 }}";
    page.route(
      "**/api/places",
      route ->
        route.fulfill(
          new Route.FulfillOptions()
            .setContentType("application/json")
            .setBody(
              route
                .fetch()
                .text()
                .replaceFirst("\"name\":\"[^\"]*\"", "\"name\":\"" + written + "\"")
            )
        )
    );
    openWizard();
    fillFirstStep("10:00");
    plans.clickNextStep();
    page.locator("[data-place-name='" + written + "']").click();
    Locator another = page.locator("[data-place-name]:not([data-place-name='" + written + "'])");
    String other = another.first().getAttribute("data-place-name");
    another.first().click();
    assertThat(wizard().locator("li")).hasCount(2);

    for (int index = 0; index < 2; index++) {
      Locator stop = wizard().locator("li").nth(index);
      String place = index == 0 ? written : other;
      assertThat(stop.locator("button").nth(0)).hasAccessibleName("Quitar " + place);
      assertThat(stop.locator("button").nth(1)).hasAccessibleName("Subir " + place);
      assertThat(stop.locator("button").nth(2)).hasAccessibleName("Bajar " + place);
      assertThat(stop.locator("input[type='text']")).hasAccessibleName("Nota de " + place);
    }
    Locator leg = wizard().locator("li").first();
    assertThat(leg.locator("select"))
      .hasAccessibleName("Cómo van de " + written + " a la próxima parada");
    assertThat(leg.locator("input[type='number']"))
      .hasAccessibleName("Traslado a la siguiente (min) desde " + written);
  }

  private void openWizardOnPhone() {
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

  private Locator placeCard(int index) {
    return page.locator("#explore-app > aside article").nth(index);
  }

  private Locator addButton(int index) {
    return placeCard(index).locator("[data-add-to-plan]");
  }

  private String placeName(int index) {
    return placeCard(index).locator("h3").innerText();
  }

  private Locator draftStatus() {
    return page.locator("#draft-status");
  }

  private Locator repeatDialog() {
    return page.locator("#repeat-place-dialog");
  }

  private Locator repeatButton() {
    return repeatDialog().locator("button:has-text('Agregar otra vez')");
  }

  private Locator advanced() {
    return wizard().locator("summary:has-text('Permisos avanzados')");
  }

  private void assertInert(boolean inert) {
    assertThat(wizard()).hasJSProperty("inert", inert);
  }

  private Locator note() {
    return wizard().locator("input[aria-label^='Nota de ']").first();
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
