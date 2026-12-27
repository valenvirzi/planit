package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.valhalla.e2e.views.WebPage;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * El toggle de modo oscuro del navbar, que existe solo con sesión iniciada. Cubre el contrato
 * completo en browser: el botón cambia los dos atributos que encienden la capa oscura
 * (data-theme, que lee brand.css, y data-bs-theme, que lee Bootstrap en detail.html), la página
 * se repinta de verdad —el body pasa del gris-100 claro a la superficie oscura— y la elección
 * sobrevive al reload y a una sesión nueva porque el toggle la guarda en el usuario. Un toggle que solo escribiera localStorage se revertiría en
 * la carga siguiente: el meta del servidor manda sobre el storage.
 *
 * <p>El contexto de Playwright arranca con colorScheme light: sin decisión guardada el sistema
 * dice "claro", así que el resultado no depende del sistema de la máquina que corre el test.
 */
public class ThemeModeE2E extends E2eBase {

  private static final String TOGGLE = "body > nav button[data-theme-toggle]";
  private static final String ANNOUNCEMENT = "#navbar-theme-form [role=status]";
  private static final String THEME_ADDRESS = "**/profile/theme*";
  private static final String DARK_BODY = "rgb(3, 7, 18)";
  private static final String LIGHT_TEXT = "rgb(249, 250, 251)";
  private static final String INK = "rgb(17, 24, 39)";

  /** Lo que le falta al anillo del botón con foco: dibujarse, contrastar y entrar entero en su aviso. */
  private static final String RING_FAILURES =
    """
    () => {
      const luminance = (color) => {
        const [r, g, b] = color.match(/[\\d.]+/g).slice(0, 3).map((channel) => {
          const value = channel / 255;
          return value <= 0.03928 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
        });
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
      };
      const button = document.activeElement;
      const notice = button.closest('.planit-toast');
      const ring = getComputedStyle(button);
      const surface = getComputedStyle(notice).backgroundColor;
      const [dark, light] = [ring.outlineColor, surface].map(luminance).sort((a, b) => a - b);
      const reach = parseFloat(ring.outlineOffset) + parseFloat(ring.outlineWidth);
      const box = button.getBoundingClientRect();
      const frame = notice.getBoundingClientRect();
      const failures = [];
      if (ring.outlineStyle !== 'solid') failures.push('sin anillo');
      if ((light + 0.05) / (dark + 0.05) < 3) failures.push(ring.outlineColor + ' sobre ' + surface);
      if (box.left - reach < frame.left || box.right + reach > frame.right
        || box.top - reach < frame.top || box.bottom + reach > frame.bottom) failures.push('cortado');
      return failures;
    }
    """;

  @Test
  void theThemeToggleRepaintsThePageAndTheChoiceSurvivesAReload() {
    // El toggle existe solo con sesion: el anonimo no tiene control de tema. La sesion del seed
    // es la unica garantizada (openContext borra la base y recarga la seed).
    arrange().signInAsAdmin();
    WebPage web = new WebPage(page);
    web.navigate(web.baseUrl() + "/");
    waitUntilTheBodyIsPainted();

    assertThat("arranca en claro", page.locator("html").getAttribute("data-theme"), is("light"));
    assertThat(
      "y Bootstrap recibe el mismo valor",
      page.locator("html").getAttribute("data-bs-theme"),
      is("light")
    );
    // El gris-100 claro es de Tailwind (v4 lo declara en oklch, y su valor es asunto suyo):
    // lo que nosotros garantizamos es que el claro original no sea el oscuro y que el toggle
    // lo devuelva tal cual.
    String lightSurface = bodyBackground();
    assertThat("el texto por defecto es la tinta de la marca", bodyTextColor(), is(INK));
    assertThat("arranca en la superficie clara de Tailwind", lightSurface, not(is(DARK_BODY)));

    toggleAndWaitUntilItIsSaved();

    assertThat(
      "el click enciende la capa oscura",
      page.locator("html").getAttribute("data-theme"),
      is("dark")
    );
    assertThat(page.locator("html").getAttribute("data-bs-theme"), is("dark"));
    assertThat("los overrides de brand.css repintan el body", bodyBackground(), is(DARK_BODY));
    // El preflight de Tailwind no declara color de texto: lo sin clase text-* hereda el del body.
    assertThat("el texto por defecto pasa a claro", bodyTextColor(), is(LIGHT_TEXT));

    page.reload();
    waitUntilTheBodyIsPainted();

    assertThat(
      "la eleccion viaja server-side y sobrevive al reload",
      page.locator("html").getAttribute("data-theme"),
      is("dark")
    );
    assertThat(bodyBackground(), is(DARK_BODY));

    // Contexto nuevo = otro dispositivo: sin localStorage ni cookies. Al loguearse, el meta que
    // emite el servidor devuelve el modo oscuro sin depender del storage local. Esa es la razon
    // por la que el toggle tiene que POSTear y no escribir solo localStorage.
    newContext();
    arrange().signInAsAdmin();
    web = new WebPage(page);
    web.navigate(web.baseUrl() + "/");
    waitUntilTheBodyIsPainted();
    assertThat(
      "la preferencia del usuario sobrevive en una sesion nueva",
      page.locator("html").getAttribute("data-theme"),
      is("dark")
    );

    toggleAndWaitUntilItIsSaved();

    assertThat(
      "el segundo click vuelve al claro",
      page.locator("html").getAttribute("data-theme"),
      is("light")
    );
    assertThat("y al valor exacto de antes", bodyBackground(), is(lightSurface));
    assertThat("y a la tinta de antes", bodyTextColor(), is(INK));
  }

