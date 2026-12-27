package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.WaitUntilState;
import com.valhalla.e2e.views.WebPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * [PSHARE] La ficha publica de un lugar en el navegador: T-PSHARE-003 (el boton de compartir
 * copia la URL absoluta de la ficha) y T-PSHARE-004 (el popup del mapa y el panel lateral de
 * /explore linkean a /places/{id}).
 *
 * <p>Anonimo a proposito: la ficha es el destino de un link compartido, asi que llega sin sesion,
 * igual que la ve quien abre el mensaje de WhatsApp.
 */
public class PlaceShareE2E extends E2eBase {

  private static final String SHEET_PATH = "/places/";
  /**
   * Lugar fijado por el seed: el primer marcador de /explore es "El Sanjuanino" (lo pinnea
   * PlacesViewE2E), con direccion y coordenadas, asi que el popup siempre tiene contenido.
   */
  private static final String FIRST_PLACE_NAME = "El Sanjuanino";

  private static final String OTHER_PLACE_NAME = "MALBA";

  private String baseUrl;

  @BeforeEach
  void openExploreAndFindTheSeedPlace() {
    baseUrl = new WebPage(page).baseUrl();
    page.navigate(
      baseUrl + "/explore",
      new Page.NavigateOptions().setWaitUntil(WaitUntilState.COMMIT)
    );
    page.waitForSelector("#map.leaflet-container");
    page.waitForFunction(
      "() => document.querySelectorAll('#explore-app > aside article').length > 0" +
      " && document.querySelectorAll('#map .leaflet-marker-icon div[data-category]').length > 0"
    );
  }

  // --- T-PSHARE-003 ---

  @Test
  void shareButtonCopiesTheAbsolutePlaceUrl() {
    String placeId = placeIdNamed(FIRST_PLACE_NAME);
    page.navigate(baseUrl + SHEET_PATH + placeId);
    page.waitForSelector("[data-share-plan]");

    stubClipboard(true);

    page.click("[data-share-plan]");
    page.waitForFunction("() => window.__copiedUrl !== null");
    String copied = (String) page.evaluate("() => window.__copiedUrl");

    assertThat(copied, is(equalTo(baseUrl + SHEET_PATH + placeId)));
    // El feedback visual del boton: el texto cambia a "Link copiado" tras copiar.
    assertThat(page.locator("[data-share-plan]").textContent(), is(equalTo("Link copiado")));
    // Y el aviso para quien no lo ve: el texto de un boton que cambia no se anuncia.
    assertThat(copyStatus().textContent(), is(equalTo("Link copiado")));
  }

  @Test
  void shareButtonSaysWhenTheLinkCouldNotBeCopied() {
    String placeId = placeIdNamed(FIRST_PLACE_NAME);
    page.navigate(baseUrl + SHEET_PATH + placeId);
    page.waitForSelector("[data-share-plan]");
    stubClipboard(false);

    page.locator("[data-share-plan]").press("Enter");

    // El aviso trae el link, para copiarlo a mano.
    Locator toast = page.locator(".planit-toast[role='status']");
    toast.waitFor();
    assertThat(
      toast.textContent(),
      is(equalTo("No se pudo copiar el link. Copialo desde acá: " + baseUrl + SHEET_PATH + placeId))
    );
    assertThat(page.locator("[data-share-plan]").textContent().trim(), is(equalTo("Compartir")));
    assertThat(copyStatus().textContent(), is(equalTo("")));
    assertThat(
      page.evaluate("() => document.activeElement.matches('[data-share-plan]')"),
      is(equalTo(true))
    );
  }

  // --- planes de la ficha ---

  @Test
  void aPlanNameWithoutSpacesDoesNotWidenThePlaceSheet() {
    String longText = "Supercalifragilisticoespialidoso".repeat(3);
    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named(longText).describedAs(longText).published());
    String placeId = String.valueOf(
      page.evaluate("fetch('/api/places').then(r => r.json()).then(places => places[0].id)")
    );
    page.setViewportSize(320, 640);

    page.navigate(baseUrl + SHEET_PATH + placeId);
    awaitStyles();

