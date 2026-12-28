package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.Matchers.lessThanOrEqualTo;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.BoundingBox;
import com.valhalla.e2e.views.LoginPage;
import com.valhalla.e2e.views.WebPage;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Las vistas a 390x844 (iPhone 14) no se desbordan y la
 * navegacion sigue siendo completa; el desktop 1280x720 no regresa.
 *
 * <p>El patron es el de PlanPlaceDetailE2E: fijar el viewport, medir
 * {@code scrollWidth <= innerWidth}, y volver a desktop para el resto de las
 * aserciones. Los arrange crean datos con la sesion admin y, cuando hace falta un observador
 * sin sesion, se abre un contexto nuevo (misma base, otra cookies).
 */
public class MobileLayoutE2E extends E2eBase {

  private static final int PHONE_W = 390;
  private static final int PHONE_H = 844;
  private static final int DESKTOP_W = 1280;
  private static final int DESKTOP_H = 720;

  /** PNG transparente de 1x1. */
  private static final byte[] TILE = Base64
    .getDecoder()
    .decode(
      "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg=="
    );

  @Test
  void T_MOB_002_feedUnaColumnaEnPhoneYTresEnDesktop() {
    // arrange: un plan publico visible para cualquiera (el del admin no le llega al admin)
    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named("Plan mobile E2E").published());
    newContext();

    // --- phone: sin scroll lateral y grilla en una columna ---
    page.setViewportSize(PHONE_W, PHONE_H);
    WebPage web = new WebPage(page);
    web.navigate(web.baseUrl() + "/for-you");
    page.waitForSelector("main article");
    awaitStyles();
    waitForGridColumns(1);
    assertNoSideScroll("/for-you");
    assertThat("una sola columna en phone", gridColumns(), is(1));

    // Los filtros esperan plegados detras de su boton; la busqueda queda a la vista.
    Locator filters = page.locator("[data-filters-toggle]");
    Locator category = page.locator("select[name='category']");
    assertThat("busqueda visible", page.locator("input[name='q']").isVisible(), is(true));
    assertThat("filtros plegados", category.isVisible(), is(false));
    filters.click();
    assertThat("filtros desplegados", category.isVisible(), is(true));
    assertThat(filters.getAttribute("aria-expanded"), is("true"));
    assertNoSideScroll("/for-you con los filtros abiertos");
    filters.click();
    assertThat("filtros plegados otra vez", category.isVisible(), is(false));

