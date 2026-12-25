package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.BoundingBox;
import com.valhalla.e2e.views.LoginPage;
import com.valhalla.e2e.views.PlansPage;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Browser coverage of the public plan view: anyone can open it and see the plan data, and a
 * signed-in visitor who is not participating gets the join and clone CTAs.
 *
 * <p>E2eBase wipes the database before every test, so each test creates its own public plan and
 * then either visits it anonymously or signs in as a fresh non-participant user.
 */
public class PublicPlanViewE2E extends E2eBase {

  private static final String PLAN_NAME = "Viaje publico E2E";
  private static final String PLAN_DESCRIPTION = "Un plan para compartir por link";

  private static final int PHONE_HEIGHT = 844;
  private static final String ACTIONS = "[data-plan-actions]";

  private final String planDate = isoDateIn(30);

  @Test
  void T_PVP_007_sinSesionMuestraLosDatosDelPlanPublico() {
    String planPath = givenAPublicPlan();
    newContext();

    open(planPath);

    String body = page.locator("body").innerText();
    assertThat(body, containsString(PLAN_NAME));
    assertThat(body, containsString(PLAN_DESCRIPTION));
    assertThat(page.locator("[data-plan-when]").innerText(), is(whenLabel(planDate) + " · 10:00"));
    assertThat(page.locator("ol li").count() > 0, is(true));

    // El mapa del itinerario se renderiza con los tiles de OpenStreetMap y marcadores con el
    // estilo del detalle (13-PVP): circulo por categoria, numerado por parada y con la clase
    // in-itinerary (borde amarillo). Con las dos paradas del plan hay linea de itinerario.
    Locator map = page.locator("#plan-map");
    assertThat(map.isVisible(), is(true));
    page.waitForSelector("#plan-map .leaflet-marker-icon");
    assertThat(page.locator("#plan-map .leaflet-tile").count() > 0, is(true));
    assertThat(page.locator("#plan-map .custom-map-icon.in-itinerary").count(), is(2));
    assertThat(
      page.locator("#plan-map .custom-map-icon.in-itinerary").first().innerText(),
      is("1")
    );
    assertThat(page.locator("#plan-map path.leaflet-interactive").count() > 0, is(true));

    // La cabecera firma el plan y dice cuanta gente lo acompana.
    assertThat(body, containsString("Creado por"));
    assertThat(body, containsString("1 participante"));
    // Las dos paradas van juntas en el dia que ya dice el encabezado: solo se lee el traslado.
    assertThat(page.locator("[data-plan-leg]").count(), is(1));
    assertThat(page.locator("[data-plan-day]").count(), is(0));

    // El anonimo ve los MISMOS CTAs que el logueado, pero como links al login con la
    // vuelta al plan: no ejecutan join/clone directamente.
    assertThat(page.locator("a:has-text('Unirme al plan')").count(), is(1));
    assertThat(page.locator("a:has-text('Clonar plan')").count(), is(1));
    assertThat(page.locator("button:has-text('Unirme al plan')").count(), is(0));
    assertThat(page.locator("button:has-text('Clonar plan')").count(), is(0));
    assertThat(
      page.locator("a:has-text('Unirme al plan')").getAttribute("href"),
      containsString("/auth/login?redirect=")
    );
  }

