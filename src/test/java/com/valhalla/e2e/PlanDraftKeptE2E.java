package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.valhalla.e2e.views.PlansPage;
import com.valhalla.e2e.views.WebPage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * El plan que se está armando en {@code /explore} espera en la pestaña: ni una recarga, ni la
 * conexión, ni la sesión vencida lo pierden, y es solo de la cuenta que lo escribió.
 */
public class PlanDraftKeptE2E extends E2eBase {

  private static final String OWNER = "duenia.borrador@unlam.edu.ar";
  private static final String OTHER = "otra.borrador@unlam.edu.ar";
  private static final String NAME = "Borrador guardado 🧉";
  private static final String NOTE = "Reservar mesa \"afuera\" 🍕";
  private static final String RECOVERED = "Recuperamos el plan que estabas armando.";
  private static final String CREATE_API = "**/api/plans";

  private final List<String> questions = new ArrayList<>();
  private PlansPage plans;

  @BeforeEach
  void signIn() {
    arrange().registerUser("Otra", "Borrador", OTHER);
    newContext();
    arrange().registerUser("Dueña", "Borrador", OWNER);
    page.onDialog(dialog -> {
      questions.add(dialog.type());
      dialog.accept();
    });
    plans = new PlansPage(page);
  }

  @Test
  void recargarOIrseYVolverSigueDondeEstaba() {
    loadDraftUpToStep3();
    page.reload();
    thenTheDraftIsBack(3);
    assertThat(page.locator("#draft-status")).hasText(RECOVERED);
    clickInWizard("Atrás");
    assertThat(page.locator("#draft-notes")).hasCount(0);

    open("/plans");
    page.goBack();
    thenTheDraftIsBack(2);
    // Volver por el menú, sin "?create", también.
    open("/plans");
    open("/explore");
    thenTheDraftIsBack(2);
    assertEquals(List.of(), questions, "el borrador espera: irse no pregunta");
  }

  @Test
  void descartarloLoBorra() {
    loadDraftUpToStep3();
    page.reload();
    thenTheDraftIsBack(3);
    page.getByLabel("Cerrar el formulario").click();
    page.locator("#discard-draft-dialog button:text-is('Descartar')").click();
    assertThat(page.locator("#create-plan-title")).hasCount(0);

    page.reload();
    awaitPlaces();
    assertThat(page.locator("#create-plan-title")).hasCount(0);
  }

  @Test
  void sinConexionAvisaAlLadoDelBotonYSePruebaDeNuevo() {
    loadDraftUpToStep3();
    context.setOffline(true);
    plans.clickCreate();
    assertThat(failure())
      .hasText("No pudimos crear el plan: no hay conexión. Lo que cargaste sigue acá.");
    Locator retry = wizard().locator("button:has-text('Probar de nuevo')");
    assertThat(retry).isFocused();

    context.setOffline(false);
    retry.click();
    plans.waitForDetailPath();
    assertThat(page.locator(".planit-toast").getByText("Plan creado.")).isVisible();
    assertThat(page.locator("li.place-item").first()).containsText(NOTE);

    // "Atrás" no ofrece el plan que ya se creó.
    page.goBack();
    awaitPlaces();
    assertThat(page.locator("#create-plan-title")).hasCount(0);
    assertEquals(List.of(), questions);
  }

  @Test
  void conLaSesionVencidaSeEntraDeNuevoYSigueEntero() {
    loadDraftUpToStep3();
    page.check("#plan-public");
    endTheSession();
    plans.clickCreate();
    assertThat(failure()).containsText("No se creó el plan: tu sesión venció.");
    failure().locator("a:text-is('Iniciá sesión de nuevo')").click();
    signInAs(OWNER);

    assertThat(page).hasURL(new WebPage(page).baseUrl() + "/explore?create");
    thenTheDraftIsBack(3);
    assertThat(page.locator("#plan-public")).isChecked();
    plans.clickCreate();
    plans.waitForDetailPath();
    assertThat(page.locator("li.place-item")).hasCount(2);
    assertEquals(1, plansNamedLikeTheDraft());
  }

