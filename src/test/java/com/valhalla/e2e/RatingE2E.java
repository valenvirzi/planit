package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * [CAL] Happy path completo de las calificaciones (16-CAL.md, E-01) contra el Jetty real:
 *
 * <ol>
 *   <li>Un plan publico calificado muestra el agregado a un anonimo: una sola fila con la capa
 *       llena del promedio, y su widget de voto nunca existe (AC-05): el CTA es el link al
 *       login con la vuelta a la vista.
 *   <li>Tras loguearse, el visitante vota 5 estrellas con un solo click (auto-submit): el radio
 *       queda preseleccionado y rellena la fila hasta su puntaje (AC-03), el agregado se
 *       actualiza al lado.
 *   <li>Recalificar reemplaza (AC-04): la cantidad de votos no crece.
 * </ol>
 *
 * <p>[CAL] AC-14 suma el recorrido con teclado (E-02) y el voto en un toque (E-03).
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
    assertThat(page.locator(".rating-row strong").innerText(), is("4,0"));
    // el indicador del anonimo pinta el promedio en proporcion: 4/5 = 80% de la capa llena (AC-08)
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
    awaitStyles();
    assertThat("el promedio no se lee como un voto propio", filledStars(), is(0));
    assertThat(page.locator("[data-rating-average]").innerText(), containsString("Promedio"));
    rateFromThisPage(5);
    assertThat(checkedScore(), is("5"));
    assertThat(saved(), is("Guardamos tu calificación: 5 estrellas."));
    assertThat(page.locator("[data-rating-average] strong").innerText(), is("4,5"));
    assertThat(page.locator("body").innerText(), containsString("2 calificaciones"));

    // --- fase 4: recalificar reemplaza la propia (AC-04): misma cantidad, otro valor marcado
    rateFromThisPage(4);
    assertThat(checkedScore(), is("4"));
    assertThat(saved(), is("Cambiaste tu calificación a 4 estrellas."));
    assertThat(page.locator("body").innerText(), containsString("2 calificaciones"));

    // El mouse sobre la segunda no borra el voto: siguen llenas las cuatro, y las dos primeras cambian.
    awaitStyles();
    page.locator(".rating-star-option").nth(1).hover();
    assertThat(filledStars(), is(4));
    assertThat(starColor(0), is(starColor(1)));
    assertThat(starColor(1), is(not(starColor(3))));
  }

  /**
   * [CAL] AC-14: con el teclado, elegir no es votar. Las flechas recorren las estrellas en el orden
   * en que se ven y ninguna sale como voto hasta confirmar con "Calificar" o con Enter.
   */
  @Test
  void T_CAL_022_conElTecladoSoloSeVotaAlConfirmar() {
    givenPublicPlanAndUser();
    List<String> votes = recordVotes();
    awaitStyles();
    assertThat("sin una eleccion no hay nada que confirmar", confirm().isVisible(), is(false));

    page.locator("input[name='score']").first().focus();
    page.keyboard().press("Enter");
    page.keyboard().press("Space");
    page.keyboard().press("ArrowRight");
    page.keyboard().press("ArrowRight");
    assertThat("flecha derecha suma una estrella", checkedScore(), is("3"));
    assertThat("se rellenan las elegidas", filledStars(), is(3));
    assertThat("el foco es el anillo del sitio", focusRing(2), is("solid rgb(102, 129, 252)"));
    assertThat("solo en la enfocada", focusRing(1), is(not("solid rgb(102, 129, 252)")));
    assertThat(confirm().isVisible(), is(true));

    // La recarga es la prueba de que nada quedo guardado, y de paso de que nada salio en vuelo.
    page.reload();
    awaitStyles();
    assertThat(page.locator("input[name='score']:checked").count(), is(0));
    assertThat("elegir con el teclado no vota", votes, is(List.of()));

    page.locator("input[name='score']").first().focus();
    page.keyboard().press("Space");
    page.keyboard().press("ArrowRight");
    page.keyboard().press("Tab");
    awaitReload(() -> page.keyboard().press("Enter"));
    awaitStyles();
    assertThat("un solo voto, el confirmado", votes, is(List.of("2")));
    assertThat(checkedScore(), is("2"));
    assertThat("el voto guardado ya no pide confirmacion", confirm().isVisible(), is(false));

    // Enter sobre la estrella guardada no repite el voto; sobre otra, lo cambia.
    page.locator("input[name='score']:checked").focus();
    page.keyboard().press("Enter");
    page.keyboard().press("ArrowRight");
    awaitReload(() -> page.keyboard().press("Enter"));
    assertThat(votes, is(List.of("2", "3")));
    assertThat(checkedScore(), is("3"));
    assertThat(page.locator("body").innerText(), containsString("1 calificación"));
  }

  /** [CAL] AC-01: con el dedo se vota en un paso, y un doble click es un solo voto. */
  @Test
  void T_CAL_023_unToqueVotaEnUnPasoYElDobleClickNoVotaDosVeces() {
    String publicPath = givenPublicPlanAndUser();
    List<String> votes = recordVotes();
    awaitStyles();

    awaitReload(() -> page.locator(".rating-star-option").nth(3).dblclick());
    awaitStyles();
    assertThat("el doble click es un voto", votes, is(List.of("4")));
    page.locator(".rating-star-option").nth(3).click();
    page.reload();
    assertThat("tocar la estrella guardada no la repite", votes, is(List.of("4")));

    newContext(
      new Browser.NewContextOptions().setViewportSize(390, 844).setHasTouch(true).setIsMobile(true)
    );
    arrange().signInAsAdmin();
    open(publicPath);
    awaitStyles();
    List<String> touchVotes = recordVotes();
    awaitReload(() -> page.locator(".rating-star-option").nth(1).tap());
    assertThat(touchVotes, is(List.of("2")));
    assertThat(checkedScore(), is("2"));
  }

  /** [CAL] AC-15: sin JavaScript también se vota, y la página vuelve en la confirmación. */
  @Test
  void T_CAL_026_sinJavaScriptElVotoSeConfirmaALaVista() {
    String publicPath = givenPublicPlanAndUser();
    String session = page.context().storageState();
    newContext(
      new Browser.NewContextOptions()
        .setViewportSize(390, 844)
        .setJavaScriptEnabled(false)
        .setStorageState(session)
    );
    open(publicPath);

    page.locator("input[name='score']").nth(1).check();
    confirm().click();

    page.waitForURL("**/public#rating-saved");
    assertThat(saved(), is("Guardamos tu calificación: 2 estrellas."));
    com.microsoft.playwright.assertions.PlaywrightAssertions
      .assertThat(page.locator("#rating-saved"))
      .isInViewport();
  }

  private String saved() {
    return page.locator("#rating-saved").innerText();
  }

  /** Los puntajes que la pagina actual manda al servidor, en orden. */
  private List<String> recordVotes() {
    List<String> votes = new ArrayList<>();
    page.onRequest(request -> {
      if ("POST".equals(request.method()) && request.url().endsWith("/ratings")) {
        votes.add(request.postData().replaceAll(".*score=", ""));
      }
    });
    return votes;
  }

  private Locator confirm() {
    return page.locator("[data-rating-submit]");
  }

  /**
   * Hace la accion que envia el voto y espera la pagina siguiente. La URL es la misma antes y
   * despues, asi que lo que se espera es que ya no este la marca que se deja en la actual.
   */
  private void awaitReload(Runnable vote) {
    page.evaluate("() => { window.beforeVote = true; }");
    vote.run();
    page.waitForFunction("() => !window.beforeVote && document.readyState === 'complete'");
  }

  /** Cuantas estrellas se ven solidas; las vacias son solo contorno. */
  private int filledStars() {
    Object filled = page
      .locator(".rating-star svg")
      .evaluateAll("stars => stars.filter(s => getComputedStyle(s).fill !== 'none').length");
    return ((Number) filled).intValue();
  }

  /** El color de una estrella, una vez que termino de cambiar. */
  private String starColor(int index) {
    page.waitForFunction(
      "() => document.getAnimations().every(animation => animation.playState !== 'running')"
    );
    return (String) page
      .locator(".rating-star")
      .nth(index)
      .evaluate("star => getComputedStyle(star).color");
  }

  /** El contorno que dibuja el foco sobre una estrella. */
  private String focusRing(int index) {
    return (String) page
      .locator(".rating-star-option")
      .nth(index)
      .evaluate(
        "star => { const ring = getComputedStyle(star, '::after');" +
        " return ring.outlineStyle + ' ' + ring.outlineColor; }"
      );
  }

  /**
   * Vota con un solo click en la estrella, que ya envia el form. La espera es el radio
   * re-renderizado marcado en la respuesta del POST (AC-03).
   */
  private void rateFromThisPage(int stars) {
    page.locator(".rating-star-option").nth(stars - 1).click();
    page.waitForSelector("input[name='score'][value='" + stars + "']:checked");
  }

  /** El puntaje del radio marcado en la fila del widget. */
  private String checkedScore() {
    return page.locator("input[name='score']:checked").getAttribute("value");
  }

  /** El porcentaje de la capa llena parseado del inline style (AC-08). */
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
