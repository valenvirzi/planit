package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import com.valhalla.e2e.views.PlansPage;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * [MARK] Happy path de "Guardados" (docs/specs/20-MARK.md, E-01) contra el Jetty real:
 *
 * <ol>
 *   <li>Un usuario normal guarda un plan publico desde su card de {@code /for-you}: el icono pasa
 *       de contorno a relleno sin recargar nada raro (AC-01, AC-02).
 *   <li>La entrada "Guardados" del modal del navbar lo lleva al ancla del perfil propio (AC-17).
 *   <li>La card aparece en {@code #bookmarks} y "Clonar plan" cae en el detalle de la copia
 *       (AC-07, AC-08, AC-13).
 *   <li>"Quitar" saca la card en el momento, "Deshacer" la devuelve, y al final queda el estado
 *       vacio (AC-06).
 * </ol>
 */
public class BookmarkE2E extends E2eBase {

  private static final String PLAN_NAME = "Plan guardable E2E";

  @Test
  void E01_saveCloneAndRemoveABookmarkFromTheFeedAndTheOwnProfile() {
    String originalId = givenAnAdminOwnsAPublicPlan();
    signUpANormalUser();

    PlansPage plans = new PlansPage(page);

    // --- guardar desde la card del feed: el icono de contorno pasa a relleno
    page.navigate(plans.baseUrl() + "/for-you");
    Locator card = feedCard();
    Locator feedToggle = card.locator("[data-bookmark-toggle]");
    clickAndAwaitBookmark(feedToggle);
    page.waitForSelector("article [data-bookmarked='true']");

    // --- el modal del navbar lleva al ancla del perfil propio
    page.locator("#navbar-avatar").click();
    page.waitForSelector("#navbar-menu:not([hidden])");
    page.locator("#menu-bookmarks").click();
    page.waitForURL(Pattern.compile(".*/profile/[0-9a-f-]{36}.*"));
    page.waitForSelector("#bookmarks");
    assertTrue(
      page.url().endsWith("#bookmarks"),
      "el link del navbar tiene que conservar el ancla, url=" + page.url()
    );
    assertThat(page.locator("#bookmarks")).containsText(PLAN_NAME);

    // --- clonar desde Guardados: cae en el detalle de la copia, no en el original
    page.locator("#bookmarks button:has-text('Clonar plan')").click();
    plans.waitForDetailPath();
    assertNotEquals(
      originalId,
      currentPlanId(),
      "el clon tiene que aterrizar en la copia, no en el plan de origen"
    );

    // --- quitar es inmediato y el foco pasa a "Deshacer", que devuelve la card
    page.navigate(plans.baseUrl() + "/profile");
    page.waitForURL(Pattern.compile(".*/profile/[0-9a-f-]{36}.*"));
    page.waitForSelector("#bookmarks button:has-text('Quitar')");
    Locator saved = page.locator("#bookmarks .plan-card");
    Locator remove = saved.locator("button:has-text('Quitar')");
    Locator undo = page.locator(".planit-toast-action");
    Locator empty = page.locator("[data-bookmarks-empty]");
    clickAndAwaitBookmark(remove);
    assertThat(saved).isHidden();
    assertThat(empty).isVisible();
    assertThat(undo).isFocused();
    page.waitForResponse("**/api/plans/*/bookmarks", () -> page.keyboard().press("Enter"));
    assertThat(saved).isVisible();
    assertThat(empty).isHidden();
    assertThat(remove).isFocused();

    // --- y sin deshacer, la seccion queda vacia tambien al recargar
    clickAndAwaitBookmark(remove);
    page.reload();
    assertThat(empty).isVisible();
    assertThat(saved).hasCount(0);
  }

  /**
   * [MARK] El toggle del feed es optimista y no recarga: guardar y quitar cambian el icono en el
   * lugar. La vista publica del plan usa el mismo modulo y el token del input oculto, porque no
   * hereda los metas de CSRF.
   *
   * <p>[SAVES] La cifra global de la card acompaña en el lugar y coincide con la que pinta el
   * servidor al recargar. Quitar no pregunta: el aviso ofrece "Deshacer".
   */
  @Test
  void E02_saveAndRemoveFromTheFeedAndThePublicViewWithoutReloading() {
    String planId = givenAnAdminOwnsAPublicPlan();
    signUpANormalUser();

    PlansPage plans = new PlansPage(page);
    page.navigate(plans.baseUrl() + "/for-you");
    Locator card = feedCard();
    Locator toggle = card.locator("[data-bookmark-toggle]");
    assertThat(card.locator("[data-bookmark-count]")).hasCount(0);
    assertThat(toggle).hasAccessibleName("Guardar " + PLAN_NAME);
    assertThat(toggle).hasAttribute("aria-pressed", "false");

    page.evaluate("window.__markNoReload = true");
    clickAndAwaitBookmark(toggle);
    assertThat(toggle).hasAccessibleName("Guardar " + PLAN_NAME);
    assertThat(toggle).hasAttribute("title", "Guardados");
    assertThat(toggle).hasAttribute("data-bookmarked", "true");
    assertThat(toggle).hasAttribute("aria-pressed", "true");
    assertThat(toggle.locator("[data-bookmark-icon='filled']")).isVisible();
    assertThat(toggle.locator("[data-bookmark-icon='outline']")).isHidden();
    assertThat(toggle.locator("[data-bookmark-count]")).hasText("1");
    assertThat(toggle).isFocused();
    assertTrue(
      Boolean.TRUE.equals(page.evaluate("window.__markNoReload === true")),
      "guardar no debe recargar la pagina"
    );

    // El estado optimista coincide con el que persiste el servidor.
    page.reload();
    toggle = feedCard().locator("[data-bookmark-toggle]");
    assertThat(toggle).hasAttribute("data-bookmarked", "true");
    assertThat(feedCard().locator("[data-bookmark-count]")).hasText("1");

    page.evaluate("window.__markNoReload = true");
    clickAndAwaitBookmark(toggle);
    Locator undo = page.locator(".planit-toast-action");
    clickAndAwaitBookmark(undo);
    assertThat(toggle).hasAttribute("data-bookmarked", "true");
    assertThat(toggle.locator("[data-bookmark-count]")).hasText("1");
    assertThat(toggle).isFocused();

    clickAndAwaitBookmark(toggle);
    assertThat(toggle).hasAttribute("data-bookmarked", "false");
    assertThat(toggle).hasAttribute("aria-pressed", "false");
    assertThat(toggle.locator("[data-bookmark-count]")).hasCount(0);
    assertThat(toggle.locator("[data-bookmark-icon='outline']")).isVisible();
    assertThat(toggle.locator("[data-bookmark-icon='filled']")).isHidden();
    assertTrue(
      Boolean.TRUE.equals(page.evaluate("window.__markNoReload === true")),
      "quitar no debe recargar la pagina"
    );
    page.reload();
    assertThat(feedCard().locator("[data-bookmark-count]")).hasCount(0);

    // La vista publica no tiene metas de CSRF: el token sale del input oculto del form.
    page.navigate(plans.baseUrl() + "/plans/" + planId + "/public");
    Locator publicToggle = page.locator("[data-bookmark-toggle]");
    assertThat(publicToggle).isVisible();
    page.evaluate("window.__markNoReload = true");
    clickAndAwaitBookmark(publicToggle);
    assertThat(publicToggle).hasAttribute("data-bookmarked", "true");
    assertTrue(
      Boolean.TRUE.equals(page.evaluate("window.__markNoReload === true")),
      "guardar desde la vista publica no debe recargar"
    );

    // Deja la base como la encontro: el reset tambien limpia, pero el flujo cierra completo.
    clickAndAwaitBookmark(publicToggle);
    assertThat(publicToggle).hasAttribute("data-bookmarked", "false");
  }

  /** [MARK] Si la API falla, el estado optimista vuelve atras y el toast explica el motivo. */
  @Test
  void E03_aFailedToggleRevertsTheIconAndShowsTheToast() {
    givenAnAdminOwnsAPublicPlan();
    signUpANormalUser();

    PlansPage plans = new PlansPage(page);
    page.navigate(plans.baseUrl() + "/for-you");
    Locator toggle = feedCard().locator("[data-bookmark-toggle]");
    AtomicInteger attempts = new AtomicInteger();
    page.route(
      "**/api/plans/*/bookmarks",
      route -> {
        attempts.incrementAndGet();
        route.fulfill(
          new Route.FulfillOptions()
            .setStatus(500)
            .setContentType("application/json")
            .setBody("{\"message\":\"fallo simulado\"}")
        );
      }
    );

    clickAndAwaitBookmark(toggle);

    assertThat(page.locator("#bookmark-alert")).isVisible();
    assertThat(page.locator("#bookmark-alert")).containsText("No se pudo actualizar Guardados.");
    assertThat(toggle).hasAttribute("data-bookmarked", "false");
    assertThat(toggle).hasAttribute("aria-pressed", "false");
    assertThat(toggle.locator("[data-bookmark-icon='outline']")).isVisible();
    assertThat(toggle.locator("[data-bookmark-icon='filled']")).isHidden();
    assertThat(toggle).isEnabled();
    assertTrue(attempts.get() > 0, "el toggle tiene que pegarle a la API");
  }

  /** [MARK] El sidebar de /explore comparte el toggle optimista y su propio banner de error. */
  @Test
  void E04_theExploreSidebarSavesRemovesAndRollsBackWithoutReloading() {
    givenAnAdminOwnsAPublicPlan();
    signUpANormalUser();

    PlansPage plans = new PlansPage(page);
    plans.navigateToExplore();
    Locator toggle = exploreCard().locator("[data-bookmark-toggle]");
    assertThat(exploreCard().locator("[data-share-plan]"))
      .hasAccessibleName("Compartir " + PLAN_NAME);
    assertThat(toggle).hasAccessibleName("Guardar " + PLAN_NAME);
    assertThat(toggle).hasAttribute("aria-pressed", "false");

    page.evaluate("window.__markNoReload = true");
    clickAndAwaitBookmark(toggle);
    assertThat(toggle).hasAccessibleName("Guardar " + PLAN_NAME);
    assertThat(toggle).hasAttribute("title", "Guardados");
    assertThat(toggle).hasAttribute("data-bookmarked", "true");
    assertThat(toggle).hasAttribute("aria-pressed", "true");
    assertThat(toggle.locator("[data-bookmark-icon='filled']")).isVisible();
    assertTrue(
      Boolean.TRUE.equals(page.evaluate("window.__markNoReload === true")),
      "guardar desde /explore no debe recargar"
    );

    page.reload();
    toggle = exploreCard().locator("[data-bookmark-toggle]");
    assertThat(toggle).hasAttribute("data-bookmarked", "true");

    page.evaluate("window.__markNoReload = true");
    clickAndAwaitBookmark(toggle);
    clickAndAwaitBookmark(page.locator(".planit-toast-action"));
    assertThat(toggle).hasAttribute("data-bookmarked", "true");
    clickAndAwaitBookmark(toggle);
    assertThat(toggle).hasAttribute("data-bookmarked", "false");
    assertTrue(
      Boolean.TRUE.equals(page.evaluate("window.__markNoReload === true")),
      "quitar desde /explore no debe recargar"
    );

    AtomicInteger attempts = new AtomicInteger();
    page.route(
      "**/api/plans/*/bookmarks",
      route -> {
        attempts.incrementAndGet();
        route.fulfill(
          new Route.FulfillOptions()
            .setStatus(500)
            .setContentType("application/json")
            .setBody("{\"message\":\"fallo simulado\"}")
        );
      }
    );

    clickAndAwaitBookmark(toggle);

    Locator alert = page.locator("#explore-app [role='alert']");
    assertThat(alert).isVisible();
    assertThat(alert).containsText("No se pudo actualizar Guardados.");
    assertThat(toggle).hasAttribute("data-bookmarked", "false");
    assertThat(toggle.locator("[data-bookmark-icon='outline']")).isVisible();
    assertThat(toggle).isEnabled();
    assertTrue(attempts.get() > 0, "el sidebar tiene que pegarle a la API");
  }

  /**
   * Dispara el click y espera la respuesta de la API. Sin esta espera, el estado optimista deja
   * pasar la asercion y una recarga o navegacion inmediata aborta el request en vuelo.
   */
  private void clickAndAwaitBookmark(Locator toggle) {
    page.waitForResponse("**/api/plans/*/bookmarks", toggle::click);
  }

  /** La card del plan sembrado en el sidebar de /explore. */
  private Locator exploreCard() {
    Locator card = page
      .locator("#plans-aside li")
      .filter(new Locator.FilterOptions().setHasText(PLAN_NAME));
    assertThat(card).hasCount(1);
    return card;
  }

  /** La card del plan sembrado en el feed. */
  private Locator feedCard() {
    Locator card = page
      .locator("article")
      .filter(new Locator.FilterOptions().setHasText(PLAN_NAME));
    assertThat(card).hasCount(1);
    return card;
  }

  /** El admin crea el plan publico con un lugar y devuelve el id del original. */
  private String givenAnAdminOwnsAPublicPlan() {
    arrange().signInAsAdmin();
    return arrange().createPlan(PlanDraft.named(PLAN_NAME).published());
  }

  /**
   * Contexto nuevo: la sesion de la feature es un usuario normal, no el admin (el admin tambien es
   * usuario, pero el feed no ofrece el toggle de sus propios planes).
   */
  private void signUpANormalUser() {
    newContext();
    arrange().registerUser("Gloria", "Guardados", "guardador@unlam.edu.ar");
  }

  private String currentPlanId() {
    return page.url().substring(page.url().lastIndexOf('/') + 1);
  }
}