  /** La sesión venció y nadie entró: la página no cuenta que hay un borrador. */
  @Test
  void sinSesionNoSeVeYAOtraCuentaNoSeLeMuestra() {
    loadDraftUpToStep3();
    endTheSession();
    open("/explore");
    awaitPlaces();
    assertThat(page.locator("#create-plan-title")).hasCount(0);

    arrange().signInAs(OTHER);
    open("/explore?create");
    awaitPlaces();
    assertThat(page.locator("#plan-name")).hasValue("");
    assertThat(wizard().locator("li")).hasCount(0);
    assertThat(page.locator("#draft-notes")).hasCount(0);

    endTheSession();
    arrange().signInAs(OWNER);
    open("/explore?create");
    awaitPlaces();
    assertThat(page.locator("#plan-name")).hasValue("");
  }

  @Test
  void cerrarSesionLoBorra() {
    loadDraftUpToStep3();
    page.locator("form[action$='/auth/logout']").first().evaluate("form => form.requestSubmit()");
    new WebPage(page).waitForPath("/auth/login");
    arrange().signInAs(OWNER);
    open("/explore?create");
    awaitPlaces();
    assertThat(page.locator("#plan-name")).hasValue("");
    assertThat(page.locator("#draft-notes")).hasCount(0);
  }

  /** La respuesta se perdió pero el plan existe: probar de nuevo lleva a ese, no a otro igual. */
  @Test
  void siSePierdeLaRespuestaProbarDeNuevoNoLoDuplica() {
    loadDraftUpToStep3();
    loseTheAnswer();
    plans.clickCreate();
    assertThat(failure()).containsText("No pudimos crear el plan");
    assertEquals(1, plansNamedLikeTheDraft());

    page.unroute(CREATE_API);
    page.reload();
    thenTheDraftIsBack(3);
    plans.clickCreate();
    plans.waitForDetailPath();
    assertEquals(1, plansNamedLikeTheDraft());
  }

  /** Lo que se cambió después de la respuesta perdida no está en el plan: se dice y no se pierde. */
  @Test
  void siCambioDespuesDeLaRespuestaPerdidaLoAvisa() {
    loadDraftUpToStep3();
    loseTheAnswer();
    plans.clickCreate();
    assertThat(failure()).containsText("No pudimos crear el plan");
    page.unroute(CREATE_API);
    page.check("#plan-public");
    wizard().locator("button[type='submit']").click();

    assertThat(failure())
      .containsText(
        "El plan ya se había creado en el intento anterior, sin lo que cambiaste después."
      );
    assertThat(page.locator("#plan-public")).isChecked();
    failure().locator("a:text-is('Abrir el plan')").click();
    plans.waitForDetailPath();
    assertEquals(1, plansNamedLikeTheDraft());
  }

  /** El lugar que salió del catálogo se saca del borrador, y se dice cuál. */
  @Test
  void unLugarQueYaNoEstaSeSacaDelBorrador() {
    loadDraftUpToStep3();
    // El primero del catálogo, que en el borrador es la segunda parada.
    String gone = page.locator("#explore-app > aside article h3").first().innerText();
    page.route(
      "**/api/places",
      route ->
        route.fulfill(
          new Route.FulfillOptions()
            .setResponse(route.fetch())
            .setBody(route.fetch().text().replaceFirst("\"id\":\"", "\"id\":\"otro-"))
        )
    );
    page.reload();
    assertThat(page.locator("#draft-notes"))
      .containsText("Sacamos " + gone + ": ya no está disponible.");
    assertThat(page.locator("#draft-status")).containsText("Sacamos " + gone);
    assertThat(page.locator("#draft-count")).hasText("1 parada");
    clickInWizard("Atrás");
    assertThat(wizard().locator("li")).hasCount(1);
    assertThat(note()).hasValue(NOTE);
  }

  @Test
  void unaFechaQueYaPasoSeAvisaEnSuCampo() {
    openFirstStep();
    plans.addDraftPlace(0);
    plans.typeEventDate(isoDateIn(-3));
    page.reload();
    assertThat(page.locator("#draft-notes"))
      .containsText("La fecha que habías elegido ya pasó: elegí otra.");
    assertThat(wizard()).containsText("Paso 1 de 3");
    assertThat(page.locator("#plan-date")).isFocused();
    assertThat(page.locator("#draft-count")).hasText("1 parada");
  }

