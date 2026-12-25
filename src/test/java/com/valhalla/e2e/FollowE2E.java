package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.valhalla.e2e.views.WebPage;
import org.junit.jupiter.api.Test;

/**
 * [FOLLOW] E-01 (docs/specs/19-FOLLOW.md): el recorrido completo de seguir y dejar de seguir.
 *
 * <p>Arrange: el unico autor garantizado por {@link ResetDatabase} (el admin de la seed) publica un
 * plan publico. El seeder de fantasmas de [PPV] esta apagado en E2E, asi que no hay usuarios
 * demo disponibles: el autor seguido se arma en el arrange, igual que en {@link
 * PublicPlansListE2E}.
 *
 * <p>El registro del seguidor abre la sesion y el recorrido arranca en el feed, donde el
 * plan del admin es ajeno: el mismo plan mide el scope Siguiendo con y sin la relacion. El autor se
 * descubre desde la tarjeta ("Por ..." linkea a /profile/{id}), nunca por un id cableado, asi que
 * el test no depende de la numeracion de la base.
 */
public class FollowE2E extends E2eBase {

  private static final String PLAN_NAME = "Plan del autor seguido";

  @Test
  void E01_seguirYDejarDeSeguirCambiaElScopeSiguiendo() {
    // --- arrange: el admin publica un plan publico y el seguidor se registra ---
    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named(PLAN_NAME).published());

    newContext();
    WebPage web = new WebPage(page);
    arrange().registerUser("Rosa", "Seguidora", "rosa.seguidora@unlam.edu.ar");
    open("/for-you");
    String authorPath = authorPathFromFeed();

    // --- AC-01: seguir desde el perfil publico del autor ---
    web.navigate(web.baseUrl() + authorPath);
    page.waitForSelector("#btn-follow[data-following='false']");
    page.locator("#btn-follow").click();
    // El POST redirige al mismo perfil ya como seguidor: la espera es el boton re-renderizado.
    page.waitForSelector("#btn-follow[data-following='true']");
    assertTrue(page.textContent("#follow").contains("1 seguidor ·"));

    // --- AC-07/AC-08: el scope Siguiendo trae el plan publico del autor seguido ---
    web.navigate(web.baseUrl() + "/for-you?scope=following");
    assertEquals(1, cardsWithPlan().count());
    assertEquals(0, page.locator("[data-testid='following-empty']").count());

    // --- AC-02: dejar de seguir deja el plan fuera del scope ---
    web.navigate(web.baseUrl() + authorPath);
    page.waitForSelector("#btn-follow[data-following='true']");
    page.locator("#btn-follow").click();
    web.acceptConfirmation();
    page.waitForSelector("#btn-follow[data-following='false']");

    web.navigate(web.baseUrl() + "/for-you?scope=following");
    assertEquals(0, cardsWithPlan().count());
    assertTrue(page.locator("[data-testid='following-empty']").isVisible());
  }

  /**
   * AC-17: quien ya se sigue se lee "Siguiendo" y el boton pasa a "Dejar de seguir" con el mouse o
   * el foco del teclado encima, sin cambiar de ancho.
   */
  @Test
  void E03_siguiendoPasaADejarDeSeguirConHoverYConFoco() {
    openAuthorProfileFollowing(new Browser.NewContextOptions());
    Locator button = page.locator("#btn-follow");
    page.mouse().move(0, 0);
    page.evaluate("() => document.activeElement.blur()");
    assertThat(button.getByText("Siguiendo")).isVisible();
    assertThat(button.getByText("Dejar de seguir")).isHidden();
    assertThat(button).hasAccessibleName("Siguiendo a Admin Test. Dejar de seguir");
    double width = button.boundingBox().width;

    button.hover();
    assertThat(button.getByText("Dejar de seguir")).isVisible();
    assertThat(button.getByText("Siguiendo")).isHidden();
    assertEquals(width, button.boundingBox().width);

    page.mouse().move(0, 0);
    assertThat(button.getByText("Siguiendo")).isVisible();
    page.keyboard().press("Tab");
    button.focus();
    assertThat(button.getByText("Dejar de seguir")).isVisible();
    assertEquals(width, button.boundingBox().width);
  }

  /** AC-17: en el celular no hay hover que avise, asi que un toque pregunta y no deja de seguir. */
  @Test
  void E04_enElCelularUnToquePreguntaAntesDeDejarDeSeguir() {
    openAuthorProfileFollowing(
      new Browser.NewContextOptions().setViewportSize(390, 844).setIsMobile(true).setHasTouch(true)
    );
    Locator button = page.locator("#btn-follow");
    assertEquals("Siguiendo", button.innerText().trim());

    button.tap();
    Locator question = page.locator("#confirm-dialog");
    assertThat(question).containsText("¿Dejar de seguir a Admin Test?");
    page.locator("#confirm-dialog-cancel").tap();
    assertThat(question).isHidden();
    page.reload();
    assertThat(button).hasAttribute("data-following", "true");

    button.tap();
    page.locator("#confirm-dialog-accept").tap();
    assertThat(button).hasAttribute("data-following", "false");
    assertThat(button).hasAccessibleName("Seguir a Admin Test");
  }

  /** Una usuaria nueva abre el perfil del admin y ya lo sigue. */
  private void openAuthorProfileFollowing(Browser.NewContextOptions device) {
    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named(PLAN_NAME).published());
    newContext(device);
    arrange().registerUser("Rosa", "Seguidora", "rosa.seguidora@unlam.edu.ar");
    open("/for-you");
    open(authorPathFromFeed());
    awaitStyles();
    page.locator("#btn-follow").click();
    page.waitForSelector("#btn-follow[data-following='true']");
    awaitStyles();
  }

  /**
   * Ruta del perfil del autor del plan publico, leida del link "Por ..." de su tarjeta en el feed:
   * el id lo asigna la base y el test no lo adivina.
   */
  private String authorPathFromFeed() {
    Locator card = cardsWithPlan();
    assertEquals(1, card.count());
    return card.locator("a[href*='/profile/']").first().getAttribute("href");
  }

  /** Tarjeta del plan del autor, sin depender del orden del feed. */
  private Locator cardsWithPlan() {
    return page.locator("main article").filter(new Locator.FilterOptions().setHasText(PLAN_NAME));
  }
}