  @Test
  void T_PVP_007_elCtaAnonimoLlevaAlLoginYVuelveAlPlanConUnirseYClonar() {
    String planPath = givenAPublicPlan();
    newContext();
    arrange().registerUser("Carla", "Perez", "carla@unlam.edu.ar");
    newContext();

    open(planPath);
    page.locator("a:has-text('Clonar plan')").click();

    // Aterriza en el login conservando a donde volver.
    page.waitForSelector("input[type='email']");
    assertThat(page.url(), containsString("/auth/login?redirect="));

    // Se rellena el form YA CARGADO (el que abrio el CTA): new LoginPage(page) navega a
    // /admin/login y perderia el redirect, que es justo lo que este test verifica. El primer
    // intento falla: el destino, que trae su propio query string, tiene que llegar entero.
    page.fill("#email", "carla@unlam.edu.ar");
    page.fill("#password", "otra-clave");
    page.click("#btn-login");
    page.waitForSelector("p.alert-danger");
    assertThat(page.locator("#plan-notice").innerText(), containsString("clonar " + PLAN_NAME));
    page.fill("#email", "carla@unlam.edu.ar");
    page.fill("#password", Arrange.PASSWORD);
    page.click("#btn-login");

    // Termina en la vista publica del mismo plan, que ofrece terminar de clonarlo, ahora con los
    // CTAs de quien no participa: forms que ejecutan join/clone, no links al login.
    page.waitForSelector("button:has-text('Clonar plan')");
    assertThat(page.url(), endsWith(planPath + "?intent=clone"));
    assertThat(
      page.locator("[data-return-notice]").innerText(),
      containsString("¿Querés clonar este plan?")
    );
    assertThat(page.locator("button:has-text('Clonar plan')").count(), is(1));
    assertThat(page.locator("button:has-text('Unirme al plan')").count(), is(1));
    assertThat(page.locator("a:has-text('Unirme al plan')").count(), is(0));
    assertThat(page.locator("a:has-text('Clonar plan')").count(), is(0));
  }

  /**
   * El camino de quien recibe el link en el celular y no tiene cuenta: elige unirse, se registra
   * (con un error en el medio) y vuelve al plan, que le ofrece terminar lo que habia elegido.
   */
  @Test
  void T_PVP_008_quienRecibeElLinkCreaLaCuentaYSeSumaAlPlan() {
    String planPath = givenAPublicPlan();
    newPhone(390, PHONE_HEIGHT);

    open(planPath);
    page.locator("main a:has-text('Unirme al plan')").click();
    page.locator("main a:has-text('Registrate acá')").click();

    page.waitForSelector("#btn-register");
    assertThat(page.locator("#plan-notice").innerText(), containsString("sumarte a " + PLAN_NAME));
    register("otra-clave");
    page.waitForSelector("#confirmPassword-error");
    assertThat(page.locator("#plan-notice").innerText(), containsString("sumarte a " + PLAN_NAME));
    register(Arrange.PASSWORD);

    // Vuelve al plan con el aviso enfocado y sin haberse sumado: eso lo decide el boton.
    Locator notice = page.locator("[data-return-notice]");
    notice.waitFor();
    assertThat(page.url(), endsWith(planPath + "?intent=join"));
    assertThat(notice.innerText(), containsString("¿Te sumás a este plan?"));
    assertThat(page.locator("body").innerText(), containsString("1 participante"));
    page.waitForFunction("() => document.activeElement.matches('[data-return-notice]')");
    page.keyboard().press("Tab");
    assertThat(notice.locator("button:focus").innerText(), is("Unirme al plan"));

    page.keyboard().press("Enter");
    new PlansPage(page).waitForDetailPath();
    assertThat(page.url(), endsWith(planPath.replace("/public", "")));

    open(planPath + "?intent=join");
    assertThat(page.locator("a:has-text('Abrir el plan')").count(), is(1));
    assertThat(notice.count(), is(0));
  }

