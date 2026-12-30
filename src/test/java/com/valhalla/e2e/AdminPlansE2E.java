package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.valhalla.e2e.views.PlansPage;
import com.valhalla.e2e.views.WebPage;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * El admin crea un plan desde el alta de tres pasos, lo ve en el
 * listado, revisa el detalle de solo lectura, lo edita por partes y lo desactiva y borra desde la
 * lista.
 *
 * <p>El alta exige al menos una parada: el flujo agrega un lugar desde el picker de mapa, igual
 * que lo haria el admin.
 */
public class AdminPlansE2E extends E2eBase {

  private static final Pattern DETAIL_URL = Pattern.compile(".*/admin/plans/[0-9a-f-]{36}$");

  @Test
  void E01_adminCreatesAPlanFromTheThreeStepWizardAndSeesItInTheList() {
    arrange().signInAsAdmin();
    String name = "Plan admin E2E uno";

    createPlanFromWizard(name);

    // Al crear, el alta redirige al detalle del plan nuevo.
    page.waitForURL(DETAIL_URL);
    assertTrue(page.locator("main").textContent().contains(name));

    // El detalle no tiene formularios; la edicion vive en /edit.
    assertEquals(0, page.locator("main form").count(), "the detail page must not post anything");
    assertEquals(
      1,
      page.locator("main a[href$='/edit']").count(),
      "a single link must lead to the edit page"
    );

    page.navigate(url("/admin/plans"));
    assertTrue(rowFor(name).count() == 1, "the new plan must be listed");
  }

  @Test
  void E03_adminDeactivatesAndDeletesAPlanFromTheList() {
    String name = "Plan admin E2E borrar";
    String reason = "Usa fotos que no son tuyas";
    arrange().registerUser("Grace", "Dueña", "grace.duena@unlam.edu.ar");
    String planId = arrange().createPlan(PlanDraft.named(name));
    Page owner = page;

    newContext();
    arrange().signInAsAdmin();
    page.navigate(url("/admin/plans"));
    toggleActiveFor(name);
    page.waitForFunction("() => document.activeElement.id === 'confirm-dialog-reason'");
    page.keyboard().type(reason);
    new WebPage(page).acceptConfirmation();
    page.getByText("Plan desactivado.").waitFor();
    assertEquals(url("/admin/plans"), page.url());

    // El dueño se entera, lee por qué y no tiene un link para compartir.
    for (String path : List.of("/notifications", "/plans", "/plans/" + planId)) {
      owner.navigate(url(path));
      assertTrue(owner.locator("main").textContent().contains("Motivo: " + reason), path);
      assertEquals(0, owner.locator("[data-share-url]").count(), path);
    }

    deleteFor(name);
    page.getByText("Plan eliminado.").waitFor();
    assertEquals(0, rowFor(name).count(), "the deleted plan must be gone from the list");
  }

  /** Guardar una parte del plan conserva lo escrito en las demas y dice cuales faltan. */
  @Test
  void E04_savingOnePartOfThePlanKeepsTheUnsavedEditsOfTheOthers() {
    openEditOfANewPlan("Plan admin E2E partes");
    String secondStop = page.locator("form[id^='stop-']").nth(1).getAttribute("data-draft");
    assertEquals(0, unsavedBadges(), "an untouched page has nothing to save");

    page.fill("#name", "Plan con otro nombre");
    durationOfStop(2).fill("77");
    durationOfStop(1).fill("55");
    assertEquals(3, unsavedBadges(), "every edited form is marked");

    submitAndWaitFor(saveStop(1), "Parada actualizada.");
    assertEquals("55", durationOfStop(1).inputValue());
    assertEquals("Plan con otro nombre", page.inputValue("#name"));
    assertEquals("77", durationOfStop(2).inputValue());
    assertEquals(List.of("Datos del plan", secondStop), unsavedForms());

    // Reordenar tambien recarga: la edicion sigue a su parada, que ahora es la primera.
    submitAndWaitFor(page.locator("form[action*='move-up'] button").nth(1), "Orden actualizado.");
    assertEquals("77", durationOfStop(1).inputValue());
    assertEquals("Plan con otro nombre", page.inputValue("#name"));

    // Los puntos del mapa se despegan de el por su borde blanco, tambien con el tema oscuro.
    assertEquals(
      "rgb(255, 255, 255)",
      page
        .locator("#plan-places-map path.leaflet-interactive")
        .first()
        .evaluate("dot => getComputedStyle(dot).stroke")
    );

    // El alta de un lugar sale desde el mapa, no desde un boton del form.
    page.locator("ul[aria-label='Lugares de la zona visible'] button").first().click();
    submitAndWaitFor(page.locator("#plan-places-add"), "Lugar agregado al plan.");
    assertEquals(4, page.locator("form[id^='stop-']").count());
    assertEquals("Plan con otro nombre", page.inputValue("#name"));
    assertEquals("77", durationOfStop(1).inputValue());

    submitAndWaitFor(page.locator("#plan-data button[type=submit]"), "Plan actualizado.");
    assertEquals("Plan con otro nombre", page.inputValue("#name"));
    assertEquals(1, unsavedForms().size(), "only the stop is still pending");

    submitAndWaitFor(saveStop(1), "Parada actualizada.");
    assertEquals("77", durationOfStop(1).inputValue());
    assertEquals(0, unsavedBadges());
    assertFalse(page.locator("#plan-edit-unsaved").isVisible());
  }

