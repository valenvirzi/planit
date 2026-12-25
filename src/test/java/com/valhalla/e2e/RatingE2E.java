package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;

/**
 * [CAL] Happy path completo de las calificaciones (16-CAL.md, E-01) contra el Jetty real:
 *
 * <ol>
 *   <li>Un plan publico calificado muestra el agregado a un anonimo: una sola fila con la capa
 *       amarilla del promedio, y su widget de voto nunca existe (AC-05): el CTA es el link al
 *       login con la vuelta a la vista.
 *   <li>Tras loguearse, el visitante vota 5 estrellas con un solo click (auto-submit): el radio
 *       queda preseleccionado y rellena la fila hasta su puntaje (AC-03), el agregado se
 *       actualiza al lado.
 *   <li>Recalificar reemplaza (AC-04): la cantidad de votos no crece.
 * </ol>
 *
 * <p>E2eBase limpia la base antes de cada test. El arrange crea el plan publico como admin y un
 * usuario normal que sera la sesion de la fase de voto; la calificacion semilla la deja la propia sesion admin.
 */
public class RatingE2E extends E2eBase {

  private static final String VOTER_EMAIL = "votante@unlam.edu.ar";

  @Test
  void T_CAL_021_elAnonimoVeElPromedioYElLogueadoVotaYRecalifica() {
    // --- arrange: plan publico (admin) + usuario normal para la fase de voto.
    String publicPath = givenPublicPlanAndUser();

    // --- fase 1: la sesion admin califica 4 en la vista publica (el admin es usuario igual)
    rateFromThisPage(4);
    assertThat(checkedScore(), is("4"));
    assertThat(page.locator("body").innerText(), containsString("1 calificación"));

    // --- fase 2: un anonimo ve el agregado pero nunca el widget de voto (AC-05)
    newContext();
    open(publicPath);
    assertThat(page.locator("body").innerText(), containsString("1 calificación"));
    assertThat(page.locator("button:has-text('Calificar')").count(), is(0));
    // el indicador del anonimo pinta el promedio en proporcion: 4/5 = 80% de la capa amarilla (AC-08)
    assertThat(fillPercent(), is(80.0));

    // el soft gate del anonimo: la misma fila envuelta en el link al login, conservando la vuelta
    page.locator("a.rating-widget-anon").click();
    page.waitForSelector("input[type='email']");
    assertThat(page.url(), containsString("/auth/login?redirect="));

    // --- fase 3: logueado, vota 5 estrellas; el agregado pasa a 4.5 con 2 votos
    page.fill("#email", VOTER_EMAIL);
    page.fill("#password", Arrange.PASSWORD);
    page.click("#btn-login");
    // el redirect devolvio el flujo a la vista publica del plan (mismo patron que [PVP]):
    // aca el widget son radios, no el boton de submit fijo
    page.waitForSelector(".rating-widget");
    rateFromThisPage(5);
    assertThat(checkedScore(), is("5"));
    assertThat(page.locator("body").innerText(), containsString("2 calificaciones"));

    // --- fase 4: recalificar reemplaza la propia (AC-04): misma cantidad, otro valor marcado
    rateFromThisPage(4);
    assertThat(checkedScore(), is("4"));
    assertThat(page.locator("body").innerText(), containsString("2 calificaciones"));
  }

  /**
   * Vota con un solo click: el DOM del radio-group esta invertido (5..1, el combinator ~ rellena
   * hasta la elegida), y el change del radio ya envia el form por el auto-submit del widget.
   * La espera es el radio re-renderizado marcado en la respuesta del POST (AC-03).
   */
  private void rateFromThisPage(int stars) {
    page.locator(".rating-star-option").nth(5 - stars).click();
    page.waitForSelector("input[name='score'][value='" + stars + "']:checked");
  }

  /** El puntaje del radio marcado en la fila del widget. */
  private String checkedScore() {
    return page.locator("input[name='score']:checked").getAttribute("value");
  }

  /** El porcentaje de la capa amarilla parseado del inline style (AC-08). */
  private double fillPercent() {
    String style = page.locator("span.rating-stars-fill").getAttribute("style");
    int at = style.indexOf("width:");
    String value = style.substring(at + "width:".length()).replace("%", "").trim();
    return Double.parseDouble(value);
  }

  /**
   * Crea el plan publico (admin) y al votante, y deja la sesion admin en la vista publica, lista
   * para la fase 1. Devuelve la ruta publica del plan.
   */
  private String givenPublicPlanAndUser() {
    arrange().registerUser("Votante", "E2e", VOTER_EMAIL);
    newContext();
    arrange().signInAsAdmin();
    String planId = arrange().createPlan(PlanDraft.named("Plan calificable E2E").published());
    String publicPath = "/plans/" + planId + "/public";
    open(publicPath);
    return publicPath;
  }
}
