package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.microsoft.playwright.options.WaitUntilState;
import com.valhalla.e2e.views.WebPage;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * La primera carga de una pagina cuando el compilador de Tailwind tarda, falla o no llega nunca
 * (layouts/base.html): se muestra recien con los estilos listos, y si no va a haber estilos se
 * muestra igual.
 */
public class FirstLoadE2E extends E2eBase {

  private static final String TAILWIND = "**/js/tailwind-browser.js";
  private static final String PLAN_NAME = "Primera carga E2E";

  private static final String IS_REVEALED =
    "() => getComputedStyle(document.documentElement).visibility === 'visible'";

  /** Menos que el limite de 20 s: si la pagina aparece antes, no fue por el ultimo recurso. */
  private static final double WELL_BEFORE_THE_LAST_RESORT = 8000;

  /** Anota, cuadro por cuadro, si la pagina estaba a la vista y si ya tenia el CSS generado. */
  private static final String FRAME_SAMPLER =
    """
    (() => {
      const seen = window.__firstLoad = { hidden: 0, unstyled: 0, styled: 0 };
      const sample = () => {
        if (document.body) {
          const visible = getComputedStyle(document.documentElement).visibility === "visible";
          const styled = [...document.querySelectorAll("head style")]
            .some(style => style.textContent.includes("tailwindcss v"));
          seen[visible ? (styled ? "styled" : "unstyled") : "hidden"] += 1;
        }
        requestAnimationFrame(sample);
      };
      requestAnimationFrame(sample);
    })()
    """;

  @Test
  void shouldStayCoveredUntilTheStylesArriveOnASlowConnection() {
    String planPath = givenAPublicPlan();
    newContext();
    AtomicReference<Route> held = new AtomicReference<>();
    page.route(TAILWIND, held::set);
    page.addInitScript(FRAME_SAMPLER);

    commit(planPath);
    page.waitForCondition(() -> held.get() != null);
    // El aviso es la unica senal de que la espera sigue viva: aparece solo, sin levantar el escudo.
    page.waitForFunction(
      "() => { const hint = getComputedStyle(document.documentElement, '::before');" +
      " return hint.content !== 'none' && hint.opacity === '1'; }"
    );
    assertThat(hintText(), containsString("Cargando"));
    page.waitForTimeout(1000);
    assertThat("sigue cubierta sin estilos", page.evaluate(IS_REVEALED), is(false));

    held.get().resume();
    awaitStyles();
    awaitLayout();

    assertThat("cuadros vistos durante la espera", frames("hidden"), is(greaterThan(5)));
    assertThat("cuadros vistos con estilos", frames("styled"), is(greaterThan(0)));
    assertThat("cuadros a la vista sin estilos", frames("unstyled"), is(0));
    assertThat("el aviso se va con el escudo", hintText(), is("none"));
    // El tamano de respaldo de los iconos no le gana a las utilidades.
    assertThat("un icono h-4 w-4 mide 16 px", iconWidth("[data-share-plan] svg.h-4"), is(16));
  }

  @ParameterizedTest
  @ValueSource(strings = { "no se descarga", "no compila" })
  void shouldShowAReadablePageWhenTheCompilerFails(String failure) {
    String planPath = givenAPublicPlan();
    newContext();
    page.route(
      TAILWIND,
      route -> {
        if ("no compila".equals(failure)) {
          route.fulfill(
            new Route.FulfillOptions()
              .setContentType("text/javascript")
              .setBody("sintaxis invalida")
          );
        } else {
          route.abort();
        }
      }
    );

    commit(planPath);
    page.waitForFunction(
      "() => document.readyState === 'complete' && (" + IS_REVEALED + ")()",
      null,
      new Page.WaitForFunctionOptions().setTimeout(WELL_BEFORE_THE_LAST_RESORT)
    );

    assertThat(page.locator("main h1").innerText(), is(PLAN_NAME));
    assertThat(page.locator("main h1").isVisible(), is(true));
    assertThat("hay iconos para medir", page.locator("main svg:visible").count(), greaterThan(0));
    Object widest = page.evaluate(
      "() => Math.max(...[...document.querySelectorAll('nav svg, main svg:not(.leaflet-zoom-animated)')]" +
      ".map(svg => svg.getBoundingClientRect().width))"
    );
    assertThat("el icono mas ancho, en px", ((Number) widest).intValue(), lessThanOrEqualTo(24));
  }