    assertThat(page.locator(".place-card h3").textContent(), is(equalTo(longText)));
    assertThat(
      page.evaluate("() => document.documentElement.scrollWidth <= window.innerWidth"),
      is(equalTo(true))
    );
  }

  // --- el mapa de la ficha ---

  /** T-PSHARE-010: el pin dice qué lugar es, y el globo se abre y se cierra sin mouse. */
  @Test
  void thePinIsNamedAndItsPopupWorksWithTheKeyboard() {
    open(SHEET_PATH + placeIdNamed(FIRST_PLACE_NAME));
    Locator pin = page.getByRole(
      AriaRole.BUTTON,
      new Page.GetByRoleOptions().setName(FIRST_PLACE_NAME).setExact(true)
    );
    Locator popup = page.locator(".leaflet-popup");
    Locator close = page.getByRole(
      AriaRole.BUTTON,
      new Page.GetByRoleOptions().setName("Cerrar el globo").setExact(true)
    );

    for (String key : new String[] { "Enter", "Space" }) {
      pin.press(key);
      PlaywrightAssertions.assertThat(popup).isVisible();
      page.keyboard().press("Escape");
      PlaywrightAssertions.assertThat(popup).hasCount(0);
      PlaywrightAssertions.assertThat(pin).isFocused();
    }

    // Con el foco adentro del globo, Escape y la cruz también lo devuelven al pin.
    for (String key : new String[] { "Escape", "Enter" }) {
      pin.press("Enter");
      close.press(key);
      PlaywrightAssertions.assertThat(popup).hasCount(0);
      PlaywrightAssertions.assertThat(pin).isFocused();
    }
    PlaywrightAssertions.assertThat(page.getByText("Usá dos dedos para mover el mapa.")).isHidden();

    // Leaflet descarta los clics que siguen a un arrastre: Espacio tiene que abrirlo igual.
    double before = pin.boundingBox().x;
    BoundingBox map = page.locator("#place-map").boundingBox();
    page.mouse().move(map.x + 60, map.y + map.height - 40);
    page.mouse().down();
    page.mouse().move(map.x + 120, map.y + map.height - 40, new Mouse.MoveOptions().setSteps(6));
    page.mouse().up();
    awaitLayout();
    assertThat("el mapa acompaña al mouse", pin.boundingBox().x > before + 30, is(true));
    pin.press("Space");
    PlaywrightAssertions.assertThat(popup).isVisible();

    // En oscuro la cruz se lee sobre la tarjeta, también con el mouse encima.
    page.evaluate("() => { document.documentElement.dataset.theme = 'dark'; }");
    PlaywrightAssertions.assertThat(close).hasCSS("color", "rgb(209, 213, 219)");
    close.hover();
    PlaywrightAssertions.assertThat(close).hasCSS("color", "rgb(209, 213, 219)");
  }

  /** T-PSHARE-011: deslizar sobre el mapa mueve la página, también en el ancho más chico. */
  @Test
  void oneFingerOverTheMapScrollsThePageAndTwoMoveTheMap() {
    String placeId = placeIdNamed(FIRST_PLACE_NAME);
    newContext(
      new Browser.NewContextOptions().setViewportSize(320, 568).setIsMobile(true).setHasTouch(true)
    );
    open(SHEET_PATH + placeId);
    awaitStyles();
    new MapTouch(page, "#place-map").assertOneFingerScrollsThePageAndTwoMoveTheMap();
    PlaywrightAssertions
      .assertThat(page.getByText("Usá dos dedos para mover el mapa."))
      .isVisible();
  }

  // --- T-PSHARE-004 ---

  @Test
  void popupAndSidePanelLinkToThePlaceSheet() {
    String placeId = placeIdNamed(FIRST_PLACE_NAME);

    // El popup del marcador.
    page.locator("#map .leaflet-marker-icon div[data-category]").first().click();
    Locator popupLink = page.locator(".leaflet-popup-content a[href^='/places/']");
    popupLink.waitFor();
    assertThat(popupLink.count(), is(equalTo(1)));
    assertThat(popupLink.textContent(), is(equalTo("Ver ficha")));
    assertThat(popupLink.getAttribute("href"), is(equalTo(SHEET_PATH + placeId)));

    // El panel lateral, con el mismo gesto de usuario: click en la card.
    page
      .locator("#explore-app > aside article")
      .filter(new Locator.FilterOptions().setHasText(FIRST_PLACE_NAME))
      .first()
      .click();
    Locator panelLink = page.locator("#place-details-aside a[href^='/places/']");
    panelLink.waitFor();
    assertThat(panelLink.count(), is(equalTo(1)));
    assertThat(panelLink.textContent(), is(equalTo("Ver ficha")));
    assertThat(panelLink.getAttribute("href"), is(equalTo(SHEET_PATH + placeId)));
  }

  // --- [PSHARE] sumar el lugar a un plan ---

  /** T-PSHARE-007: sin cuenta y desde un celular, registrarse vuelve al lugar que se miraba. */
  @Test
  void addingThePlaceSurvivesTheRegistrationAndOpensItInExplore() {
    String placeId = placeIdNamed(OTHER_PLACE_NAME);
    newContext(
      new Browser.NewContextOptions().setViewportSize(390, 844).setIsMobile(true).setHasTouch(true)
    );
    open(SHEET_PATH + placeId);
    page.click("main a:has-text('Sumar a un plan')");
    page.click("main a:has-text('Registrate acá')");
    page.fill("#firstName", "Tina");
    page.fill("#lastName", "Prueba");
    page.fill("#email", "tina.suma@test.com");
    page.fill("#password", "password123");
    page.fill("#confirmPassword", "password123");
    page.click("#btn-register");

    assertThePanelShows(OTHER_PLACE_NAME);
    PlaywrightAssertions
      .assertThat(page.locator("#place-details-aside"))
      .containsText("Crear un plan");
  }

  /** T-PSHARE-008: con sesion abre directo, y cerrar y volver funcionan como siempre. */
  @Test
  void theOpenedPlaceClosesIntoItsPinAndGoesBackToTheSheet() {
    String placeId = placeIdNamed(OTHER_PLACE_NAME);
    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named("Plan que recibe el lugar"));
    open(SHEET_PATH + placeId);
    page.click("main a:has-text('Sumar a un plan')");

    assertThePanelShows(OTHER_PLACE_NAME);
    assertThat(page.url(), is(equalTo(baseUrl + "/explore?place=" + placeId)));
    page.click("#place-details-aside button:has-text('Agregar al plan')");
    PlaywrightAssertions
      .assertThat(page.locator("#place-details-aside [role='status']"))
      .containsText("Plan que recibe el lugar");

    page.keyboard().press("Escape");
    page.waitForFunction(
      "name => document.activeElement.getAttribute('aria-label')?.startsWith(name + ',')",
      OTHER_PLACE_NAME
    );
    assertThat(page.url(), is(equalTo(baseUrl + "/explore")));

    page.goBack();
    page.waitForURL(baseUrl + SHEET_PATH + placeId);
  }

  /** T-PSHARE-009: un id que no existe, o que no es un id, deja el explorador entero y lo dice. */
  @Test
  void anUnknownPlaceLeavesTheExplorerUsable() {
    for (String id : new String[] { "01900000-0000-7000-8000-000000000000", "%3Cb%3Enada" }) {
      open("/explore?place=" + id);
      PlaywrightAssertions
        .assertThat(page.locator("[role='alert']:visible"))
        .containsText("No encontramos ese lugar.");
      assertThat(page.locator("#place-details-aside").count(), is(0));
    }
    page.locator("#explore-app > aside article").first().click();
    page.waitForSelector("#place-details-aside");
  }

  private void assertThePanelShows(String name) {
    Locator title = page.locator("#place-details-aside h2");
    PlaywrightAssertions.assertThat(title).hasText(name);
    PlaywrightAssertions.assertThat(title).isFocused();
  }

  // --- helpers ---

  private Locator copyStatus() {
    return page.locator("body > p[role='status']");
  }

  /**
   * Determinista: sin navigator.share el boton cae al portapapeles, y el writeText se registra en
   * la pagina en vez de depender del permiso de clipboard del navegador (que Playwright otorga por
   * contexto, no por origen). El try/catch cubre ambos bindings: operation en el prototipo (data
   * property) u accessor, redefinible en la instancia. Con {@code works} en false tampoco anda el
   * camino de execCommand.
   */
  private void stubClipboard(boolean works) {
    page.evaluate(
      """
      works => {
        try {
          Object.defineProperty(Navigator.prototype, 'share', { value: undefined, configurable: true });
        } catch (error) {
          Object.defineProperty(navigator, 'share', { value: undefined, configurable: true });
        }
        window.__copiedUrl = null;
        navigator.clipboard.writeText = (text) => {
          if (!works) return Promise.reject(new Error('sin permiso'));
          window.__copiedUrl = text;
          return Promise.resolve();
        };
        if (!works) document.execCommand = () => false;
      }
      """,
      works
    );
  }

  /** Id del lugar con ese nombre en /api/places: el seed genera los ids, no se pueden fijar. */
  private String placeIdNamed(String name) {
    Object id = page.evaluate(
      "name => fetch('/api/places')" +
      "  .then(response => response.json())" +
      "  .then(places => places.find(place => place.name === name).id)",
      name
    );
    return String.valueOf(id);
  }
}
