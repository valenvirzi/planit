package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.is;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.valhalla.e2e.views.LoginPage;
import com.valhalla.e2e.views.PlansPage;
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

  private final String planDate = isoDateIn(30);

  @Test
  void T_PVP_007_sinSesionMuestraLosDatosDelPlanPublico() {
    String planPath = givenAPublicPlan();
    newContext();

    open(planPath);

    String body = page.locator("body").innerText();
    assertThat(body, containsString(PLAN_NAME));
    assertThat(body, containsString(PLAN_DESCRIPTION));
    assertThat(body, containsString(dateLabel(planDate)));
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
    assertThat(body, containsString("participantes"));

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
    newContext(new Browser.NewContextOptions().setViewportSize(390, 844).setHasTouch(true));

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
    assertThat(page.locator("body").innerText(), containsString("0 participantes"));
    page.waitForFunction("() => document.activeElement.matches('[data-return-notice]')");
    page.keyboard().press("Tab");
    assertThat(notice.locator("button:focus").innerText(), is("Unirme al plan"));

    page.keyboard().press("Enter");
    new PlansPage(page).waitForDetailPath();
    assertThat(page.url(), endsWith(planPath.replace("/public", "")));

    open(planPath + "?intent=join");
    assertThat(page.locator("a:has-text('Ver mi plan')").count(), is(1));
    assertThat(notice.count(), is(0));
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