  /**
   * Quien abre el link en el celular ve la primera parada sin desplazarse, con cualquier titulo y
   * descripcion, y la barra de acciones al pie sin taparla.
   */
  @Test
  void T_PVP_020_enCelularLaPrimeraParadaSeVeSinDesplazarse() {
    arrange().signInAsAdmin();
    PlanDraft wordy = PlanDraft
      .named(
        "Una salida larga por museos, parques, librerías y bares de Palermo, Recoleta y Retiro"
      )
      .describedAs("Llevar abrigo y agua, que la vuelta es de noche. ".repeat(20))
      .startingAt("21:30")
      .published()
      .withStops(3);
    String planPath = "/plans/" + arrange().createPlan(wordy) + "/public";

    // Empieza de noche y sigue al dia siguiente: la primera parada va debajo del titulo del dia.
    newPhone(390, PHONE_HEIGHT);
    open(planPath);
    assertThat(page.locator("[data-plan-day]").count(), greaterThan(1));
    assertFirstStopIsOnTheFirstScreen();
    assertThat("la barra queda al pie", bottomOf(ACTIONS), is((double) PHONE_HEIGHT));

    arrange().registerUser("Carla", "Perez", "carla@unlam.edu.ar");
    open(planPath);
    assertFirstStopIsOnTheFirstScreen();
    assertThat("la barra queda al pie", bottomOf(ACTIONS), is((double) PHONE_HEIGHT));

    // De vuelta del login el aviso ya trae el boton: la otra accion espera al final de la pagina.
    open(planPath + "?intent=join");
    page.locator("[data-return-notice]").waitFor();
    assertFirstStopIsOnTheFirstScreen();
    assertThat(bottomOf(ACTIONS), greaterThan((double) PHONE_HEIGHT));
    assertThat(page.locator("button:has-text('Unirme al plan')").count(), is(1));
  }

  /** Se lee, se ve y se recorre con Tab en el mismo orden, y la barra no tapa el final. */
  @Test
  void T_PVP_021_enCelularElOrdenEsParadasMapaElRestoYLasAcciones() {
    String planPath = givenAPublicPlan();
    newPhone(320, 568);
    open(planPath);
    awaitStyles();

    page.evaluate("() => window.scrollTo(0, document.documentElement.scrollHeight)");
    awaitLayout();
    List<Double> tops = List
      .of("main h1", "main ol li", "#plan-map", "#about-heading", "#guest-heading", ACTIONS)
      .stream()
      .map(selector -> page.locator(selector).first().boundingBox().y)
      .toList();
    assertThat(tops, is(tops.stream().sorted().toList()));
    assertThat(bottomOf("[data-guest-note]"), lessThanOrEqualTo(topOf(ACTIONS)));
    assertThat(
      "sin desplazamiento horizontal",
      page.evaluate("() => document.documentElement.scrollWidth <= window.innerWidth"),
      is(true)
    );

    page.locator("[data-print-plan]").focus();
    page.keyboard().press("Tab");
    assertThat(page.locator("[data-guest-note] a:focus").innerText(), is("Crear cuenta gratis"));
    page.keyboard().press("Tab");
    assertThat(page.locator(ACTIONS + " a:focus").innerText().trim(), is("Unirme al plan"));

    // Con poca altura (celular apaisado) la barra no se fija: se comeria el recorrido.
    page.setViewportSize(844, 390);
    page.evaluate("() => window.scrollTo(0, 0)");
    awaitLayout();
    assertThat(topOf(ACTIONS), greaterThan(390.0));
  }

  @Test
  void T_PVP_022_unDedoSobreElMapaDesplazaLaPaginaYDosMuevenElMapa() {
    String planPath = givenAPublicPlan();
    newPhone(390, PHONE_HEIGHT);
    open(planPath);
    awaitStyles();
    page.waitForSelector("#plan-map .leaflet-marker-icon");
    page
      .locator("#plan-map")
      .evaluate("map => map.scrollIntoView({ block: 'center', behavior: 'instant' })");
    awaitLayout();
    CDPSession hand = context.newCDPSession(page);
    BoundingBox map = page.locator("#plan-map").boundingBox();
    double x = map.x + map.width / 2;
    double y = map.y + map.height / 2;

    double scrollBefore = scrollY();
    double pinBefore = pinInsideTheMap();
    touch(hand, "touchStart", x, y);
    for (int step = 1; step <= 10; step++) {
      touch(hand, "touchMove", x, y + step * 12);
    }
    touch(hand, "touchEnd");
    page.waitForFunction("before => window.scrollY < before - 60", scrollBefore);
    awaitScrollEnd();
    assertThat("un dedo no mueve el mapa", pinInsideTheMap(), is(pinBefore));

    page
      .locator("#plan-map")
      .evaluate("map => map.scrollIntoView({ block: 'center', behavior: 'instant' })");
    awaitLayout();
    awaitScrollEnd();
    scrollBefore = scrollY();
    page.evaluate(
      "() => { window.scrolls = [];" +
      " document.addEventListener('touchmove', (event) => window.scrolls.push(" +
      " `${event.touches.length} dedos, y ${window.scrollY}, cancelable ${event.cancelable}`)); }"
    );
    touch(hand, "touchStart", x - 40, y, x + 40, y);
    for (int step = 1; step <= 10; step++) {
      touch(hand, "touchMove", x - 40, y + step * 6, x + 40, y + step * 6);
      awaitLayout();
    }
    touch(hand, "touchEnd");
    awaitLayout();
    assertThat("dos dedos mueven el mapa", pinInsideTheMap(), greaterThan(pinBefore + 30));
    assertThat(
      "dos dedos no desplazan la pagina: " + page.evaluate("() => window.scrolls.join(' | ')"),
      scrollY(),
      is(scrollBefore)
    );
  }

