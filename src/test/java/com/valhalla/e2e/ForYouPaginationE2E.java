package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import com.valhalla.e2e.views.WebPage;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

/**
 * [PAGE] T-PAGE-004: "Cargar mas" agrega cards al feed sin recargar y conserva los filtros.
 *
 * <p>El arrange crea nueve planes publicos desde el admin y usa {@code size=3}: cada pagina llena
 * una fila completa en la grilla de escritorio. El observador es un visitante sin sesion. El primer
 * click agrega la pagina 2 y el segundo la 3, asi el test cubre cargas sucesivas: el boton sigue
 * disponible mientras haya mas y desaparece recien en la ultima pagina.
 */
public class ForYouPaginationE2E extends E2eBase {

  private static final List<String> PLAN_NAMES = List.of(
    "Paginacion 01 E2E",
    "Paginacion 02 E2E",
    "Paginacion 03 E2E",
    "Paginacion 04 E2E",
    "Paginacion 05 E2E",
    "Paginacion 06 E2E",
    "Paginacion 07 E2E",
    "Paginacion 08 E2E",
    "Paginacion 09 E2E"
  );
  private static final String QUERY = "Paginacion";
  private static final Pattern PARTIAL = Pattern.compile(".*/for-you\\?.*partial.*");

  @Test
  void T_PAGE_004_cargarMasAgregaCardsYConservaFiltros() {
    givenNinePublicPlans();
    WebPage web = new WebPage(page);
    web.navigate(web.baseUrl() + "/for-you?q=" + QUERY + "&sort=name&size=3");
    web.waitForPath("/for-you");

    // Página 1: fila completa de tres cards, el botón con fallback y los filtros intactos.
    Locator cards = page.locator("main article");
    Locator loadMore = page.locator("[data-load-more]");
    assertThat(cards).hasCount(3);
    assertThat(cards.first()).containsText(PLAN_NAMES.get(0));
    assertThat(cards.nth(2)).containsText(PLAN_NAMES.get(2));
    assertThat(loadMore).hasText("Cargar más");
    assertThat(page.locator("input[name='q']")).hasValue(QUERY);
    assertThat(page.locator("select[name='sort']")).hasValue("name");
    MatcherAssert.assertThat(page.url(), containsString("q=" + QUERY));
    MatcherAssert.assertThat(page.url(), containsString("sort=name"));

    // Primer click: se agrega la pagina 2 completa sin navegar ni perder la fila anterior.
    loadMore.click();
    assertThat(cards).hasCount(6);
    assertThat(cards.nth(3)).containsText(PLAN_NAMES.get(3));
    assertThat(cards.nth(5)).containsText(PLAN_NAMES.get(5));
    // Quien usa teclado o lector de pantalla sigue desde la primera tarjeta nueva.
    assertThat(cards.nth(3).locator("a").first()).isFocused();
    assertThat(page.locator("#feed-load-more-status")).hasText("3 planes más.");
    assertThat(loadMore).hasText("Cargar más");
    MatcherAssert.assertThat(page.url(), containsString("q=" + QUERY));
    MatcherAssert.assertThat(page.url(), containsString("sort=name"));
    assertThat(page.locator("input[name='q']")).hasValue(QUERY);

    // Segundo click: pagina 3 completa; hasMore false retira el botón.
    loadMore.click();
    assertThat(cards).hasCount(9);
    assertThat(page.locator("[data-load-more]")).hasCount(0);

    List<String> names = page.locator("main article h2").allInnerTexts();
    MatcherAssert.assertThat(
      "el orden del ranking se conserva al agregar",
      names,
      contains(PLAN_NAMES.toArray(String[]::new))
    );
    MatcherAssert.assertThat(page.url(), containsString("q=" + QUERY));
    assertThat(page.locator("select[name='sort']")).hasValue("name");
  }

  /** El boton llega de nuevo con cada filtro, y tiene que pedir la pagina 2 de esa lista. */
  @Test
  void T_PAGE_005_cargarMasSigueAndandoDespuesDeElegirUnFiltro() {
    givenThirteenPublicPlans();
    open("/for-you?q=" + QUERY);
    page.selectOption("select[name='sort']", "name");
    assertThat(page.locator("#feed-load-more-status")).hasText("13 planes.");

    page.locator("[data-load-more]").click();

    Locator cards = page.locator("main article");
    assertThat(cards).hasCount(13);
    assertThat(cards.last()).containsText("Paginacion 13 E2E");
    assertThat(cards.last().locator("a").first()).isFocused();
    assertThat(page.locator("[data-load-more]")).hasCount(0);
  }

  /** Lo que se estaba cargando era de la lista anterior: se cancela y no deja rastro en la nueva. */
  @Test
  void T_PAGE_006_elegirUnFiltroCancelaElCargarMasQueEstabaEnCurso() {
    givenThirteenPublicPlans();
    open("/for-you?q=" + QUERY);
    List<Route> held = new CopyOnWriteArrayList<>();
    List<String> cancelled = new CopyOnWriteArrayList<>();
    // Solo el del botón: cualquier otro pedido cortado por la página cambiaría la cuenta.
    page.onRequestFailed(request -> {
      if (request.url().contains("partial")) cancelled.add(request.url());
    });
    // Se retiene solo el primero. Sacar la ruta antes de elegir el filtro lo soltaria, y podria
    // terminar en vez de cancelarse.
    page.route(
      PARTIAL,
      route -> {
        if (held.isEmpty()) held.add(route);
        else route.resume();
      }
    );
    Locator cards = page.locator("main article");
    Locator loadMore = page.locator("[data-load-more]");
    Locator sort = page.locator("select[name='sort']");
    Locator status = page.locator("#feed-load-more-status");
    loadMore.click();
    assertThat(loadMore).hasText("Cargando…");
    page.waitForCondition(() -> held.size() == 1);

    sort.focus();
    sort.selectOption("name");

    page.waitForCondition(() -> cancelled.size() == 1);
    assertThat(status).hasText("13 planes.");
    assertThat(sort).isFocused();
    assertThat(page.locator("#feed-load-more-error")).isHidden();
    assertThat(cards).hasCount(12);

    loadMore.click();
    assertThat(cards).hasCount(13);
    assertThat(cards.last()).containsText("Paginacion 13 E2E");
    assertThat(status).hasText("1 plan más.");
    assertThat(page.locator("[data-load-more]")).hasCount(0);
  }

  private void givenThirteenPublicPlans() {
    arrange().signInAsAdmin();
    for (int index = 1; index <= 13; index++) {
      arrange()
        .createPlan(
          PlanDraft.named("Paginacion %02d E2E".formatted(index)).on(isoDateIn(index)).published()
        );
    }
    newContext();
  }

  private void givenNinePublicPlans() {
    arrange().signInAsAdmin();
    for (int index = 0; index < PLAN_NAMES.size(); index++) {
      arrange()
        .createPlan(PlanDraft.named(PLAN_NAMES.get(index)).on(isoDateIn(index + 1)).published());
    }
    newContext();
  }
}
