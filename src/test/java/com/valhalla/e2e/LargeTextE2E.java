package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.BoundingBox;
import com.valhalla.domain.place.City;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Quien agranda la letra desde el navegador lee todo sin correr la página de
 * costado. No es el zoom: es el tamaño de letra de la configuración, y como la app mide en rem, con
 * la letra al doble en 320px entra la mitad.
 */
public class LargeTextE2E extends E2eBase {

  private static final int PHONE_HEIGHT = 740;
  private static final List<Browser> LAUNCHED = new ArrayList<>();

  /** Lo que queda fuera de la pantalla sin que haya cómo llegar: ni bajando ni de costado. */
  private static final String OUT_OF_SIGHT =
    """
    () => [...document.querySelectorAll('body > nav *, main *')]
      .filter(node => node.childElementCount === 0
        && (node.textContent.trim() !== '' || node.matches('button, input, select, textarea'))
        && node.checkVisibility({ visibilityProperty: true })
        && !node.closest('.sr-only, svg, .follow-label, .truncate, script, style, option, [inert]')
        && !node.closest('.leaflet-container'))
      .filter(node => {
        const text = document.createRange();
        text.selectNodeContents(node);
        const { right } = (node.closest('dialog, .place-card') ?? document.documentElement)
          .getBoundingClientRect();
        return Math.max(node.getBoundingClientRect().right, text.getBoundingClientRect().right)
          > Math.min(right, window.innerWidth) + 1;
      })
      .map(node => (node.textContent.trim() || node.getAttribute('aria-label') || node.id).slice(0, 30))
    """;

  private static final int[] PHONES = { 320, 390 };
  private static final String FIRST_NAME = "Maximilianoalejandrobartolome";
  private static final String LAST_NAME = "Etchegoyenberrizbeitia";
  private static final String PLAN_NAME = "Superrecorridogastronomicoporpalermoviejo";

  @AfterAll
  static void closeBrowsers() {
    LAUNCHED.forEach(Browser::close);
    LAUNCHED.clear();
  }