  /** Salir avisa si hay algo sin guardar, tambien despues de un rechazo, y solo entonces. */
  @Test
  void E05_leavingTheEditPageAsksOnlyWhenSomethingIsUnsaved() {
    String path = openEditOfANewPlan("Plan admin E2E salida");
    List<String> questions = new ArrayList<>();
    page.onDialog(dialog -> {
      questions.add(dialog.type());
      dialog.accept();
    });

    page.fill("#name", "Otro nombre");
    page.fill("#name", "Plan admin E2E salida");
    leaveForTheList();
    assertEquals(List.of(), questions, "a change that was undone is not a change");

    open(path);
    durationOfStop(2).fill("77");
    leaveForTheList();
    assertEquals(List.of("beforeunload"), questions);

    // Un nombre de espacios pasa el required del navegador y lo rechaza el servidor.
    open(path);
    page.fill("#name", "   ");
    page.fill("#description", "Texto que todavía no se guardó");
    page.locator("#plan-data button[type=submit]").click();
    // La marca la muestra el script que conserva lo escrito: enviar otro form antes lo perdería.
    assertThat(page.locator("#plan-data [data-draft-badge]")).isVisible();
    assertEquals("Texto que todavía no se guardó", page.inputValue("#description"));
    submitAndWaitFor(saveStop(1), "Parada actualizada.");
    assertEquals("Texto que todavía no se guardó", page.inputValue("#description"));
    assertEquals(List.of("Datos del plan"), unsavedForms());
    assertEquals(1, questions.size(), "saving one part never asks");
  }

  /** Un correo rechazado vuelve escrito, con el motivo al lado y el foco puesto. */
  @Test
  void E06_aRejectedInvitationReturnsToItsField() {
    openEditOfANewPlan("Plan admin E2E invitar");
    page.fill("#invite-email", "nadie.e2e@unlam.edu.ar");
    page.selectOption("#invite-role", "editor");
    page.click("#plan-invite button");

    page.locator("#invite-error").waitFor();
    awaitStyles();
    page.waitForFunction("() => document.activeElement.id === 'invite-email'");
    assertEquals("nadie.e2e@unlam.edu.ar", page.inputValue("#invite-email"));
    assertEquals("editor", page.inputValue("#invite-role"));
    assertThat(page.locator("#plan-invite [data-draft-badge]")).isVisible();
  }

