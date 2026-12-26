package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.valhalla.e2e.views.WebPage;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * [SEARCH] E-01 (18-SEARCH.md): the feed form at {@code GET /for-you} filters by text, sorts the
 * result and clears itself, without leaving the server-rendered page.
 *
 * <p>The assertion that matters for the state machine is the last pair: with a text filter and no
 * match the page shows "No encontramos planes con esos filtros." plus the way out, and never the
 * historical empty feed. The historical state itself is already pinned by {@link
 * PublicPlansListE2E}, so it is only asserted here as absent.
 *
 * <p>{@code E2eBase} wipes the database before the test, so the three public plans come from the
 * admin's session and the observer of the feed is a fresh anonymous context: the admin's own
 * plans never appear in the admin's feed. Names and descriptions are ASCII for the same reason as
 * in {@link PublicPlansRankingE2E}.
 */
public class PublicPlansSearchE2E extends E2eBase {

  private static final String FIRST_PLAN = "Alfa Noche E2E";
  private static final String SECOND_PLAN = "Zeta Noche E2E";
  private static final String OTHER_PLAN = "Parrilla del barrio E2E";

  @Test
  void T_SEARCH_001_buscarOrdenarYLimpiarLosFiltrosVuelveAlFeedCompleto() {
    givenThreePublicPlans();
    newContext();
    WebPage web = new WebPage(page);
    web.navigate(web.baseUrl() + "/for-you");

    // Baseline: all three unrated plans, so popularity ties are broken by the earliest date.
    assertThat(cardNames(), contains(SECOND_PLAN, OTHER_PLAN, FIRST_PLAN));

    // --- AC-01: the text filter keeps only the plans whose name matches, case-insensitively.
    page.fill("input[name='q']", "noche");
    submitFilters("q=noche");
    assertThat(cardNames(), contains(SECOND_PLAN, FIRST_PLAN));
    assertThat(cardsMatching(OTHER_PLAN).count(), is(0));
    // The applied value comes back in the form (AC-08).
    assertThat(page.locator("input[name='q']").inputValue(), is("noche"));

    // --- AC-05: sort=name reorders the filtered set; the earlier date no longer decides.
    page.selectOption("select[name='sort']", "name");
    page.waitForURL(Pattern.compile(".*for-you\\?.*sort=name.*"));
    assertThat(cardNames(), contains(FIRST_PLAN, SECOND_PLAN));
    assertThat(page.locator("select[name='sort']").inputValue(), is("name"));
    assertThat(page.locator("input[name='q']").inputValue(), is("noche"));

    // --- AC-09: filters with no match are not an empty feed: their own message and the way back.
    page.fill("input[name='q']", "zzz");
    submitFilters("q=zzz");
    assertThat(page.locator("main article").count(), is(0));
    String mainText = page.locator("main").innerText();
    assertThat(mainText, containsString("No encontramos planes con esos filtros."));
    assertThat(mainText, not(containsString("Todavía no hay planes públicos")));
    Locator clearFilters = page.locator("a:has-text('Limpiar filtros')");
    assertThat(clearFilters.count(), is(1));

    // --- "Limpiar filtros" drops the query string and returns the whole feed.
    clearFilters.click();
    page.waitForURL(Pattern.compile(".*/for-you$"));
    page.waitForLoadState();
    assertThat(page.locator("main article").count(), is(3));
    assertThat(cardNames(), contains(SECOND_PLAN, OTHER_PLAN, FIRST_PLAN));
    assertThat(page.locator("input[name='q']").inputValue(), is(""));
    assertThat(page.locator("select[name='sort']").inputValue(), is("popular"));
  }

  /**
   * E-03: escrito sin acentos, con otra mayuscula o con espacios de mas encuentra lo mismo, en el
   * feed y en el buscador de planes de /explore; el campo conserva lo que se escribio.
   */
  @Test
  void T_SEARCH_002_buscarSinAcentosEncuentraLoMismoEnElFeedYEnExplore() {
    String accented = "Sábado de café E2E";
    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named(accented).on(isoDateIn(5)).published());
    arrange().createPlan(PlanDraft.named(OTHER_PLAN).on(isoDateIn(6)).published());
    newContext();

    open("/for-you");
    page.fill("input[name='q']", "SABADO  de cafe");
    submitFilters("q=SABADO");
    assertThat(cardNames(), contains(accented));
    assertThat(page.locator("input[name='q']").inputValue(), is("SABADO  de cafe"));