  @ParameterizedTest
  @ValueSource(ints = { 20, 24, 32 })
  void noPageScrollsSideways(int fontSize) {
    readWithFontOf(fontSize);
    assertFits(fontSize, "/", "/for-you", "/auth/login", "/auth/register", "/no-existe");

    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named(PLAN_NAME).published());
    assertFits(
      fontSize,
      "/",
      "/for-you",
      "/plans",
      "/plans/calendar",
      "/plans/surprise",
      "/profile",
      "/profile/change-password",
      "/users?q=a",
      "/notifications",
      "/admin/home",
      "/admin/users",
      "/admin/users/new",
      "/admin/places",
      "/admin/places/new",
      "/admin/places/import",
      "/admin/plans",
      "/admin/plans/new"
    );
  }

  /** El plan, su vista pública y el perfil de quien lo armó, con nombres de una sola palabra larga. */
  @ParameterizedTest
  @ValueSource(ints = { 16, 20, 24, 32 })
  void thePlanAndItsDialogsFit(int fontSize) {
    readWithFontOf(fontSize);
    arrange().registerUser(FIRST_NAME, LAST_NAME, "nombre-largo@test.com");
    String planId = arrange().createPlan(PlanDraft.named(PLAN_NAME).withStops(3).published());
    String detail = "/plans/" + planId;
    open(detail + "/public");
    String profile = page
      .locator("main a[href*='/profile/']")
      .first()
      .getAttribute("href")
      .replaceAll(".*(/profile/[0-9a-f-]{36}).*", "$1");
    Browser reader = context.browser();
    BrowserContext owner = context;

    context = reader.newContext();
    page = context.newPage();
    assertFits(fontSize, detail + "/public", profile);
    arrange().signInAsAdmin();
    assertFits(fontSize, detail + "/public?intent=join", profile, detail + "/public");
    page.locator("[data-plan-actions] button:has-text('Unirme al plan')").click();
    page.waitForSelector(".stop-title");
    assertFits(fontSize, detail);

    context = owner;
    page = context.newPage();
    assertFits(fontSize, detail + "/public", detail);
    page.waitForSelector(".stop-title");
    assertDialogFits(fontSize, "#participants-dialog", "[data-dialog='participants-dialog']");
    page.locator("#participants-dialog button:has-text('Invitar a alguien')").click();
    assertFitsHere("invitar con letra de " + fontSize);
    closeDialog();
    assertDialogFits(fontSize, "#plan-config-dialog", "[data-dialog='plan-config-dialog']");
    for (String tab : new String[] { "presupuesto", "roles" }) {
      page.locator("#tab-config-" + tab).click();
      assertFitsHere("la configuración, " + tab + ", con letra de " + fontSize);
    }
    closeDialog();
    assertDialogFits(fontSize, "dialog[aria-labelledby='place-detail-title']", ".stop-title");
    closeDialog();
    assertDialogFits(fontSize, "#confirm-dialog", "button:has-text('Eliminar plan')");
  }

  /** Los paneles de Explorar y los pasos del alta: cada uno se lee entero en su ancho. */
  @ParameterizedTest
  @ValueSource(ints = { 16, 20, 24, 32 })
  void exploringAndCreatingAPlanFit(int fontSize) {
    readWithFontOf(fontSize);
    arrange().registerUser("Otra", "Persona", "otra-persona@test.com");
    arrange().createPlan(PlanDraft.named(PLAN_NAME).published());
    context.clearCookies(new BrowserContext.ClearCookiesOptions().setName("JSESSIONID"));
    arrange().signInAsAdmin();
    page.setViewportSize(PHONES[0], PHONE_HEIGHT);
    open("/explore");
    awaitStyles();
    page.locator("label:has(#tab-plans)").click();
    page.locator("#plans-aside li").first().waitFor();
    assertFitsHere("los planes con letra de " + fontSize);
    page.locator("label:has(#tab-places)").click();
    Locator place = page.locator("#explore-app > aside article").first();
    place.waitFor();
    assertFitsHere("los lugares con letra de " + fontSize);
    assertThat(
      "el nombre de un lugar no se parte letra por letra",
      place.locator("h3").boundingBox().width,
      greaterThan(100.0)
    );
    place.locator("button:has-text('Ver detalle')").click();
    page.locator("#place-details-aside").waitFor();
    assertFitsHere("la ficha con letra de " + fontSize);

    open("/explore?create");
    awaitStyles();
    page.fill("#plan-name", PLAN_NAME);
    page.fill("#plan-date", isoDateIn(30));
    assertFitsHere("el primer paso con letra de " + fontSize);
    page.locator("#plans-aside button:text-is('Siguiente')").click();
    page.locator("#plans-aside button:has-text('Agregar lugares')").click();
    for (int stop = 0; stop < 2; stop++) {
      page.locator("[data-add-to-plan]").nth(stop).click();
    }
    page.locator("button:has-text('Volver al plan')").click();
    page.locator("#plans-aside ol li").nth(1).waitFor();
    assertFitsHere("las paradas con letra de " + fontSize);
    page.locator("#plans-aside button:text-is('Siguiente')").click();
    page.locator("#plans-aside summary").click();
    assertFitsHere("los permisos con letra de " + fontSize);
  }

  /**
   * Con la letra al doble, una pantalla de 1280px se arma como un teléfono: los topes de la página
   * tienen que cambiar en el mismo ancho que los de Tailwind.
   */
  @Test
  void thePlanFormStaysOnTheScreenOnAWideOne() {
    readWithFontOf(32);
    arrange().signInAsAdmin();
    page.setViewportSize(1280, PHONE_HEIGHT);
    open("/explore?create");
    awaitStyles();
    page.locator("#plan-name").waitFor();
    awaitLayout();
    double bar = page.locator("body > nav").boundingBox().height;
    assertThat(
      "el formulario empieza debajo de la barra",
      page.locator("#plans-aside").boundingBox().y,
      greaterThanOrEqualTo(bar)
    );
  }

  /** La barra pasa a dos renglones: el menú cuelga de donde termina, y se llega a la última entrada. */
  @Test
  void theMenuHangsFromTheTallerBar() {
    readWithFontOf(32);
    arrange().signInAsAdmin();
    page.setViewportSize(320, 568);
    open("/for-you");
    awaitStyles();
    awaitLayout();

    BoundingBox bar = page.locator("body > nav").boundingBox();
    double brand = page.locator("body > nav .navbar-brand").boundingBox().height;
    assertThat("la barra tiene más de un renglón", bar.height, greaterThan(brand + 1));

    page.locator("#navbar-menu-btn").click();
    BoundingBox menu = page.locator("#navbar-menu").boundingBox();
    assertThat("el menú empieza donde termina la barra", menu.y, is(closeTo(bar.height, 1)));
    assertThat("sin salirse por la izquierda", menu.x, greaterThanOrEqualTo(0.0));
    assertThat("ni por la derecha", menu.x + menu.width, lessThanOrEqualTo(320.0));
    assertThat("ni por abajo", menu.y + menu.height, lessThanOrEqualTo(568.0));

    page.locator("#btn-logout").focus();
    BoundingBox logout = page.locator("#btn-logout").boundingBox();
    assertThat(
      "la última entrada se alcanza",
      logout.y + logout.height,
      lessThanOrEqualTo(menu.y + menu.height)
    );
  }

  private void assertFits(int fontSize, String... paths) {
    for (String path : paths) {
      open(path);
      awaitStyles();
      assertFitsHere(path + " con letra de " + fontSize);
    }
  }

  /** Lo que está abierto en la página, diálogo o panel incluidos, en los dos anchos. */
  private void assertFitsHere(String what) {
    for (int width : PHONES) {
      page.setViewportSize(width, PHONE_HEIGHT);
      awaitLayout();
      String where = what + " a " + width + "px";
      assertThat(
        where,
        ((Number) page.evaluate("() => document.documentElement.scrollWidth")).intValue(),
        lessThanOrEqualTo(width)
      );
      assertThat(where, (List<?>) page.evaluate(OUT_OF_SIGHT), is(empty()));
    }
  }

  private void assertDialogFits(int fontSize, String dialog, String opener) {
    page.locator(opener).first().click();
    page.locator(dialog + "[open]").waitFor();
    assertFitsHere(dialog + " con letra de " + fontSize);
  }

  private void closeDialog() {
    page.keyboard().press("Escape");
    page.waitForFunction("() => document.querySelector('dialog[open]') === null");
  }

  /** Otro navegador: el tamaño de letra es de su configuración y no se cambia con uno abierto. */
  private void readWithFontOf(int fontSize) {
    Browser reader = browser
      .browserType()
      .launch(
        new BrowserType.LaunchOptions()
          .setArgs(
            List.of(
              "--hide-scrollbars",
              BLOCKED_HOSTS,
              "--blink-settings=defaultFontSize=" + fontSize
            )
          )
      );
    LAUNCHED.add(reader);
    context = reader.newContext();
    chooseCity(context, City.BUENOS_AIRES);
    page = context.newPage();
  }
}