  /** El picker distingue "ya lo agregaste" de "no hay", y cada campo de la parada tiene rotulo. */
  @Test
  void E07_theWizardNamesEveryStopFieldAndSaysWhenEveryMatchIsAdded() {
    arrange().signInAsAdmin();
    open("/admin/plans/new");
    page.fill("#name", "Plan admin E2E rotulos");
    page.fill("#eventDate", isoDateIn(30));
    page.click("#plan-next");
    Locator matches = page.locator("ul[aria-label='Lugares de la zona visible'] button");
    matches.first().waitFor();
    // Un lugar del seeder con un nombre que no repite ningun otro.
    page.fill("#plan-places-picker input[type=search]", "Don Julio");
    page.waitForCondition(() -> matches.count() == 1);
    matches.first().click();
    page.click("#plan-places-add");

    page.getByText("Ya agregaste los lugares que coinciden.").waitFor();
    assertTrue(page.getByLabel("Traslado a la siguiente").first().isVisible());
    assertTrue(page.getByLabel("Minutos de traslado").first().isVisible());
    assertEquals("255", page.getByLabel("Nota (opcional)").first().getAttribute("maxlength"));

    // Con otra parada, cada botón y cada campo siguen diciendo de cuál son.
    page.fill("#plan-places-picker input[type=search]", "");
    matches.first().waitFor();
    String another = matches.first().locator("span").first().innerText();
    matches.first().click();
    page.click("#plan-places-add");
    for (String stop : List.of("Parrilla Don Julio", another)) {
      for (String name : List.of(
        "Subir ",
        "Bajar ",
        "Quitar ",
        "Nota (opcional) de ",
        "Traslado a la siguiente desde ",
        "Minutos de traslado desde "
      )) {
        page
          .locator("#plan-draft-list")
          .getByLabel(name + stop, new Locator.GetByLabelOptions().setExact(true))
          .waitFor();
      }
    }
  }

  /** La busqueda llega hasta la edicion y vuelve de ella. */
  @Test
  void E08_theSearchSurvivesTheDetailTheEditAndTheRowActions() {
    arrange().signInAsAdmin();
    String name = "Plan admin E2E búsqueda";
    arrange().createPlan(PlanDraft.named(name).withStops(2));
    arrange().createPlan(PlanDraft.named("Plan admin E2E ajeno"));
    open("/admin/plans");
    page.fill("input[name=q]", "e2e busqueda");
    page.keyboard().press("Enter");
    page.waitForURL("**/admin/plans?q=*");
    assertEquals(1, page.locator("tbody tr").count());

    page.click("tbody a.link");
    page.click("main a:has-text('Editar')");
    submitAndWaitFor(saveStop(1), "Parada actualizada.");
    page.locator("#plan-data a:has-text('Volver al listado')").click();
    page.waitForURL("**/admin/plans?q=e2e+busqueda");

    toggleActiveFor(name);
    new WebPage(page).acceptConfirmation();
    page.locator(".planit-toast").waitFor();
    assertEquals(url("/admin/plans?q=e2e+busqueda"), page.url());
    assertEquals(1, page.locator("tbody tr").count());
  }

  /** Quitar pregunta primero, y no se lleva lo escrito en el resto de la página. */
  @Test
  void E09_removingAStopOrAPersonAsksFirstAndKeepsTheUnsavedEdits() {
    String path = openEditOfANewPlan("Plan admin E2E quitar");
    joinWithANewAccount(path, "Grace", "Visitante", "grace.visitante@unlam.edu.ar");
    open(path);
    awaitStyles();
    List<String> questions = new ArrayList<>();
    page.onDialog(dialog -> {
      questions.add(dialog.type());
      dialog.accept();
    });
    Locator question = page.locator("#confirm-dialog");
    String place = page
      .locator("form[id^='stop-']")
      .nth(1)
      .getAttribute("data-draft")
      .replace(" (parada 2)", "");

    page.fill("#name", "Nombre sin guardar");
    durationOfStop(1).fill("55");
    removeStop(2).click();
    assertTrue(
      question.innerText().contains("¿Quitar " + place + " del plan?"),
      question.innerText()
    );
    assertTrue(question.innerText().contains("Se borra la parada 2"), question.innerText());
    page.keyboard().press("Escape");
    question.waitFor(hidden());
    assertEquals(true, removeStop(2).evaluate("button => button === document.activeElement"));
    assertEquals(3, page.locator("form[id^='stop-']").count());
    assertEquals("Nombre sin guardar", page.inputValue("#name"));

    removeStop(2).click();
    submitAndWaitFor(page.locator("#confirm-dialog-accept"), "Lugar quitado del plan.");
    assertEquals(2, page.locator("form[id^='stop-']").count());
    assertEquals("Nombre sin guardar", page.inputValue("#name"));
    assertEquals("55", durationOfStop(1).inputValue());

    page.locator("form[action$='/participants/remove'] button").click();
    assertTrue(question.innerText().contains("¿Quitar a Grace Visitante del plan?"));
    assertTrue(question.innerText().contains("grace.visitante@unlam.edu.ar"));
    submitAndWaitFor(page.locator("#confirm-dialog-accept"), "Se quitó a la persona del plan.");
    assertEquals(0, page.locator("form[action$='/participants/remove']").count());
    assertEquals("Nombre sin guardar", page.inputValue("#name"));
    assertEquals(List.of(), questions, "removing never asks about leaving the page");

    // Cancelar no cuenta como guardar: lo escrito se sigue avisando al salir.
    removeStop(1).click();
    page.locator("#confirm-dialog-cancel").click();
    leaveForTheList();
    assertEquals(List.of("beforeunload"), questions);
  }