  @Test
  void T_PVP_023_laBarraDelCelularSumaAlPlanAQuienTieneSesion() {
    String planPath = givenAPublicPlan();
    newPhone(390, PHONE_HEIGHT);
    arrange().registerUser("Carla", "Perez", "carla@unlam.edu.ar");
    open(planPath);
    awaitStyles();

    assertThat(bottomOf(ACTIONS), is((double) PHONE_HEIGHT));
    page.locator(ACTIONS + " button:has-text('Unirme al plan')").tap();
    new PlansPage(page).waitForDetailPath();

    open(planPath);
    awaitStyles();
    assertThat(bottomOf(ACTIONS), is((double) PHONE_HEIGHT));
    assertThat(page.locator(ACTIONS + " p").innerText(), is("Ya participás"));
    assertThat(page.locator(ACTIONS + " a").innerText().trim(), is("Abrir el plan"));
  }

  /** Votar recarga la pagina, y la calificacion esta debajo del recorrido: hay que volver a ella. */
  @Test
  void T_PVP_024_alVotarEnCelularSeVuelveALaCalificacion() {
    String planPath = givenAPublicPlan();
    newPhone(390, PHONE_HEIGHT);
    arrange().registerUser("Carla", "Perez", "carla@unlam.edu.ar");
    open(planPath);
    awaitStyles();

    page.locator(".rating-star-option").last().click();
    page.waitForSelector("input[name='score'][value='5']:checked");
    waitForRatingInView();

    open(planPath);
    awaitStyles();
    awaitLayout();
    assertThat("solo al volver de votar", scrollY(), is(0.0));
  }

  /** Con el teclado, elegir estrellas todavia no es votar: recien al confirmar se vuelve a ellas. */
  @Test
  void T_PVP_027_elegirConElTecladoSinConfirmarNoMueveLaPagina() {
    String planPath = givenAPublicPlan();
    newPhone(390, PHONE_HEIGHT);
    arrange().registerUser("Carla", "Perez", "carla@unlam.edu.ar");
    open(planPath);
    awaitStyles();

    page.locator("input[name='score']").first().focus();
    page.keyboard().press("Space");
    page.keyboard().press("ArrowRight");
    // Por otra pagina y no con una recarga: ahi Chrome repone el scroll y taparia el salto.
    open("/for-you");
    open(planPath);
    awaitStyles();
    awaitLayout();
    assertThat("sin votar, el plan abre arriba", scrollY(), is(0.0));

    page.locator("input[name='score']").first().focus();
    page.keyboard().press("Space");
    page.keyboard().press("ArrowRight");
    page.evaluate("() => window.scrollTo(0, 0)");
    page.keyboard().press("Enter");
    page.waitForSelector("input[name='score'][value='2'][checked]");
    waitForRatingInView();
  }

  private void waitForRatingInView() {
    page.waitForFunction(
      "() => { const box = document.querySelector('[data-plan-rating]').getBoundingClientRect();" +
      " return box.top > 0 && box.bottom < window.innerHeight; }"
    );
  }

