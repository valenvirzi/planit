package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.BoundingBox;
import com.valhalla.e2e.views.LoginPage;
import com.valhalla.e2e.views.PlansPage;
import java.util.List;
import java.util.regex.Pattern;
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

  private static final String ADMIN_PASSWORD = "password";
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
    assertThat(page.locator("[data-plan-when]").innerText(), is(dayInWords(planDate) + " · 10:00"));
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
    // Cada pin se llama como su parada en la lista, con el mismo número.
    List<String> stopNames = page.locator("[data-plan-stop-head] > p:first-child").allInnerTexts();
    assertThat(stopNames.size(), is(2));
    for (int i = 0; i < stopNames.size(); i++) {
      String pinName = "Parada " + (i + 1) + ": " + stopNames.get(i).trim();
      assertThat(
        pinName,
        page
          .getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(pinName).setExact(true))
          .count(),
        is(1)
      );
    }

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
    new MapTouch(page, "#plan-map").assertOneFingerScrollsThePageAndTwoMoveTheMap();
  }

  /** Los botones de zoom van encima del globo: si los pisa, no se lee ni se toca. */
  @Test
  void T_PVP_028_enUnTelefonoElGloboDelMapaEntraAlLadoDelZoom() {
    String planPath = givenAPublicPlan();
    newPhone(320, 568);
    open(planPath);
    awaitStyles();

    Locator pins = page.locator("#plan-map .custom-map-icon.in-itinerary");
    for (int i = 0; i < pins.count(); i++) {
      // Con el teclado: dos paradas cercanas se tapan y un toque podría abrir la otra.
      page.locator("#plan-map .leaflet-marker-icon").nth(i).press("Enter");
      page.waitForFunction(
        """
        () => {
          const popups = document.querySelectorAll('.leaflet-popup-content-wrapper');
          if (popups.length !== 1) return false;
          const box = popups[0].getBoundingClientRect();
          const map = document.querySelector('#plan-map').getBoundingClientRect();
          const zoom = document.querySelector('.leaflet-control-zoom').getBoundingClientRect();
          return box.left >= zoom.right && box.right <= map.right && box.top >= map.top;
        }
        """
      );
    }
  }

  @Test
  void T_PVP_023_laBarraDelCelularSumaAlPlanAQuienTieneSesion() {
    String planPath = givenAPublicPlan();
    newPhone(390, PHONE_HEIGHT);
    arrange().registerUser("Carla", "Perez", "carla@unlam.edu.ar");
    open(planPath);
    awaitStyles();

    assertThat(bottomOf(ACTIONS), is((double) PHONE_HEIGHT));
    // Dos toques seguidos son un solo pedido: la respuesta es la de quien recién se suma.
    page.locator(ACTIONS + " button:has-text('Unirme al plan')").dblclick();
    new PlansPage(page).waitForDetailPath();
    assertThat(page.locator(".planit-toast").innerText(), containsString("Te uniste al plan."));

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
    page.waitForFunction("() => document.activeElement.id === 'rating-saved'");
    assertThat(
      page.locator("#rating-saved").innerText(),
      is("Guardamos tu calificación: 5 estrellas.")
    );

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

  /** La sesion que se cerro desde otro dispositivo no deja a nadie mirando el plan sin saberlo. */
  @Test
  void T_PVP_029_elPlanAvisaUnaVezQueLaSesionSeCerro() {
    String planPath = givenAPublicPlan();
    newPhone(390, PHONE_HEIGHT);
    arrange().signInAsAdmin();
    Page phone = page;
    newContext();
    arrange().signInAsAdmin();
    open("/profile/change-password");
    for (String field : List.of("#currentPassword", "#newPassword", "#confirmPassword")) {
      page.fill(field, ADMIN_PASSWORD);
    }
    page.click("main form button[type='submit']");
    page.waitForURL(Pattern.compile(".*/profile/[0-9a-f-]{36}.*"));

    page = phone;
    open(planPath);
    awaitStyles();
    Locator notice = page.locator("#session-closed");
    page.waitForFunction("() => document.activeElement?.id === 'session-closed'");
    assertThat(notice.innerText(), containsString("Tu sesión se cerró"));
    assertThat(bottomOf("#session-closed"), lessThanOrEqualTo(topOf(ACTIONS)));

    notice.locator("a").click();
    page.waitForSelector("#btn-login");
    page.fill("#email", "test@unlam.edu.ar");
    page.fill("#password", ADMIN_PASSWORD);
    page.click("#btn-login");
    page.waitForURL("**" + planPath);
    assertThat(notice.count(), is(0));
  }

  /** En dos columnas las acciones van despues del texto, y acompañan recien al bajar. */
  @Test
  void T_PVP_030_enComputadoraLasAccionesNoTapanNada() {
    arrange().signInAsAdmin();
    String planPath =
      "/plans/" +
      arrange()
        .createPlan(
          PlanDraft
            .named(PLAN_NAME)
            .describedAs("Una descripcion larga del plan. ".repeat(12))
            .on(planDate)
            .published()
            .withStops(8)
        ) +
      "/public";
    for (boolean signedIn : List.of(false, true)) {
      newContext();
      if (signedIn) arrange().registerUser("Carla", "Perez", "carla@unlam.edu.ar");
      for (String query : signedIn ? List.of("", "?intent=join") : List.of("")) {
        for (int[] size : List.of(
          new int[] { 1440, 900 },
          new int[] { 1280, 720 },
          new int[] { 1024, 768 }
        )) {
          page.setViewportSize(size[0], size[1]);
          open(planPath + query);
          awaitStyles();
          awaitLayout();
          assertThat(size[0] + "x" + size[1] + query, textBehindTheActions(), is(List.of()));
        }
      }
      open(planPath);
      page.setViewportSize(1280, 720);
      awaitStyles();
      page.evaluate("() => window.scrollTo(0, document.documentElement.scrollHeight)");
      awaitLayout();
      assertThat("a mano mientras se recorre", topOf(ACTIONS), greaterThan(0.0));
      assertThat(bottomOf(ACTIONS), lessThanOrEqualTo(720.0));
    }
  }

  private Object textBehindTheActions() {
    return page.evaluate(
      """
      () => {
        const actions = document.querySelector('[data-plan-actions]');
        const bar = actions.getBoundingClientRect();
        return [...document.querySelectorAll('main :is(h1, h2, h3, p, a, button, label)')]
          .filter((el) => !actions.contains(el) && el.offsetParent && !el.closest('.sr-only'))
          .filter((el) => {
            const box = el.getBoundingClientRect();
            return box.width > 0 && box.left < bar.right - 1 && box.right > bar.left + 1
              && box.top < bar.bottom - 1 && box.bottom > bar.top + 1;
          })
          .map((el) => el.textContent.trim());
      }
      """
    );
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