  /** La última parada no pide el traslado, y lo que tenía guardado vuelve si deja de serlo. */
  @Test
  void E10_theLastStopHidesItsTravelWithoutLosingIt() {
    openEditOfANewPlan("Plan admin E2E traslado");
    assertEquals(List.of(true, true, false), travelShownByStop());

    travelOfStop(2).fill("15");
    page.locator("form[id^='stop-'] [name=transportModeToNext]").nth(1).selectOption("BIKE");
    submitAndWaitFor(saveStop(2), "Parada actualizada.");
    submitAndWaitFor(moveUp(3), "Orden actualizado.");
    assertEquals(List.of(true, true, false), travelShownByStop());

    durationOfStop(3).fill("45");
    submitAndWaitFor(saveStop(3), "Parada actualizada.");
    submitAndWaitFor(moveUp(3), "Orden actualizado.");
    assertEquals("45", durationOfStop(2).inputValue());
    assertEquals("15", travelOfStop(2).inputValue());
    assertEquals(
      "BIKE",
      page.locator("form[id^='stop-'] [name=transportModeToNext]").nth(1).inputValue()
    );

    // Un traslado sin guardar se ve aunque la parada pase a ser la última: el aviso lleva a él.
    travelOfStop(2).fill("20");
    submitAndWaitFor(moveUp(3), "Orden actualizado.");
    assertTrue(travelOfStop(3).isVisible());
    assertEquals("20", travelOfStop(3).inputValue());
    submitAndWaitFor(saveStop(3), "Parada actualizada.");

    while (page.locator("form[id^='stop-']").count() > 1) {
      removeStop(1).click();
      submitAndWaitFor(page.locator("#confirm-dialog-accept"), "Lugar quitado del plan.");
    }
    assertEquals(List.of(false), travelShownByStop(), "the only stop is the last one");
  }

  /** Con "Activo" tildado el motivo no viaja, así que tampoco cuenta como sin guardar. */
  @Test
  void E11_aReasonThatWillNotBeSentIsNotUnsaved() {
    String path = openEditOfANewPlan("Plan admin E2E motivo");
    List<String> questions = new ArrayList<>();
    page.onDialog(dialog -> {
      questions.add(dialog.type());
      dialog.accept();
    });

    page.uncheck("#active");
    page.fill("#deactivationReason", "Usa fotos que no son suyas");
    submitAndWaitFor(saveStop(1), "Parada actualizada.");
    assertEquals("Usa fotos que no son suyas", page.inputValue("#deactivationReason"));
    assertEquals(List.of("Datos del plan"), unsavedForms());

    page.check("#active");
    assertEquals(0, unsavedBadges());
    assertFalse(page.locator("#plan-edit-unsaved").isVisible());
    page.uncheck("#active");
    assertEquals("Usa fotos que no son suyas", page.inputValue("#deactivationReason"));
    assertEquals(1, unsavedBadges());

    page.check("#active");
    submitAndWaitFor(saveStop(2), "Parada actualizada.");
    assertEquals(0, unsavedBadges(), "nothing was kept for the reload");
    page.uncheck("#active");
    page.fill("#deactivationReason", "Otro motivo");
    page.check("#active");
    leaveForTheList();
    assertEquals(List.of(), questions);
  }