  /**
   * El script colgado: ni carga ni falla. El reloj de la pagina se adelanta para no esperar los 20 s
   * reales. Con el script de Tailwind en vuelo el modulo de /explore tampoco corre, asi que la misma
   * pagina muestra que el limite de v-cloak se cuenta aparte y recien desde que se la ve.
   */
  @Test
  void shouldRevealAHungLoadAsALastResortAndTheRawTemplateLater() {
    page.route(TAILWIND, route -> {});
    page.clock().install();

    commit("/explore");
    page.waitForSelector(
      "#explore-app[v-cloak]",
      new Page.WaitForSelectorOptions().setState(WaitForSelectorState.ATTACHED)
    );

    page.clock().fastForward(15_000);
    assertThat("a los 15 s todavia espera", page.evaluate(IS_REVEALED), is(false));

    page.clock().fastForward(6_000);
    page.waitForFunction(IS_REVEALED);
    page.clock().fastForward(7_000);
    assertThat("el template crudo sigue tapado", cloakedRoots(), is(1));

    page.clock().fastForward(5_000);
    page.waitForFunction("() => !document.querySelector('[v-cloak]')");
  }

  /** Con el escudo puesto el navegador no puede dar el foco: lo recibe al levantarse. */
  @ParameterizedTest
  @CsvSource({ "/auth/login, email", "/auth/register, firstName", "/users, user-search" })
  void shouldFocusTheMainFieldOnceThePageIsShown(String path, String field) {
    if ("/users".equals(path)) arrange().signInAsAdmin();

    openHoldingTheStyles(path).resume();
    awaitStyles();

    assertThat(focusedId(), is(field));
  }

  @Test
  void shouldNotTakeTheFocusFromWhoAlreadyMovedIt() {
    Route styles = openHoldingTheStyles("/auth/login");
    // Con el escudo puesto solo toma el foco lo que se muestra aparte.
    page
      .locator("#btn-login")
      .evaluate("button => { button.style.visibility = 'visible'; button.focus(); }");
    assertThat(focusedId(), is("btn-login"));

    styles.resume();
    awaitStyles();

    assertThat(focusedId(), is("btn-login"));
  }

  /** En pantalla táctil el foco abriría el teclado: solo va al campo que hay que corregir. */
  @Test
  void shouldOnlyFocusAFieldToCorrectOnATouchScreen() {
    newContext(
      new Browser.NewContextOptions().setViewportSize(390, 560).setIsMobile(true).setHasTouch(true)
    );
    openHoldingTheStyles("/auth/register").resume();
    awaitStyles();
    assertThat(focusedId(), is(""));
    assertThat("la página no se movió", page.evaluate("() => window.scrollY"), is(0));

    page.unroute(TAILWIND);
    page.fill("#firstName", "Ana");
    page.fill("#lastName", "Perez");
    page.fill("#email", "ana.primera.carga@unlam.edu.ar");
    page.fill("#password", "123");
    page.fill("#confirmPassword", "123");
    page.click("#btn-register");
    page.waitForFunction("() => document.activeElement?.id === 'password'");
    assertThat(page.locator("#password-error").isVisible(), is(true));
  }

  @Test
  void shouldBeVisibleWithoutJavaScript() {
    newContext(new Browser.NewContextOptions().setJavaScriptEnabled(false));

    open("/");

    assertThat(page.locator("h1").first().isVisible(), is(true));
  }

  private void commit(String path) {
    page.navigate(
      WebPage.serverUrl() + path,
      new Page.NavigateOptions().setWaitUntil(WaitUntilState.COMMIT)
    );
  }

  /** Abre la página y la deja cubierta, con varios cuadros ya pintados, hasta soltar los estilos. */
  private Route openHoldingTheStyles(String path) {
    AtomicReference<Route> held = new AtomicReference<>();
    page.route(TAILWIND, held::set);
    commit(path);
    page.waitForSelector(
      "main input",
      new Page.WaitForSelectorOptions().setState(WaitForSelectorState.ATTACHED)
    );
    page.waitForCondition(() -> held.get() != null);
    awaitLayout();
    return held.get();
  }

  private String focusedId() {
    return (String) page.evaluate("() => document.activeElement.id");
  }

  private int frames(String kind) {
    return ((Number) page.evaluate("kind => window.__firstLoad[kind]", kind)).intValue();
  }

  private String hintText() {
    return (String) page.evaluate(
      "() => getComputedStyle(document.documentElement, '::before').content"
    );
  }

  private int iconWidth(String selector) {
    Object width = page
      .locator(selector)
      .first()
      .evaluate("svg => Math.round(svg.getBoundingClientRect().width)");
    return ((Number) width).intValue();
  }

  private int cloakedRoots() {
    return page.locator("#explore-app[v-cloak]").count();
  }

  private String givenAPublicPlan() {
    arrange().signInAsAdmin();
    PlanDraft draft = PlanDraft.named(PLAN_NAME).on(isoDateIn(30)).published().withStops(2);
    return "/plans/" + arrange().createPlan(draft) + "/public";
  }
}
