package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.options.BoundingBox;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * [MOBILE] T-MOB-013: quien agranda la letra desde el navegador lee todo sin correr la página de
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
      .filter(node => node.childElementCount === 0 && node.textContent.trim() !== ''
        && node.checkVisibility({ visibilityProperty: true })
        && !node.closest('.sr-only, svg, .follow-label, .truncate, script, style, option'))
      .filter(node => node.getBoundingClientRect().right > window.innerWidth + 1)
      .map(node => node.textContent.trim().slice(0, 30))
    """;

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
    arrange().createPlan(PlanDraft.named("Superrecorridogastronomicoporpalermoviejo").published());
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
      for (int width : new int[] { 320, 390 }) {
        page.setViewportSize(width, PHONE_HEIGHT);
        awaitLayout();
        String where = path + " a " + width + "px con letra de " + fontSize;
        assertThat(
          where,
          ((Number) page.evaluate("() => document.documentElement.scrollWidth")).intValue(),
          lessThanOrEqualTo(width)
        );
        assertThat(where, (List<?>) page.evaluate(OUT_OF_SIGHT), is(empty()));
      }
    }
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
    page = context.newPage();
  }
}