    open("/explore");
    Locator plans = page.locator("#plans-aside li h4");
    PlaywrightAssertions.assertThat(plans).hasCount(2);
    page.fill("#plans-aside input[type='search']", "cafe  é2e");
    PlaywrightAssertions.assertThat(plans).hasCount(1);
    PlaywrightAssertions.assertThat(plans).containsText(accented);
  }

  /**
   * E-04: elegir en un select aplica el form entero sin recargar. El texto a medio escribir cuenta,
   * recorrer las opciones con las flechas no saca del control y las partes de la pagina que dependen
   * del filtro (cantidad, "Limpiar" y la lista) van juntas.
   */
  @Test
  void T_SEARCH_003_elegirUnFiltroLoAplicaSinPerderElTextoNiElFoco() {
    givenThreePublicPlans();
    newContext();
    open("/for-you");
    page.evaluate("() => { window.sameDocument = true; }");
    Locator status = page.locator("#feed-load-more-status");
    Locator sort = page.locator("select[name='sort']");
    Locator clear = page.locator("form[action='/for-you'] a");
    PlaywrightAssertions.assertThat(clear).hasCount(0);

    page.fill("input[name='q']", "noche");
    sort.selectOption("name");
    PlaywrightAssertions.assertThat(status).hasText("2 planes.");
    assertThat(cardNames(), contains(FIRST_PLAN, SECOND_PLAN));
    assertThat(page.url(), containsString("q=noche"));
    assertThat(page.url(), containsString("sort=name"));
    PlaywrightAssertions.assertThat(page.locator("input[name='q']")).hasValue("noche");
    PlaywrightAssertions.assertThat(clear).hasText("Limpiar");

    // Con el teclado: cada flecha es un cambio y el foco no se mueve del select.
    Locator when = page.locator("select[name='when']");
    when.focus();
    page.keyboard().press("ArrowDown");
    page.keyboard().press("ArrowDown");
    String chosen = when.inputValue();
    page.waitForURL(Pattern.compile(".*for-you\\?.*when=" + chosen + ".*"));
    PlaywrightAssertions.assertThat(when).isFocused();
    PlaywrightAssertions.assertThat(when).hasValue(chosen);
    assertThat(page.evaluate("() => window.sameDocument === true"), is(true));

    // La direccion es la de la busqueda: abrirla de nuevo muestra lo mismo.
    page.reload();
    PlaywrightAssertions.assertThat(when).hasValue(chosen);
    PlaywrightAssertions.assertThat(page.locator("input[name='q']")).hasValue("noche");
  }

  /** E-05: si el pedido falla se avisa y la lista queda como estaba; "Buscar" sigue andando. */
  @Test
  void T_SEARCH_004_siNoSePuedeFiltrarLoDiceYLaListaQueda() {
    givenThreePublicPlans();
    newContext();
    open("/for-you");
    page.route("**/for-you?*", Route::abort);
    page.selectOption("select[name='sort']", "name");
    PlaywrightAssertions
      .assertThat(page.locator(".planit-toast"))
      .containsText("No se pudieron actualizar los planes.");
    assertThat(cardNames(), contains(SECOND_PLAN, OTHER_PLAN, FIRST_PLAN));

    page.unroute("**/for-you?*");
    submitFilters("sort=name");
    assertThat(cardNames(), contains(FIRST_PLAN, OTHER_PLAN, SECOND_PLAN));
  }

  /** Sin JavaScript los filtros se aplican con "Buscar". */
  @Test
  void T_SEARCH_005_sinJavaScriptLosFiltrosSeAplicanConBuscar() {
    givenThreePublicPlans();
    newContext(new Browser.NewContextOptions().setJavaScriptEnabled(false));
    open("/for-you");
    page.selectOption("select[name='sort']", "name");
    submitFilters("sort=name");
    assertThat(cardNames(), contains(FIRST_PLAN, OTHER_PLAN, SECOND_PLAN));
  }

  /** Creates the three public plans with the admin session. */
  private void givenThreePublicPlans() {
    arrange().signInAsAdmin();
    // Relative order is the feed's tie-break: SECOND (+1) < OTHER (+30) < FIRST (+90).
    arrange().createPlan(PlanDraft.named(FIRST_PLAN).on(isoDateIn(90)).published());
    arrange().createPlan(PlanDraft.named(SECOND_PLAN).on(isoDateIn(1)).published());
    arrange().createPlan(PlanDraft.named(OTHER_PLAN).on(isoDateIn(30)).published());
  }

  /**
   * Submits the feed form and waits for the resulting URL. The fragment is a piece of the query
   * string that the previous URL does not contain, so the wait cannot be satisfied by the page
   * that is already open.
   */
  private void submitFilters(String queryFragment) {
    page.locator("form[action='/for-you'] button[type='submit']").click();
    page.waitForURL(Pattern.compile(".*for-you\\?.*" + queryFragment + ".*"));
    page.waitForLoadState();
  }

  /** Rendered card titles, in document order: the order the feed is asserting. */
  private List<String> cardNames() {
    return page.locator("main article h2").allInnerTexts();
  }

  private Locator cardsMatching(String name) {
    return page.locator("main article").filter(new Locator.FilterOptions().setHasText(name));
  }
}