    // --- desktop: la grilla recupera tres columnas ---
    page.setViewportSize(DESKTOP_W, DESKTOP_H);
    waitForGridColumns(3);
    assertThat("tres columnas en desktop", gridColumns(), is(3));
    assertThat("en desktop los filtros estan siempre", category.isVisible(), is(true));
    assertThat("y no hay nada que desplegar", filters.isVisible(), is(false));
    assertNoSideScroll("/for-you desktop");
  }

  @Test
  void T_MOB_003_loginEnPhoneSinScrollYInputsLegibles() {
    page.setViewportSize(PHONE_W, PHONE_H);
    new LoginPage(page, "/auth/login");
    awaitStyles();

    assertNoSideScroll("/auth/login");
    // Input con font >= 16px, si no iOS hace zoom automatico al enfocar
    Object fontSize = page
      .locator("#email")
      .evaluate("el => parseFloat(getComputedStyle(el).fontSize)");
    assertThat(
      "el input de email mide 16px o mas",
      ((Number) fontSize).doubleValue(),
      is(greaterThan(15.0))
    );
  }

  @Test
  void T_MOB_004_exploradorMapaArribaYTabsPlacesPlans() {
    // Los tiles son de OpenStreetMap y el suite no sale a internet: se sirve uno propio, porque
    // la espera de abajo es por un mapa con tiles cargados.
    page.route(
      "https://*.tile.openstreetmap.org/**",
      route ->
        route.fulfill(new Route.FulfillOptions().setContentType("image/png").setBodyBytes(TILE))
    );
    arrange().signInAsAdmin();
    page.setViewportSize(PHONE_W, PHONE_H);
    WebPage web = new WebPage(page);
    web.navigate(web.baseUrl() + "/explore");
    page.waitForSelector("#map");
    awaitStyles();

    // La pagina no scrollea de lado con el explorador cargado
    assertNoSideScroll("/explore");
    Locator map = page.locator("#map");
    Locator placesSheet = page.locator("#explore-app > aside").first();
    Locator plansSheet = page.locator("#plans-aside");
    Locator tabPlaces = page.locator("label[for='tab-places']");
    Locator tabPlans = page.locator("label[for='tab-plans']");

    // Estado inicial: el mapa ocupa toda el area (arriba de todo) y los dos paneles esperan
    // detras de su tab. invisible (visibility:hidden) los deja fuera de isVisible() pero con
    // caja medida, y pointer-events-none evita que escondidos tapen markers del mapa.
    assertThat("la tab Places esta en la barra", tabPlaces.isVisible(), is(true));
    assertThat("la tab Plans esta en la barra", tabPlans.isVisible(), is(true));
    assertThat("el panel Places esta oculto al cargar", placesSheet.isVisible(), is(false));
    assertThat("el panel Plans esta oculto al cargar", plansSheet.isVisible(), is(false));
    assertThat(
      "el mapa llena casi toda la altura de la pantalla",
      map.boundingBox().height,
      is(greaterThan(PHONE_H * 0.70))
    );

    // El estado de datos llega asincronico (Vue pega /api/places al montar): sin esperarlo la
    // captura sale con "0 place(s)" y el mapa sin tiles, que no es como se ve el explorador.
    page.waitForFunction(
      "() => document.querySelectorAll('#explore-app > aside article').length > 0" +
      " && document.querySelectorAll('#map .leaflet-marker-icon').length > 0" +
      " && document.querySelectorAll('#map .leaflet-tile-loaded').length > 0",
      null,
      new com.microsoft.playwright.Page.WaitForFunctionOptions().setTimeout(15000)
    );
    page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("target/explore-mobile.png")));

    // Tab Places: despliega filtros + listado sentado sobre la barra de tabs (tope 60vh) y,
    // como son pestañas excluyentes, Plans sigue escondido.
    tabPlaces.click();
    assertThat("Places se despliega al elegir la tab", placesSheet.isVisible(), is(true));
    assertThat(
      "el panel Places respeta el tope de 60vh",
      placesSheet.boundingBox().height,
      is(lessThanOrEqualTo(PHONE_H * 0.60 + 1))
    );
    assertThat("Places y Plans son excluyentes", plansSheet.isVisible(), is(false));
    double placesBottom = placesSheet.boundingBox().y + placesSheet.boundingBox().height;
    assertThat(
      "el panel Places queda sentado sobre la barra de tabs (48px)",
      Math.abs(placesBottom - (PHONE_H - 48)),
      is(lessThan(6.0))
    );

    // La cruz del panel oculta el desplegable y devuelve el mapa a pantalla completa: apunta a
    // tab-none, un tercer radio del mismo grupo (un radio no se destilda con su propio label).
    page.locator("label[for='tab-none']:visible").click();
    assertThat("la cruz cierra Places", placesSheet.isVisible(), is(false));
    assertThat("y no abre el otro panel por accidente", plansSheet.isVisible(), is(false));

    // Tab Plans: intercambia el panel (Plans entra, Places sale) con su tope de 35vh.
    tabPlans.click();
    assertThat("al elegir Plans se cierra Places", placesSheet.isVisible(), is(false));
    assertThat("Plans se despliega", plansSheet.isVisible(), is(true));
    assertThat(
      "el panel Plans respeta el tope de 35vh",
      plansSheet.boundingBox().height,
      is(lessThanOrEqualTo(PHONE_H * 0.35 + 1))
    );
    page.locator("label[for='tab-none']:visible").click();
    assertThat("la cruz cierra Plans", plansSheet.isVisible(), is(false));
    assertThat("ningun panel queda colgando", placesSheet.isVisible(), is(false));

    // El detalle de un place es una card superpuesta centrada sobre el mapa (con margenes a los
    // costados), no un sheet edge-to-edge. Abro un place desde su card en el panel de la tab.
    tabPlaces.click();
    page.locator("#explore-app > aside article").first().click();
    Locator details = page.locator("#place-details-aside");
    details.waitFor();
    assertThat("el detalle de place es visible", details.isVisible(), is(true));
    double cardLeft = details.boundingBox().x;
    double cardRight = PHONE_W - (details.boundingBox().x + details.boundingBox().width);
    assertThat(
      "la card deja margen a los costados (no pega los bordes)",
      cardLeft >= 10.0,
      is(true)
    );
    assertThat(
      "la card esta centrada horizontalmente (margenes iguales)",
      Math.abs(cardLeft - cardRight) <= 4.0,
      is(true)
    );
    assertThat(
      "la card tiene la altura acotada (scroll interno, no tapa toda la pantalla)",
      details.boundingBox().height <= PHONE_H * 0.75 + 1,
      is(true)
    );
    page.screenshot(
      new Page.ScreenshotOptions().setPath(Path.of("target/explore-detail-card.png"))
    );

    // Desktop: sin tabs, los paneles vuelven al layout de dos columnas aunque los radios
    // conserven la ultima tab elegida (md:visible/md:* mandan sobre group-has).
    page.setViewportSize(DESKTOP_W, DESKTOP_H);
    assertThat("sidebar de escritorio w-80", Math.round(placesSheet.boundingBox().width), is(320L));
    assertThat(
      "en desktop el sidebar de lugares esta visible sin tocar ninguna tab",
      placesSheet.isVisible(),
      is(true)
    );
    assertThat(
      "en desktop el panel de planes vuelve a overlay lateral de altura completa",
      plansSheet.boundingBox().height > PHONE_H * 0.5,
      is(true)
    );
  }

  /** Debajo de 640px cada fila es una tarjeta con sus acciones a la vista; desde ahi, una tabla. */
  @Test
  void T_MOB_005_adminFilasComoTarjetasConAccionesALaVistaEnPhone() {
    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named("Plan en tarjeta"));
    WebPage web = new WebPage(page);

    for (String path : new String[] { "/admin/users", "/admin/places", "/admin/plans" }) {
      for (int width : new int[] { 320, PHONE_W }) {
        page.setViewportSize(width, PHONE_H);
        web.navigate(web.baseUrl() + path);
        awaitStyles();
        assertNoSideScroll(path);
        assertThat(
          path + " a " + width + "px: cada accion entra entera y mide 44px",
          page
            .locator(".cell-actions a, .cell-actions button")
            .evaluateAll(
              "els => els.length > 0 && els.every(el => { const r = el.getBoundingClientRect();" +
              " return r.left >= 0 && r.right <= innerWidth && r.height >= 44; })"
            ),
          is(true)
        );
      }
      page.setViewportSize(640, PHONE_H);
      assertNoSideScroll(path);
      assertThat(
        path + ": desde 640px vuelve la tabla con sus titulos",
        page.locator("main thead").isVisible(),
        is(true)
      );
    }
  }

  @Test
  void T_MOB_006_hamburguesaEnPhoneYNavbarDeDesktopIntacto() {
    // sin sesion: el navbar anonimo nunca ofrece hamburguesa (decision fijada en PPV) ni
    // control de tema: el anonimo sigue al sistema.
    page.setViewportSize(PHONE_W, PHONE_H);
    WebPage web = new WebPage(page);
    web.navigate(web.baseUrl() + "/");
    awaitStyles();
    assertThat("anonimo no tiene hamburguesa", page.locator("#navbar-menu-btn").count(), is(0));
    assertThat(
      "anonimo tampoco tiene toggle de tema",
      page.locator("nav > button[data-theme-toggle]").count(),
      is(0)
    );
    assertThat("ni el form del toggle", page.locator("#navbar-theme-form").count(), is(0));
    page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("target/navbar-anon-mobile.png")));

    // con sesion: la hamburguesa esta, mide 44px y abre el menu con los destinos del nav
    arrange().signInAsAdmin();
    web.navigate(web.baseUrl() + "/for-you");
    awaitStyles();
    Locator burger = page.locator("#navbar-menu-btn");
    assertThat("hamburguesa visible en phone", burger.isVisible(), is(true));
    assertThat(
      "target tactil >= 44px",
      burger.boundingBox().height,
      is(greaterThanOrEqualTo(44.0))
    );
    // El toggle de tema es hijo directo del nav con order-last y la hamburguesa gana
    // ml-auto: en mobile el par queda en la fila del logo, pegado al canto derecho.
    Locator authTheme = page.locator("#navbar-theme-form button[data-theme-toggle]");
    assertThat("el toggle de tema esta en el navbar con sesion", authTheme.isVisible(), is(true));
    double rowDelta = Math.abs(
      authTheme.boundingBox().y - page.locator(".navbar-brand").first().boundingBox().y
    );
    assertThat(
      "el toggle comparte fila con el logo (<40px de diferencia)",
      rowDelta,
      is(lessThan(40.0))
    );
    burger.click();
    page.waitForSelector("#navbar-menu:not([hidden])");
    assertThat(
      "el menu replica los destinos del nav",
      page.locator("#navbar-menu a:has-text('Explorar lugares')").first().isVisible(),
      is(true)
    );
    assertNoSideScroll("/for-you con menu abierto");

    // desktop: la barra vuelve a ser la de siempre, sin hamburguesa visible
    page.setViewportSize(DESKTOP_W, DESKTOP_H);
    assertThat("hamburguesa oculta en desktop", burger.isVisible(), is(false));
    assertThat(
      "items del navbar de escritorio",
      web.getNavbarItems(),
      contains("PlanIt", "Planes públicos", "Explorar lugares", "Mis planes", "A", "Cambiar tema")
    );
    // La sección vigente se marca con aria-current (y solo esa): /for-you no marca
    // "Mis planes" aunque los dos sean planes.
    assertThat(
      "Planes públicos es la sección vigente",
      page
        .locator("body > nav a[aria-current='page']")
        .allTextContents()
        .stream()
        .map(String::trim)
        .toList(),
      contains("Planes públicos")
    );
  }

  /**
   * Entre 768 y 1023px el cluster con sesión (buscador, tres links, campana, avatar y
   * toggle) no entra en una fila y la barra armaba dos o tres. Desde el cambio la variante de
   * usuario sigue con hamburguesa hasta lg y la de admin (tres links cortos) pasa a la barra en
   * md: en los dos casos la barra mide una fila de 72px, el alto que publica --nav-h.
   */
  @Test
  void T_MOB_009_navbarDeUnaFilaEntre768y1023() {
    arrange().signInAsAdmin();
    WebPage web = new WebPage(page);
    for (int width : new int[] { 768, 900 }) {
      page.setViewportSize(width, DESKTOP_H);
      web.navigate(web.baseUrl() + "/plans");
      awaitStyles();
      assertThat("usuario a " + width + ": una fila de 72px", navHeight(), is(72.0));
      assertThat(
        "usuario a " + width + ": la hamburguesa sigue (corte en lg)",
        page.locator("#navbar-menu-btn").isVisible(),
        is(true)
      );
      assertThat(
        "usuario a " + width + ": los links viajan en el menu",
        page.locator("body > nav a:has-text('Mis planes')").isVisible(),
        is(false)
      );

      web.navigate(web.baseUrl() + "/admin/users");
      awaitStyles();
      assertThat("admin a " + width + ": una fila de 72px", navHeight(), is(72.0));
      assertThat(
        "admin a " + width + ": sin hamburguesa (corte en md)",
        page.locator("#navbar-menu-btn").isVisible(),
        is(false)
      );
      assertThat(
        "admin a " + width + ": Usuarios es la sección vigente",
        page
          .locator("body > nav a[aria-current='page']")
          .allTextContents()
          .stream()
          .map(String::trim)
          .toList(),
        contains("Usuarios")
      );
    }

    // En lg la variante de usuario vuelve a la barra completa, en una fila, y /plans/** marca
    // "Mis planes".
    page.setViewportSize(1024, DESKTOP_H);
    web.navigate(web.baseUrl() + "/plans");
    awaitStyles();
    assertThat("usuario a 1024: una fila de 72px", navHeight(), is(72.0));
    assertThat("sin hamburguesa en lg", page.locator("#navbar-menu-btn").isVisible(), is(false));
    assertThat(
      "Mis planes es la sección vigente",
      page
        .locator("body > nav a[aria-current='page']")
        .allTextContents()
        .stream()
        .map(String::trim)
        .toList(),
      contains("Mis planes")
    );
  }

  /**
   * En un teléfono bajo o acostado el menú no entra entero: scrollea por dentro, sin salirse
   * de la pantalla ni mover la página de atrás, y se recorre también con Tab. "Cerrar sesión" es
   * la última entrada y no está en ningún otro lado.
   */
  @Test
  void T_MOB_010_menuEnPantallasBajasSeRecorreEntero() {
    arrange().signInAsAdmin();
    for (int[] size : new int[][] { { 320, 568 }, { 390, 664 }, { 844, 390 } }) {
      page.setViewportSize(size[0], size[1]);
      open("/for-you");
      awaitStyles();
      String where = size[0] + "x" + size[1];
      page.locator("#navbar-menu-btn").click();
      Locator logout = page.locator("#btn-logout");
      assertThat(where + ": arranca fuera de la vista", isFullyInView(logout), is(false));

      page.mouse().move(size[0] - 100, size[1] - 40);
      page.mouse().wheel(0, 2000);
      page.waitForFunction(
        "() => { const m = document.getElementById('navbar-menu');" +
        " return m.scrollTop + m.clientHeight >= m.scrollHeight - 1; }"
      );
      assertThat(where + ": scrollea hasta el final", isFullyInView(logout), is(true));
      // Con el panel ya en el tope, seguir empujando no pasa a la página.
      page.mouse().wheel(0, 2000);
      awaitLayout();
      assertThat(
        where + ": la página de atrás no se mueve",
        ((Number) page.evaluate("() => window.scrollY")).doubleValue(),
        is(0.0)
      );

      page.keyboard().press("Escape");
      assertThat(where + ": Esc cierra", page.locator("#navbar-menu").isVisible(), is(false));
      assertThat(
        where + ": y devuelve el foco a la hamburguesa",
        page.evaluate("() => document.activeElement.id"),
        is("navbar-menu-btn")
      );
      page.locator("#navbar-menu-btn").click();
      page.locator("#navbar-menu").evaluate("menu => { menu.scrollTop = 0; }");
      page.locator("#menu-language").focus();
      page.keyboard().press("Tab");
      assertThat(
        where + ": Tab llega a la última entrada",
        page.evaluate("() => document.activeElement.id"),
        is("btn-logout")
      );
      assertThat(where + ": y la trae a la vista", isFullyInView(logout), is(true));
    }
  }

  /**
   * La barra entra en una fila desde 320px, con y sin sesión, y mide lo que publica --nav-h:
   * de ahí cuelgan el panel del menú y los sticky de página.
   */
  @Test
  void T_MOB_011_laBarraEntraEnUnaFilaDesde320() {
    open("/for-you");
    awaitStyles();
    assertBarMatchesItsToken("anonimo");
    assertThat(
      "la marca se sigue llamando PlanIt sin el texto a la vista",
      page.locator("body > nav .navbar-brand").textContent().trim(),
      is("PlanIt")
    );

    arrange().signInAsAdmin();
    for (String path : new String[] { "/for-you", "/admin/users" }) {
      open(path);
      awaitStyles();
      assertBarMatchesItsToken("con sesion en " + path);
    }
  }

  private void assertBarMatchesItsToken(String who) {
    for (int width : new int[] { 320, 359, 360, 375, 383, 384, 390, 640, 768, 1024, 1280 }) {
      page.setViewportSize(width, PHONE_H);
      awaitLayout();
      double token = width < 768 ? 48.0 : 72.0;
      assertThat(who + " a " + width + ": una fila", navHeight(), is(token));
      assertThat(
        who + " a " + width + ": --nav-h",
        ((Number) page.evaluate(
            "() => parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--nav-h')) * 16"
          )).doubleValue(),
        is(token)
      );
      assertNoSideScroll(who + " a " + width);
    }
  }

  /** Entera dentro de la pantalla y del panel: isVisible() no mira ni el viewport ni el recorte. */
  private boolean isFullyInView(Locator menuEntry) {
    return (boolean) menuEntry.evaluate(
      "entry => { const box = entry.getBoundingClientRect();" +
      " const panel = document.getElementById('navbar-menu').getBoundingClientRect();" +
      " return box.top >= panel.top && box.bottom <= Math.min(panel.bottom, window.innerHeight); }"
    );
  }

  private double navHeight() {
    return (
      (Number) page.evaluate(
        "() => document.querySelector('body > nav').getBoundingClientRect().height"
      )
    ).doubleValue();
  }

  /**
   * El detalle del plan a 320px, el ancho de los modelos viejos. Con los
   * paddings encadenados (container px-5 + #plan-app + panel) la parada quedaba en ~156px y las
   * acciones le robaban ~70: el titulo, con overflow-wrap: anywhere, se partia letra por letra
   * sin desbordar (por eso el fitsOnPhone existente no lo veia). El ancho del titulo es la
   * asercion; target/detail-mobile-320.png es la prueba visual.
   */
  @Test
  void T_MOB_008_detalleDelPlanLegibleA320() {
    arrange().signInAsAdmin();
    page.setViewportSize(320, 752);
    open("/plans/" + arrange().createPlan(PlanDraft.named("Detalle chico 320")));
    page.waitForSelector(".stop-title");
    awaitStyles();
    assertNoSideScroll("/plans/{id} a 320px");

    double titleWidth = page.locator(".stop-title").first().boundingBox().width;
    assertThat(
      "el titulo de la parada no se parte letra por letra (>= 60px)",
      titleWidth,
      is(greaterThan(60.0))
    );

    page.locator(".itinerary-panel").scrollIntoViewIfNeeded();
    page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("target/detail-mobile-320.png")));
  }

  /** Con el dedo, lo que va suelto mide 44px; con mouse, lo de siempre. */
  @Test
  void T_MOB_012_losLinksSueltosYElZoomSeTocanBien() {
    arrange().signInAsAdmin();
    String planId = arrange().createPlan(PlanDraft.named("Plan tactil").published());
    open("/for-you");
    String placeId = String.valueOf(
      page.evaluate("() => fetch('/api/places').then(r => r.json()).then(places => places[0].id)")
    );
    Map<String, List<String>> controls = Map.of(
      "/auth/login",
      List.of("a:text('Registrate acá')", "a:text('¿Olvidaste tu contraseña?')"),
      "/auth/register",
      List.of("a:text('Iniciá sesión acá')"),
      "/places/" + placeId,
      List.of("a:text('Cómo llegar')", ".leaflet-control-zoom-in", ".leaflet-control-zoom-out"),
      "/plans/" + planId + "/public",
      List.of("a:has-text('Cómo llegar')", ".leaflet-control-zoom-in"),
      "/explore",
      List.of(".leaflet-control-zoom-in"),
      "/for-you",
      List.of(".cover-action")
    );

    for (int width : new int[] { 320, PHONE_W }) {
      newContext(
        new Browser.NewContextOptions()
          .setViewportSize(width, PHONE_H)
          .setIsMobile(true)
          .setHasTouch(true)
      );
      assertFingerSized(controls, width);
    }

    newContext(new Browser.NewContextOptions().setViewportSize(DESKTOP_W, DESKTOP_H));
    assertMouseSized(controls);
  }

  /** Los botones compactos de filas y tarjetas crecen con el dedo; con mouse, no. */
  @Test
  void T_MOB_015_losBotonesCompactosSeTocanBien() {
    arrange().signInAsAdmin();
    String planId = arrange().createPlan(PlanDraft.named("Plan compacto").published());
    Map<String, List<String>> controls = Map.of(
      "/plans",
      List.of(".btn-app--sm"),
      "/plans/" + planId,
      List.of(".stop-actions .btn-app--sm", ".stop-remove"),
      "/admin/plans",
      List.of(".cell-actions .btn-app--sm")
    );
    assertMouseSized(controls);

    newContext(
      new Browser.NewContextOptions()
        .setViewportSize(PHONE_W, PHONE_H)
        .setIsMobile(true)
        .setHasTouch(true)
    );
    arrange().signInAsAdmin();
    for (int width : new int[] { 320, PHONE_W }) {
      page.setViewportSize(width, PHONE_H);
      assertFingerSized(controls, width);
    }
  }

  private void assertFingerSized(Map<String, List<String>> controls, int width) {
    controls.forEach((path, selectors) -> {
      open(path);
      awaitStyles();
      for (String selector : selectors) {
        BoundingBox box = boxOf(selector);
        assertThat(path + " " + selector + " de alto", box.height, is(greaterThan(43.9)));
        assertThat(path + " " + selector + " de ancho", box.width, is(greaterThan(43.9)));
      }
      assertNoSideScroll(path + " a " + width);
    });
  }

  private void assertMouseSized(Map<String, List<String>> controls) {
    controls.forEach((path, selectors) -> {
      open(path);
      awaitStyles();
      for (String selector : selectors) {
        assertThat(
          path + " " + selector + " con mouse",
          boxOf(selector).height,
          is(lessThan(37.0))
        );
      }
    });
  }

  private BoundingBox boxOf(String selector) {
    Locator control = page.locator("main").locator(selector).first();
    control.waitFor();
    return control.boundingBox();
  }

  /**
   * En celulares con barra de direcciones visible, 100vh incluye el alto detrás de esa barra y
   * supera al área visible (100dvh). La regla de app-shell tiene que neutralizar min-h-screen del
   * layout para que la barra inferior nunca caiga fuera de pantalla, el foco en el zoom o el
   * buscador no desplace el documento y los paneles nazcan pegados a las pestañas.
   */
  @Test
  void shouldKeepExploreAndImportInsideVisiblePhoneViewport() {
    newContext(
      new Browser.NewContextOptions()
        .setViewportSize(PHONE_W, 664)
        .setIsMobile(true)
        .setHasTouch(true)
    );
    arrange().signInAsAdmin();
    page.route(
      "https://*.tile.openstreetmap.org/**",
      route ->
        route.fulfill(new Route.FulfillOptions().setContentType("image/png").setBodyBytes(TILE))
    );

    open("/explore");
    page.waitForSelector("#map .leaflet-control-zoom-out");
    awaitStyles();
    simulatePhoneAddressBar();

    assertAppShellFitsViewport("/explore inicial", ".explore-tabs");
    assertThat(
      "Lugares se posiciona dentro de #explore-app y no contra el viewport inicial",
      Boolean.TRUE.equals(
        page.evaluate(
          "() => document.querySelector('#explore-app > aside').offsetParent === document.getElementById('explore-app')"
        )
      ),
      is(true)
    );

    page.locator("#map .leaflet-control-zoom-in").click();
    page.locator("#map .leaflet-control-zoom-out").click();
    assertAppShellFitsViewport("/explore tras zoom", ".explore-tabs");

    page.locator("label[for='tab-places']").click();
    Locator placesSheet = page.locator("#explore-app > aside").first();
    page.waitForFunction(
      "() => getComputedStyle(document.querySelector('#explore-app > aside')).visibility === 'visible'"
    );
    assertSheetFlushWithTabs("Lugares", placesSheet, ".explore-tabs");

    Locator search = placesSheet.locator("input[type='text']");
    search.click();
    search.fill("MALBA");
    assertAppShellFitsViewport("/explore al escribir en búsqueda", ".explore-tabs");

    page.locator("label[for='tab-plans']").click();
    Locator plansSheet = page.locator("#plans-aside");
    page.waitForFunction(
      "() => getComputedStyle(document.querySelector('#plans-aside')).visibility === 'visible'"
    );
    assertSheetFlushWithTabs("Planes", plansSheet, ".explore-tabs");

    // Cambios dinámicos de alto (barra del navegador que aparece y se esconde).
    page.setViewportSize(PHONE_W, 764);
    assertAppShellFitsViewport("/explore sin barra del navegador", ".explore-tabs");
    assertSheetFlushWithTabs("Planes sin barra", plansSheet, ".explore-tabs");
    page.setViewportSize(PHONE_W, 664);
    assertAppShellFitsViewport("/explore con barra otra vez", ".explore-tabs");

    open("/admin/places/import");
    page.waitForSelector("#tab-list");
    awaitStyles();
    simulatePhoneAddressBar();
    assertAppShellFitsViewport("/admin/places/import", "[aria-label='Qué ver']");
  }

  /** Simula un navegador móvil donde 100vh mide 100px más que el área visible (100dvh). */
  private void simulatePhoneAddressBar() {
    page.addStyleTag(
      new Page.AddStyleTagOptions()
        .setContent("@layer utilities { .min-h-screen { min-height: calc(100dvh + 100px); } }")
    );
  }

  private void assertAppShellFitsViewport(String where, String tabsSelector) {
    double viewportHeight = ((Number) page.evaluate("() => window.innerHeight")).doubleValue();
    double bodyHeight =
      ((Number) page.evaluate("() => document.body.getBoundingClientRect().height")).doubleValue();
    double scrollTop =
      ((Number) page.evaluate(
          "() => Math.max(document.documentElement.scrollTop, document.body.scrollTop)"
        )).doubleValue();
    BoundingBox navBox = page.locator("body > nav").boundingBox();
    BoundingBox tabsBox = page.locator(tabsSelector).boundingBox();

    assertThat(
      where + ": body no supera el área visible",
      bodyHeight,
      is(lessThanOrEqualTo(viewportHeight + 1.0))
    );
    assertThat(where + ": el documento no scrollea", scrollTop, is(lessThanOrEqualTo(0.5)));
    assertThat(
      where + ": la barra superior queda pegada arriba",
      Math.abs(navBox.y),
      is(lessThanOrEqualTo(1.0))
    );
    assertThat(
      where + ": los botones inferiores entran enteros en pantalla",
      tabsBox.y + tabsBox.height,
      is(lessThanOrEqualTo(viewportHeight + 1.0))
    );
  }

  private void assertSheetFlushWithTabs(String panelName, Locator sheet, String tabsSelector) {
    BoundingBox sheetBox = sheet.boundingBox();
    BoundingBox tabsBox = page.locator(tabsSelector).boundingBox();
    double gap = Math.abs((sheetBox.y + sheetBox.height) - tabsBox.y);
    assertThat(
      panelName + ": nace pegado sobre los botones inferiores",
      gap,
      is(lessThanOrEqualTo(1.5))
    );
  }

  private void assertNoSideScroll(String where) {
    Object ok = page.evaluate(
      "() => document.documentElement.scrollWidth <= window.innerWidth + 1"
    );
    assertThat(where + ": la pagina no debe scrollear de lado", Boolean.TRUE.equals(ok), is(true));
  }

  private void waitForGridColumns(int expected) {
    page.waitForFunction(
      "n => { const g = document.querySelector('[data-feed-grid]'); if (!g) return false;" +
      " return getComputedStyle(g).gridTemplateColumns.split(' ').length === n; }",
      expected
    );
  }

  private int gridColumns() {
    Object columns = page.evaluate(
      "() => { const g = document.querySelector('[data-feed-grid]');" +
      " return g ? getComputedStyle(g).gridTemplateColumns.split(' ').length : -1; }"
    );
    return ((Number) columns).intValue();
  }
}