  /** Nada de lo que la persona estaba haciendo se pierde: ni el lugar, ni el foco, ni lo escrito. */
  @Test
  void theToggleLeavesThePageAsItWas() {
    arrange().signInAsAdmin();
    openAndMark("/profile");
    page.fill("#firstName", "A medio escribir");
    // El foco primero: llevarlo a la barra, que es sticky, ya corre la página por su cuenta.
    page.focus(TOGGLE);
    page.evaluate("() => window.scrollTo(0, 200)");
    int before = scrolled();
    assertThat("la página se puede correr", before, greaterThan(0));

    Response saved = page.waitForResponse(THEME_ADDRESS, () -> page.keyboard().press("Enter"));

    assertThat("se guarda en la cuenta", saved.status(), is(204));
    assertThat("cambia", theme(), is("dark"));
    assertStillTheSamePage();
    assertThat("no salta", scrolled(), is(before));
    assertThat("lo escrito sigue", page.inputValue("#firstName"), is("A medio escribir"));
    assertThat(
      "el foco sigue en el botón",
      page.evaluate("() => document.activeElement.hasAttribute('data-theme-toggle')"),
      is(true)
    );
    PlaywrightAssertions.assertThat(page.locator(ANNOUNCEMENT)).hasText("Tema oscuro");

    toggleAndWaitUntilItIsSaved();
    PlaywrightAssertions.assertThat(page.locator(ANNOUNCEMENT)).hasText("Tema claro");
  }

  /** Con la red lenta, el que vale es el último click, y se guarda aunque ya se esté en otra página. */
  @Test
  void theLastOfSeveralClicksIsTheOneThatStays() {
    arrange().signInAsAdmin();
    openAndMark("/plans");
    List<Route> waiting = new CopyOnWriteArrayList<>();
    page.route(THEME_ADDRESS, waiting::add);

    page.click(TOGGLE);
    page.click(TOGGLE);
    page.click(TOGGLE);
    page.waitForCondition(() -> !waiting.isEmpty());
    assertStillTheSamePage();
    assertThat("el tercero deja el oscuro", theme(), is("dark"));
    page.click(TOGGLE);
    page.click(TOGGLE);
    page.click(TOGGLE);
    assertThat("y el sexto, el claro", theme(), is("light"));
    page.click(TOGGLE);

    page.unroute(THEME_ADDRESS);
    page.waitForResponse(
      response -> response.url().contains("/profile/theme") && response.status() == 204,
      () -> open("/for-you")
    );
    assertThat("la página siguiente ya abre con el último", theme(), is("dark"));

    newContext();
    arrange().signInAsAdmin();
    open("/for-you");
    assertThat("y quedó en la cuenta", theme(), is("dark"));
  }

  /** Si no se pudo guardar así, se envía el form de siempre: vuelve a la misma página y queda. */
  @Test
  void aFailedSaveFallsBackToTheForm() {
    arrange().signInAsAdmin();
    open("/plans");
    awaitStyles();
    page.route(
      THEME_ADDRESS,
      route -> {
        if ("PUT".equals(route.request().method())) {
          route.fulfill(new Route.FulfillOptions().setStatus(500));
        } else {
          route.resume();
        }
      }
    );

    page.waitForNavigation(() -> page.click(TOGGLE));
    PlaywrightAssertions.assertThat(page).hasURL(Pattern.compile("/plans$"));
    assertThat(theme(), is("dark"));

    newContext();
    arrange().signInAsAdmin();
    open("/plans");
    assertThat("quedó en la cuenta", theme(), is("dark"));
  }