  /** Cada pestaña tiene el suyo. */
  @Test
  void dosPestaniasArmanDosPlanes() {
    openFirstStep();
    Page other = context.newPage();
    other.navigate(new WebPage(page).baseUrl() + "/explore?create");
    assertThat(other.locator("#plan-name")).hasValue("");
    other.fill("#plan-name", "El de la otra pestaña");

    page.reload();
    assertThat(page.locator("#plan-name")).hasValue(NAME);
    other.reload();
    assertThat(other.locator("#plan-name")).hasValue("El de la otra pestaña");
  }

  /** Sin storage no hay dónde guardarlo: lo que se escribió se pierde al irse, y se pregunta. */
  @Test
  void siNoSePuedeGuardarElNavegadorPreguntaAntesDeIrse() {
    context.addInitScript(
      "Storage.prototype.setItem = () => { throw new DOMException('', 'QuotaExceededError'); };"
    );
    openFirstStep();
    page.reload();
    awaitPlaces();
    assertEquals(List.of("beforeunload"), questions);
    assertThat(page.locator("#create-plan-title")).hasCount(0);
  }

  /** El link de un lugar muestra ese lugar, con el borrador esperando detrás. */
  @Test
  void elLinkDeUnLugarSeVeAunqueHayaUnBorrador() {
    loadDraftUpToStep3();
    Object place = page.evaluate("async () => (await (await fetch('/api/places')).json())[3]");
    Map<?, ?> linked = (Map<?, ?>) place;
    page.setViewportSize(1024, 768);
    open("/explore?place=" + linked.get("id"));
    assertThat(page.locator("#place-details-aside"))
      .containsText(String.valueOf(linked.get("name")));
    page.getByLabel("Cerrar el detalle").click();
    thenTheDraftIsBack(3);
  }

  private void openFirstStep() {
    plans.navigateToCreatePlanModal();
    plans.typeName(NAME);
    plans.typeDescription("Con amigos");
    plans.typeEventDate(isoDateIn(30));
    plans.typeStartTime("10:00");
    page.selectOption("#plan-transport", "CAR");
  }

  /** Datos, dos paradas con nota y minutos de traslado, y el paso 3 a la vista. */
  private void loadDraftUpToStep3() {
    openFirstStep();
    plans.clickNextStep();
    plans.addDraftPlace(1);
    plans.addDraftPlace(0);
    note().fill(NOTE);
    wizard().getByLabel("Traslado a la siguiente (min)").fill("25");
    plans.clickNextStep();
  }

  private void thenTheDraftIsBack(int step) {
    assertThat(page.locator("#draft-notes")).containsText(RECOVERED);
    assertThat(wizard()).containsText("Paso " + step + " de 3");
    assertThat(page.locator("#plan-name")).hasValue(NAME);
    assertThat(page.locator("#plan-description")).hasValue("Con amigos");
    assertThat(page.locator("#plan-date")).hasValue(isoDateIn(30));
    assertThat(page.locator("#plan-start-time")).hasValue("10:00");
    assertThat(page.locator("#plan-transport")).hasValue("CAR");
    assertThat(wizard().locator("li")).hasCount(2);
    assertThat(note()).hasValue(NOTE);
    assertThat(wizard().getByLabel("Traslado a la siguiente (min)")).hasValue("25");
  }

  /** El servidor crea el plan y la respuesta no llega. */
  private void loseTheAnswer() {
    page.route(
      CREATE_API,
      route -> {
        if (!"POST".equals(route.request().method())) {
          route.resume();
          return;
        }
        route.fetch();
        route.abort();
      }
    );
  }

  private int plansNamedLikeTheDraft() {
    return (int) page.evaluate(
      "async name => (await (await fetch('/api/plans')).json())" +
      ".filter(plan => plan.name === name).length",
      NAME
    );
  }

  private void awaitPlaces() {
    page.locator("#map .leaflet-marker-icon div[data-category]").first().waitFor();
  }

  private Locator wizard() {
    return page.locator("#plans-aside");
  }

  private Locator failure() {
    return page.locator("#create-failure");
  }

  private Locator note() {
    return wizard().locator("input[aria-label^='Nota de ']").first();
  }

  private void clickInWizard(String text) {
    wizard().locator("button:has-text('" + text + "')").click();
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