  /** Cambiar de paso lleva el foco a la línea del paso nuevo; la carga inicial no lo mueve. */
  @Test
  void E12_changingStepMovesFocusToTheNewStepLabel() {
    arrange().signInAsAdmin();
    open("/admin/plans/new");
    awaitStyles();

    assertEquals("BODY", activeElementTag(), "the first paint must not move focus");
    assertEquals(
      0.0,
      ((Number) page.evaluate("() => window.scrollY")).doubleValue(),
      "the first paint must not scroll"
    );
    assertFalse(
      (Boolean) page
        .locator("#plan-step-label")
        .evaluate("el => el.parentElement.hasAttribute('aria-live')"),
      "focus already announces the step, so the label does not need aria-live"
    );
    assertEquals("-1", page.getAttribute("#plan-step-label", "tabindex"));

    page.fill("#name", "Plan admin E2E foco");
    page.fill("#eventDate", isoDateIn(30));
    page.focus("#plan-next");
    page.keyboard().press("Enter");
    awaitLabelFocused("Paso 2 de 3: Lugares");
    awaitLayout();
    assertLabelClearOfTheBar();
    page.keyboard().press("Tab");
    assertTrue(
      (Boolean) page.evaluate(FIRST_STEP_CONTROL, "2"),
      "Tab must land on the first control of step 2"
    );

    page.focus("#plan-prev");
    page.keyboard().press("Enter");
    awaitLabelFocused("Paso 1 de 3: Datos del plan");
    awaitLayout();
    assertLabelClearOfTheBar();
    page.keyboard().press("Tab");
    assertEquals("name", activeElementId(), "Tab must land on the first control of step 1");

    // Un avance bloqueado no cambia el foco: ni en el paso 1 inválido ni en el paso 2 sin paradas.
    page.fill("#name", "");
    page.focus("#plan-next");
    page.keyboard().press("Enter");
    awaitLayout();
    assertTrue(page.locator("[data-step='1']").isVisible(), "step 1 must stay visible");
    assertFalse("plan-step-label".equals(activeElementId()), "blocked step 1 must not focus it");

    page.fill("#name", "Plan admin E2E foco");
    page.fill("#eventDate", isoDateIn(30));
    page.focus("#plan-next");
    page.keyboard().press("Enter");
    awaitLabelFocused("Paso 2 de 3: Lugares");
    page.focus("#plan-next");
    page.keyboard().press("Enter");
    page.locator("#plan-draft-hint").waitFor();
    awaitLayout();
    assertEquals("plan-next", activeElementId(), "blocked step 2 keeps focus on the button");
  }

  private static final String FIRST_STEP_CONTROL =
    "step => { const view = document.querySelector(`[data-step='${step}']`);" +
    " const nodes = [...view.querySelectorAll('button, input, select, textarea, a[href]')]" +
    " .filter(n => !n.disabled && n.type !== 'hidden' && n.tabIndex >= 0" +
    " && n.getClientRects().length > 0);" +
    " return nodes[0] === document.activeElement; }";

  private void awaitLabelFocused(String text) {
    page.waitForFunction("() => document.activeElement.id === 'plan-step-label'");
    assertEquals(text, page.textContent("#plan-step-label"));
  }

  private String activeElementId() {
    return (String) page.evaluate("() => document.activeElement.id");
  }

  private String activeElementTag() {
    return (String) page.evaluate("() => document.activeElement.tagName");
  }

  /** El rótulo del paso queda dentro del viewport y por debajo de la barra sticky si la hay. */
  private void assertLabelClearOfTheBar() {
    List<?> box = (List<?>) page.evaluate(
      "() => { const label = document.getElementById('plan-step-label');" +
      " const nav = document.querySelector('nav');" +
      " const r = label.getBoundingClientRect();" +
      " const n = nav.getBoundingClientRect();" +
      " return [r.top, r.bottom, window.innerHeight," +
      " getComputedStyle(nav).position === 'sticky' ? n.bottom : 0]; }"
    );
    double top = ((Number) box.get(0)).doubleValue();
    double bottom = ((Number) box.get(1)).doubleValue();
    double viewport = ((Number) box.get(2)).doubleValue();
    double barBottom = ((Number) box.get(3)).doubleValue();
    assertTrue(top >= barBottom, "label top " + top + " must be below the bar bottom " + barBottom);
    assertTrue(
      bottom <= viewport,
      "label bottom " + bottom + " must fit in the viewport " + viewport
    );
  }

  private void leaveForTheList() {
    page.locator("#plan-data a:has-text('Volver al listado')").click();
    page.waitForURL(url("/admin/plans"));
  }

  /**
   * Recorre el alta de tres pasos: datos basicos, una parada desde el picker de mapa, y el paso
   * de privacidad antes de crear.
   */
  private void createPlanFromWizard(String name) {
    page.navigate(url("/admin/plans/new"));
    page.fill("#name", name);
    page.fill("#eventDate", isoDateIn(30));
    page.click("#plan-next");

    // Paso 2: el picker muestra los lugares de la zona visible; se agrega el primero.
    page.waitForFunction(
      "() => document.querySelector(\"ul[aria-label='Lugares de la zona visible'] button\") !== null"
    );
    page.locator("ul[aria-label='Lugares de la zona visible'] button").first().click();
    page.click("#plan-places-add");
    page.click("#plan-next");

    // Paso 3: privacidad y permisos con los defaults, y crear.
    page.click("#plan-submit");
  }