  /** Volver atrás o mirar otra pestaña no muestra el tema de antes. */
  @Test
  void theOtherPagesOfTheBrowserFollow() {
    arrange().signInAsAdmin();
    open("/for-you");
    Page other = context.newPage();
    other.navigate(WebPage.serverUrl() + "/plans");
    open("/plans");
    awaitStyles();

    toggleAndWaitUntilItIsSaved();
    other.waitForFunction("() => document.documentElement.dataset.theme === 'dark'");

    page.goBack();
    page.waitForFunction("() => document.documentElement.dataset.theme === 'dark'");
  }

  /** Lo mismo si el navegador recordaba otro tema, de otra cuenta o de antes de cambiarlo en el celular. */
  @Test
  void theOtherPagesFollowEvenIfTheBrowserRememberedAnotherTheme() {
    arrange().signInAsAdmin();
    open("/plans");
    awaitStyles();
    toggleAndWaitUntilItIsSaved();
    toggleAndWaitUntilItIsSaved();
    page.evaluate("() => localStorage.setItem('planit-theme', 'dark')");
    open("/for-you");
    Page other = context.newPage();
    other.navigate(WebPage.serverUrl() + "/plans");
    open("/plans");
    awaitStyles();
    assertThat("manda el de la cuenta", theme(), is("light"));

    toggleAndWaitUntilItIsSaved();
    other.waitForFunction("() => document.documentElement.dataset.theme === 'dark'");

    page.goBack();
    page.waitForFunction("() => document.documentElement.dataset.theme === 'dark'");
  }

  /** [DIS] AC-20: el foco va a "Deshacer" después de quitar algo con el teclado: ahí tiene que verse. */
  @Test
  void theFocusRingReadsOnANoticeInBothThemes() {
    open("/for-you");
    awaitStyles();
    page.evaluate("() => window.planitToast('Quitaste una parada.', { label: 'Deshacer' })");
    // El anillo es para el teclado: sin una tecla antes, :focus-visible no se prende.
    page.keyboard().press("Tab");
    for (String theme : new String[] { "light", "dark" }) {
      page.evaluate("theme => { document.documentElement.dataset.theme = theme; }", theme);
      for (String button : new String[] { ".planit-toast-action", "[aria-label='Cerrar aviso']" }) {
        page.locator(".planit-toast " + button).focus();
        assertThat(
          button + " en " + theme,
          (List<?>) page.evaluate(RING_FAILURES),
          is(List.of())
        );
      }
    }
  }

  @Test
  void withoutScriptsTheFormStillChangesTheTheme() {
    newContext(new Browser.NewContextOptions().setJavaScriptEnabled(false));
    arrange().signInAsAdmin();
    open("/plans");
    page.click(TOGGLE);
    PlaywrightAssertions.assertThat(page).hasURL(Pattern.compile("/plans$"));
    PlaywrightAssertions
      .assertThat(page.locator("meta[name='theme-preference']"))
      .hasAttribute("content", "dark");
  }

  private void toggleAndWaitUntilItIsSaved() {
    page.waitForResponse(THEME_ADDRESS, () -> page.click(TOGGLE));
  }

  /** Abre la página y le deja una marca, que una recarga borraría. */
  private void openAndMark(String path) {
    open(path);
    awaitStyles();
    page.evaluate("() => { window.sameVisit = true; }");
  }

  private void assertStillTheSamePage() {
    assertThat("no recarga", page.evaluate("() => window.sameVisit === true"), is(true));
  }

  private String theme() {
    return page.locator("html").getAttribute("data-theme");
  }

  private int scrolled() {
    return ((Number) page.evaluate("() => Math.round(window.scrollY)")).intValue();
  }

  /**
   * El body arranca transparente hasta que Tailwind inyecta las utilidades compiladas (el mismo
   * criterio que usa el reveal de layouts/base). Medir el color antes de ese estilo sería medir
   * la página sin compilar.
   */
  private void waitUntilTheBodyIsPainted() {
    page.waitForFunction(
      "() => document.body !== null && getComputedStyle(document.body).backgroundColor !== 'rgba(0, 0, 0, 0)'"
    );
  }

  private String bodyBackground() {
    return (String) page.evaluate("() => getComputedStyle(document.body).backgroundColor");
  }

  private String bodyTextColor() {
    return (String) page.evaluate("() => getComputedStyle(document.body).color");
  }
}