  private void newPhone(int width, int height) {
    newContext(
      new Browser.NewContextOptions()
        .setViewportSize(width, height)
        .setIsMobile(true)
        .setHasTouch(true)
    );
  }

  private void assertFirstStopIsOnTheFirstScreen() {
    awaitStyles();
    awaitLayout();
    double barTop = Math.min(topOf(ACTIONS), PHONE_HEIGHT);
    assertThat(scrollY(), is(0.0));
    assertThat(bottomOf("main ol li"), lessThanOrEqualTo(barTop));
  }

  private double topOf(String selector) {
    return page.locator(selector).first().boundingBox().y;
  }

  private double bottomOf(String selector) {
    BoundingBox box = page.locator(selector).first().boundingBox();
    return box.y + box.height;
  }

  private double scrollY() {
    return ((Number) page.evaluate("() => window.scrollY")).doubleValue();
  }

  /** Al soltar el dedo el navegador puede seguir desplazando la pagina unos cuadros mas. */
  private void awaitScrollEnd() {
    page.evaluate(
      "() => new Promise((done) => { let last = window.scrollY; let still = 0;" +
      " const check = () => { still = window.scrollY === last ? still + 1 : 0; last = window.scrollY;" +
      " if (still >= 15) done(); else requestAnimationFrame(check); };" +
      " requestAnimationFrame(check); })"
    );
  }

  /**
   * Alto del primer pin dentro del mapa: cambia si se mueve el mapa, no si se desplaza la pagina.
   * Los dos bordes se leen juntos, porque despues de soltar el dedo la pagina sigue desplazandose.
   */
  private double pinInsideTheMap() {
    Object offset = page.evaluate(
      "() => { const top = (selector) => document.querySelector(selector).getBoundingClientRect().top;" +
      " return Math.round(top('#plan-map .leaflet-marker-icon') - top('#plan-map')); }"
    );
    return ((Number) offset).doubleValue();
  }

  /** Un toque de verdad, con un punto (x, y) por dedo: el navegador aplica sus reglas de scroll. */
  private static void touch(CDPSession hand, String type, double... coordinates) {
    JsonArray points = new JsonArray();
    for (int finger = 0; finger < coordinates.length / 2; finger++) {
      JsonObject point = new JsonObject();
      point.addProperty("x", coordinates[2 * finger]);
      point.addProperty("y", coordinates[2 * finger + 1]);
      point.addProperty("id", finger);
      points.add(point);
    }
    JsonObject event = new JsonObject();
    event.addProperty("type", type);
    event.add("touchPoints", points);
    hand.send("Input.dispatchTouchEvent", event);
  }

  /** "Lunes 4 de enero", y con el año cuando no es el corriente. */
  private static String whenLabel(String isoDate) {
    LocalDate date = LocalDate.parse(isoDate);
    String pattern = date.getYear() == LocalDate.now().getYear()
      ? "EEEE d 'de' MMMM"
      : "EEEE d 'de' MMMM 'de' yyyy";
    String label = date.format(
      DateTimeFormatter.ofPattern(pattern, Locale.forLanguageTag("es-AR"))
    );
    return label.substring(0, 1).toUpperCase(Locale.ROOT) + label.substring(1);
  }

  private void register(String confirmation) {
    page.fill("#firstName", "Rita");
    page.fill("#lastName", "Perez");
    page.fill("#email", "rita@unlam.edu.ar");
    page.fill("#password", Arrange.PASSWORD);
    page.fill("#confirmPassword", confirmation);
    page.click("#btn-register");
  }

  /** The admin owns a public plan with two stops, the minimum that draws the itinerary line. */
  private String givenAPublicPlan() {
    arrange().signInAsAdmin();
    PlanDraft draft = PlanDraft
      .named(PLAN_NAME)
      .describedAs(PLAN_DESCRIPTION)
      .on(planDate)
      .published()
      .withStops(2);
    return "/plans/" + arrange().createPlan(draft) + "/public";
  }
}