  /** Url absoluta de la app de prueba, la misma que usan las demas paginas del suite. */
  private String url(String path) {
    return new WebPage(page).baseUrl() + path;
  }

  private Locator rowFor(String name) {
    return page.locator("table tbody tr").filter(new Locator.FilterOptions().setHasText(name));
  }

  private void toggleActiveFor(String name) {
    rowFor(name).locator("form[action*='toggle-active'] button").click();
  }

  /** La baja pide confirmacion: borra recien al aceptarla. */
  private void deleteFor(String name) {
    rowFor(name).locator("form[action*='/delete'] button").click();
    new WebPage(page).acceptConfirmation();
  }

  /** Abre la edicion de un plan nuevo de tres paradas y devuelve su path. */
  private String openEditOfANewPlan(String name) {
    arrange().signInAsAdmin();
    String path =
      "/admin/plans/" + arrange().createPlan(PlanDraft.named(name).withStops(3)) + "/edit";
    open(path);
    awaitStyles();
    return path;
  }

  /**
   * Envia un form de la edicion y espera la pagina que vuelve, con su aviso. El aviso solo no
   * alcanza: lo dibuja un script anterior al modulo que repone lo que quedo sin guardar. El de un
   * envio anterior se saca antes, porque puede decir lo mismo.
   */
  private void submitAndWaitFor(Locator button, String toast) {
    page.evaluate("() => document.querySelectorAll('.planit-toast').forEach(old => old.remove())");
    button.click();
    page.locator(".planit-toast", new Page.LocatorOptions().setHasText(toast)).waitFor();
    page.waitForLoadState(LoadState.DOMCONTENTLOADED);
  }

  private Locator durationOfStop(int number) {
    return page.locator("form[id^='stop-'] [name=durationMinutes]").nth(number - 1);
  }

  private Locator travelOfStop(int number) {
    return page.locator("form[id^='stop-'] [name=travelMinutesToNext]").nth(number - 1);
  }

  /** Si cada parada muestra los dos campos del traslado a la siguiente, en orden. */
  private List<Boolean> travelShownByStop() {
    List<Boolean> shown = new ArrayList<>();
    for (Locator stop : page.locator("form[id^='stop-']").all()) {
      boolean minutes = stop.locator("[name=travelMinutesToNext]").isVisible();
      assertEquals(minutes, stop.locator("[name=transportModeToNext]").isVisible());
      shown.add(minutes);
    }
    return shown;
  }

  private Locator removeStop(int number) {
    return page.locator("form[action*='/places/'][action$='/delete'] button").nth(number - 1);
  }

  private Locator moveUp(int number) {
    return page.locator("form[action*='move-up'] button").nth(number - 1);
  }

  /** Suma a alguien al plan de la página, por el camino de siempre: pide entrar y el admin acepta. */
  private void joinWithANewAccount(String editPath, String first, String last, String email) {
    String detail = editPath.replaceFirst("^/admin", "").replaceFirst("/edit$", "");
    try (BrowserContext visitor = browser.newContext()) {
      new Arrange(visitor).registerUser(first, last, email);
      Page guest = visitor.newPage();
      guest.navigate(url(detail + "/public"));
      guest.locator("button:has-text('Solicitar participación')").click();
      new WebPage(guest).waitForPath("/plans");
    }
    open(detail);
    new PlansPage(page).openRequests();
    page.locator("form[action*='/join-requests/'] button[value='accept']").click();
    page.waitForLoadState(LoadState.DOMCONTENTLOADED);
  }

  private static Locator.WaitForOptions hidden() {
    return new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN);
  }

  private Locator saveStop(int number) {
    return page.locator("form[id^='stop-'] button").nth(number - 1);
  }

  /** Los nombres de los forms que el aviso de arriba da por pendientes. */
  private List<String> unsavedForms() {
    return page.locator("#plan-edit-unsaved a").allTextContents();
  }

  private int unsavedBadges() {
    return page.locator("[data-draft-badge]:visible").count();
  }
}
