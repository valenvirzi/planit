package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.is;

import com.microsoft.playwright.Locator;
import com.valhalla.e2e.views.LoginPage;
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
    // /admin/login y perderia el redirect, que es justo lo que este test verifica.
    page.fill("#email", "carla@unlam.edu.ar");
    page.fill("#password", Arrange.PASSWORD);
    page.click("#btn-login");

    // Termina en la vista publica del mismo plan, ahora con los CTAs de quien no participa: forms
    // que ejecutan join/clone, no links al login.
    page.waitForSelector("button:has-text('Clonar plan')");
    assertThat(page.url(), endsWith(planPath));
    assertThat(page.locator("button:has-text('Unirme al plan')").count(), is(1));
    assertThat(page.locator("a:has-text('Unirme al plan')").count(), is(0));
    assertThat(page.locator("a:has-text('Clonar plan')").count(), is(0));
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
