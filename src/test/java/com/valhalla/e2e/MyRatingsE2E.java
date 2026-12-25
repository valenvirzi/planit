package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Locator;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * [MYRAT] Browser coverage de "Mis calificaciones" (docs/specs/26-MYRAT.md, T-MYRAT-005) contra el
 * Jetty real: un usuario normal califica un plan publico desde su vista publica y la calificacion
 * aparece en {@code #my-ratings} de su perfil, con sus estrellas, el agregado global y el link a
 * esa misma vista publica. La entrada del menu (T-MYRAT-006) se cubre con las demas en {@link
 * ProfileViewE2E}.
 *
 * <p>El arrange es el de [MARK]: el admin crea el plan publico y despues un contexto nuevo registra
 * al usuario normal, porque el caso que importa es el de un tercero que califica un plan ajeno.
 */
public class MyRatingsE2E extends E2eBase {

  private static final String PLAN_NAME = "Plan calificado E2E";

  @Test
  void T_MYRAT_005_aRatingGivenInThePublicViewShowsUpInTheOwnProfile() {
    arrange().signInAsAdmin();
    String planId = arrange().createPlan(PlanDraft.named(PLAN_NAME).published());
    newContext();
    arrange().registerUser("Carla", "Calificadora", "calificador@unlam.edu.ar");

    // --- califica 4 estrellas desde la vista publica del plan (el usuario no es miembro)
    open("/plans/" + planId + "/public");
    rateFromThisPage(4);

    // --- el perfil propio lista la calificacion recien dada
    open("/profile");
    page.waitForURL(Pattern.compile(".*/profile/[0-9a-f-]{36}.*"));
    page.waitForSelector("#my-ratings");

    assertThat(page.locator("#my-ratings [data-my-ratings-count]")).hasText("1");
    Locator row = page.locator("#my-ratings [data-my-rating-row]");
    assertThat(row).hasCount(1);
    assertThat(row).containsText(PLAN_NAME);

    // No es miembro: el link cae en la vista publica, no en el detalle privado.
    assertThat(row.locator("a")).hasAttribute("href", "/plans/" + planId + "/public");

    // Las estrellas propias son las que dio, y el agregado global es el de la unica calificacion.
    assertEquals("Tu calificación: 4 de 5", ownStarsLabel(row));
    String global = row.locator("[role='img']").nth(1).getAttribute("aria-label");
    assertTrue(global.startsWith("Puntuación 4"), global);
    assertTrue(global.contains("con 1 calificación"), global);
    assertThat(row).containsText("1 calificación");

    // Con historial, el estado vacio no se renderiza.
    assertThat(page.locator("#my-ratings [data-my-ratings-empty]")).hasCount(0);
  }

  /**
   * Vota con un solo click: el DOM del radio-group esta invertido (5..1, el combinator ~ rellena
   * hasta la elegida) y el change del radio ya envia el form por el auto-submit del widget. La
   * espera es el radio re-renderizado marcado en la respuesta del POST (mismo helper que [CAL]).
   */
  private void rateFromThisPage(int stars) {
    page.locator(".rating-star-option").nth(5 - stars).click();
    page.waitForSelector("input[name='score'][value='" + stars + "']:checked");
  }

  /** El aria-label del indicador estatico de las estrellas propias dentro de la fila. */
  private String ownStarsLabel(Locator row) {
    return row.locator("[role='img']").nth(0).getAttribute("aria-label");
  }
}
