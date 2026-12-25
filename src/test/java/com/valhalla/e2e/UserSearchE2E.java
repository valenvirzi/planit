package com.valhalla.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Locator;
import com.valhalla.e2e.views.WebPage;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * [USEARCH] T-USEARCH-004: el recorrido completo del buscador de personas.
 *
 * <p>Arrange: el admin de la seed publica un plan publico. El visitante se registra y usa
 * el buscador del navbar para encontrar al autor por nombre. La fila muestra la cantidad de planes publicos y el boton "Seguir"; el POST vuelve
 * al mismo listado, el boton se re-renderiza como "Siguiendo" y el plan aparece en el scope
 * Siguiendo del feed.
 */
public class UserSearchE2E extends E2eBase {

  private static final String PLAN_NAME = "Plan que se descubre buscando";

  @Test
  void E01_buscarSeguirYVerElPlanDelAutorEnSiguiendo() {
    // --- arrange: el admin publica un plan publico y el visitante se registra ---
    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named(PLAN_NAME).published());

    newContext();
    WebPage web = new WebPage(page);
    arrange().registerUser("Rosa", "Buscadora", "rosa.buscadora@unlam.edu.ar");
    open("/for-you");

    // --- buscar desde el navbar, sin pasar por /users a mano ---
    Locator search = page.locator("body > nav input[data-user-search]");
    assertEquals(1, search.count());
    search.pressSequentially("Adm");
    // Una pausa al escribir no se lleva a la persona de la pagina: solo Enter busca.
    page.waitForTimeout(1_000);
    assertTrue(page.url().endsWith("/for-you"));
    search.pressSequentially("in");
    search.press("Enter");
    page.waitForURL(Pattern.compile(".*/users\\?q=Admin.*"));
    assertTrue(page.textContent("main h1").contains("Buscar usuarios"));

    // --- resultado: nombre, contador de planes publicos y boton para seguir ---
    Locator row = page
      .locator("[data-user-result]")
      .filter(new Locator.FilterOptions().setHasText("Admin Test"));
    assertEquals(1, row.count());
    assertTrue(row.textContent().replaceAll("\\s+", " ").contains("1 plan público"));
    row.locator("button:text-is('Seguir')").click();

    // El POST redirige a la misma busqueda: la espera es el boton re-renderizado.
    page.waitForSelector("[data-user-result] button[data-following='true']:has-text('Siguiendo')");
    assertTrue(page.url().contains("/users?q=Admin"));

    // --- el follow desde el resultado alimenta el scope Siguiendo del feed ---
    web.navigate(web.baseUrl() + "/for-you?scope=following");
    Locator cards = page
      .locator("main article")
      .filter(new Locator.FilterOptions().setHasText(PLAN_NAME));
    assertEquals(1, cards.count());
    assertEquals(0, page.locator("[data-testid='following-empty']").count());
  }
}
