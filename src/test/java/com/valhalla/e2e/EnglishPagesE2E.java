package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.LoadState;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.hamcrest.MatcherAssert;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;

/**
 * Cada página en inglés, con datos adentro, sin español a la vista ni para un lector de pantalla:
 * como visitante, como usuaria y como admin. Una página nueva se agrega acá.
 *
 * <p>Mira el texto del documento (también el de los diálogos cerrados), los atributos que se leen o
 * se muestran, el título y lo que se escribe desde CSS. No ve los correos, la imagen de vista previa,
 * los mensajes propios del navegador ni lo que un script escribe solo cuando algo falla.
 */
public class EnglishPagesE2E extends E2eBase {

  private static final String MISSING = "0192f0a1-0000-7000-8000-000000000000";
  private static final String BEN = "ben.reed@example.org";
  private static final String ADA = "ada.stone@example.org";
  private static final String CORA = "cora.hill@example.org";
  private static final String ADMIN = "test@unlam.edu.ar";
  private static final String PLAN_PATH = "/plans.*";

  private static final String TEXTS_OF_THE_PAGE =
    """
    () => {
      const skip = (element) =>
        element.closest('script, style, template, noscript, [data-language-link], #menu-language');
      const found = [document.title];
      const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
      while (walker.nextNode()) {
        const node = walker.currentNode;
        if (!skip(node.parentElement)) found.push(node.textContent);
      }
      const attributes = ['aria-label', 'aria-description', 'aria-valuetext', 'title',
        'placeholder', 'alt', 'label', 'data-confirm-title', 'data-confirm-message',
        'data-confirm-action', 'data-draft'];
      for (const element of document.body.querySelectorAll('*')) {
        if (skip(element)) continue;
        for (const name of attributes) {
          if (element.hasAttribute(name)) found.push(element.getAttribute(name));
        }
        if (element.matches('input[type=submit], input[type=button]')) found.push(element.value);
        for (const pseudo of ['::before', '::after']) {
          const content = getComputedStyle(element, pseudo).content;
          if (content.startsWith('"')) found.push(content.slice(1, -1));
        }
      }
      const metas = 'meta[name=description], meta[property^="og:"], meta[name^="twitter:"]';
      for (const meta of document.querySelectorAll(metas)) found.push(meta.content);
      return found.map((text) => text.replace(/\\s+/g, ' ').trim()).filter(Boolean);
    }
    """;

  private final Set<String> findings = new LinkedHashSet<>();
  private SpanishText spanish;
  private String role;

  /** Los planes que las tres personas tienen entre sí. */
  private record Scene(
    String harbor,
    String quiet,
    String fair,
    String picnic,
    String boardGames,
    String museum,
    String secret,
    String surprise,
    String cancelled
  ) {}

  @Test
  void theDetectorSeesSpanishOnASpanishPage() {
    spanish = new SpanishText(ResetDatabase.storedTexts());
    for (String path : List.of("/", "/explore", "/for-you", "/auth/register")) {
      findings.clear();
      visit(path);
      MatcherAssert.assertThat(path, findings, Matchers.hasSize(Matchers.greaterThan(3)));
    }
  }

  @Test
  void aGuestReadsEveryPageInEnglish() {
    Scene scene = arrangeScene();
    ResetDatabase.seedPasswordReset(ADA, "known-token");
    String invitation = ResetDatabase.invitationLinkOf(CORA);
    String ada = userId(ADA);
    String place = placeId();
    asGuest();

    visit("/");
    visit("/explore");
    openExplorePlace();
    visit("/places/" + place);
    visit("/for-you");
    visit("/city");
    visit("/photo-credits");
    visit("/plans/" + scene.harbor() + "/public");
    visit("/plans/" + scene.quiet() + "/public");
    visit("/plans/" + scene.surprise() + "/public");
    visit("/profile/" + ada);
    visit("/users?q=Ada");
    visit(invitation);
    visit("/auth/login");
    visit("/auth/login?logout=true");
    visit("/auth/register");
    page.fill("#firstName", "Ada");
    page.fill("#lastName", "Stone");
    page.fill("#email", ADA);
    page.fill("#password", "short");
    page.fill("#confirmPassword", "other");
    page.locator("#btn-register").click();
    read("register, passwords rejected by the script");
    page.fill("#password", Arrange.PASSWORD);
    page.fill("#confirmPassword", Arrange.PASSWORD);
    submitAndRead("main form", "register, email taken");
    visit("/auth/login");
    page.fill("input[name=username]", ADA);
    page.fill("input[name=password]", "not-the-password");
    submitAndRead("main form", "wrong password");
    visit("/auth/forgot-password");
    page.fill("input[name=email]", ADA);
    submitAndRead("main form", "recovery sent");
    visit("/auth/reset-password?token=known-token");
    visit("/auth/reset-password?token=unknown");
    visit("/admin/login");
    visit("/admin/new-user");
    visit("/nothing-here");
    visit("/plans/" + MISSING + "/public");
    visit("/auth/register");
    page.evaluate("() => { document.querySelector('[name=_csrf]').value = 'stale'; }");
    page.waitForNavigation(() ->
      page
        .locator("main form")
        .first()
        .evaluate("form => { form.noValidate = true; form.submit(); }")
    );
    read("stale page");

    assertNothingInSpanish();
  }

  @Test
  void aUserReadsEveryPageInEnglish() {
    Scene scene = arrangeScene();
    String invitation = ResetDatabase.invitationLinkOf(CORA);
    String admin = userId(ADMIN);
    String place = placeId();
    asUser(ADA);

    visit("/plans");
    confirmAndCancel(page.locator("main form[data-confirm-title] [type=submit]").first());
    visit("/plans?saved=true");
    page.locator("#navbar-avatar").click();
    read("account menu");
    visit("/plans/" + scene.museum());
    openPlanDialogs("own plan");
    visit("/plans/" + scene.secret());
    openPlanDialogs("private plan");
    visit("/plans/" + scene.harbor());
    openPlanDialogs("joined plan");
    visit("/plans/" + scene.surprise());
    visit("/plans/" + scene.fair());
    visit("/plans/" + scene.cancelled());
    visit("/plans/" + scene.harbor() + "/public");
    visit("/plans/" + scene.fair() + "/public");
    visit("/plans/" + scene.quiet() + "/public");
    visit("/plans/calendar");
    visit("/plans/calendar?month=" + LocalDate.now().minusDays(10).toString().substring(0, 7));
    visit("/notifications");
    page.locator("details > summary").all().forEach(summary -> summary.click());
    read("notification groups");
    visit("/plans/surprise");
    page.fill("input[name=budget]", "1");
    page.fill("input[name=date]", isoDateIn(10));
    page.fill("input[name=people]", "2");
    submitAndRead("form:has(#surprise-submit)", "surprise, budget too low");
    visit("/plans");
    page.fill("#shortCode", "ZZZZZZZZ");
    submitAndRead("form:has(#shortCode)", "unknown code");
    visit("/for-you");
    visit("/profile");
    visit("/profile/change-password");
    page.fill("#currentPassword", "not-the-password");
    page.fill("#newPassword", Arrange.PASSWORD);
    page.fill("#confirmPassword", Arrange.PASSWORD);
    submitAndRead("form:has(#currentPassword)", "wrong current password");
    visit("/profile/" + admin);
    visit("/users?q=Be");
    visit("/users?q=nobody-at-all");
    visit("/places/" + place);
    visit("/explore");
    openExplorePlace();
    walkThroughTheWizard();
    visit(invitation);
    visit("/admin/home");
    visit("/plans/" + MISSING);

    asUser(CORA);
    visit("/plans/" + scene.quiet() + "/public");
    visit(invitation);
    visit("/plans");
    visit("/notifications");
    visit("/plans/calendar");
    visit("/profile");

    assertNothingInSpanish();
  }

  @Test
  void anAdminReadsEveryPageInEnglish() {
    Scene scene = arrangeScene();
    ResetDatabase.seedPoi("Corner Diner", -34.6037, -58.3816, "amenity", "restaurant");
    spanish = new SpanishText(ResetDatabase.storedTexts());
    String ada = userId(ADA);
    String place = placeId();
    asGuest();
    arrange().signInAsAdmin();
    role = "admin";

    visit("/admin/home");
    visit("/admin/new-user");
    visit("/admin/users");
    visit("/admin/users?q=nobody-at-all");
    visit("/admin/users/new");
    page.locator("main form").first().evaluate("form => { form.noValidate = true; }");
    submitAndRead("main form", "user form rejected");
    visit("/admin/users/" + ada + "/edit");
    visit("/admin/places");
    visit("/admin/places/new");
    visit("/admin/places/" + place + "/edit");
    visit("/admin/places/import");
    page.getByText("Corner Diner").first().click();
    read("imported point");
    visit("/admin/plans");
    confirmAndCancel(page.locator("main form[data-confirm-title] [type=submit]").first());
    visit("/admin/plans/new");
    page.fill("#name", "Lake day");
    page.fill("#eventDate", isoDateIn(20));
    page.locator("#plan-next").click();
    page.locator("#plan-places-picker button, #plan-places-picker [role=button]").first().click();
    read("admin wizard, places");
    visit("/admin/plans/" + scene.museum());
    visit("/admin/plans/" + scene.museum() + "/edit");
    visit("/admin/plans/" + scene.cancelled() + "/edit");
    visit("/plans");
    visit("/notifications");
    visit("/plans/" + scene.harbor());
    openPlanDialogs("admin's own plan");
    visit("/plans/" + scene.quiet());
    openPlanDialogs("plan with requests");

    assertNothingInSpanish();
  }

  // --- Lo que se arma ---------------------------------------------------------------------------

  private Scene arrangeScene() {
    asGuest();
    arrange().signInAsAdmin();
    String harbor = arrange()
      .createPlan(
        PlanDraft.named("Harbor walk").describedAs("Bring water").published().withStops(3)
      );
    String quiet = arrange()
      .createPlan(PlanDraft.named("Quiet evening").describedAs("Just us").withStops(2));
    String late = arrange().createPlan(PlanDraft.named("Late show").describedAs("Late"));
    String closed = arrange().createPlan(PlanDraft.named("Closed table").describedAs("Full"));
    String fair = arrange()
      .createPlan(PlanDraft.named("Winter fair").describedAs("Coats").published().withStops(2));

    asGuest();
    arrange().registerUser("Ben", "Reed", BEN);
    String picnic = arrange()
      .createPlan(PlanDraft.named("Open picnic").describedAs("Food").published().withStops(2));
    String boardGames = arrange()
      .createPlan(PlanDraft.named("Board games night").describedAs("Games"));
    String cancelled = arrange()
      .createPlan(PlanDraft.named("Cancelled trip").describedAs("Trip").published());
    BrowserSession ben = new BrowserSession(context, page);

    asGuest();
    arrange().registerUser("Cora", "Hill", CORA);
    BrowserSession cora = new BrowserSession(context, page);

    asGuest();
    arrange().registerUser("Ada", "Stone", ADA);
    String museum = arrange()
      .createPlan(PlanDraft.named("Museum day").describedAs("Tickets").published().withStops(3));
    String secret = arrange()
      .createPlan(PlanDraft.named("Secret dinner").describedAs("Surprise for Ben").withStops(1));
    String surprise = arrange().createSurprisePlan("MIXTO", "90000");
    arrange().followAuthorOf(harbor);
    arrange().followAuthorOf(picnic);
    join(harbor);
    join(fair);
    join(cancelled);
    askToJoin(quiet);
    askToJoin(late);
    askToJoin(closed);
    bookmark(picnic);
    BrowserSession ada = new BrowserSession(context, page);

    ben.resume();
    arrange().followAuthorOf(museum);
    join(museum);
    askToJoin(secret);
    arrange().invite(boardGames, ADA, "guest");

    cora.resume();
    join(museum);

    ada.resume();
    arrange().invite(secret, CORA, "guest");
    plan(museum, "/participants/role", "participantEmail", BEN, "role", "editor");
    plan(museum, "/participants/ban", "participantEmail", CORA);

    asGuest();
    arrange().signInAsAdmin();
    respond(late, "accept");
    respond(closed, "reject");
    arrange().createPlan(PlanDraft.named("Spring market").describedAs("Stalls").published());

    open("/admin/plans/" + cancelled + "/edit");
    page.locator("#active").uncheck();
    page.fill("#deactivationReason", "Borrowed photos");
    page.locator("form:has(#deactivationReason) [type=submit]").first().click();
    page.waitForLoadState(LoadState.NETWORKIDLE);
    ResetDatabase.value("SELECT id FROM plans WHERE id = ?::uuid AND NOT active", cancelled);

    movePlanToThePast(fair);
    ada.resume();
    plan(fair, "/ratings", "score", "4");

    spanish = new SpanishText(ResetDatabase.storedTexts());
    return new Scene(harbor, quiet, fair, picnic, boardGames, museum, secret, surprise, cancelled);
  }

  /** La sesión de una persona, para volver a ella sin entrar otra vez. */
  private final class BrowserSession {

    private final com.microsoft.playwright.BrowserContext kept;
    private final com.microsoft.playwright.Page keptPage;

    BrowserSession(
      com.microsoft.playwright.BrowserContext kept,
      com.microsoft.playwright.Page keptPage
    ) {
      this.kept = kept;
      this.keptPage = keptPage;
    }

    void resume() {
      context = kept;
      page = keptPage;
    }
  }

  private void asGuest() {
    newContext(
      new Browser.NewContextOptions()
        .setLocale("en-US")
        // Los pedidos que arman los datos no pasan por el navegador: sin esto irían en español.
        .setExtraHTTPHeaders(Map.of("Accept-Language", "en-US"))
    );
    role = "guest";
  }

  private void asUser(String email) {
    asGuest();
    arrange().signInAs(email);
    role = email.substring(0, email.indexOf('.'));
  }

  private void plan(String id, String action, String... fields) {
    arrange().post("/plans", "/plans/" + id + action, PLAN_PATH, fields);
  }

  private void join(String id) {
    String code = ResetDatabase.value("SELECT shortcode FROM plans WHERE id = ?::uuid", id);
    arrange().post("/plans", "/plans/join", "/plans/" + id, "shortCode", code);
  }

  private void askToJoin(String id) {
    arrange().post("/plans", "/plans/" + id + "/join-requests", PLAN_PATH);
  }

  private void respond(String id, String action) {
    String request = ResetDatabase.value(
      "SELECT id FROM plan_join_requests WHERE plan_id = ?::uuid",
      id
    );
    plan(id, "/join-requests/" + request + "/respond", "action", action);
  }

  private void bookmark(String id) {
    open("/plans/" + id + "/public");
    page.locator("[data-plan-id='" + id + "'][aria-pressed='false']").first().click();
    assertThat(page.locator("[data-plan-id='" + id + "']").first())
      .hasAttribute("aria-pressed", "true");
  }

  private void movePlanToThePast(String id) {
    ResetDatabase.update("UPDATE plans SET eventdate = current_date - 10 WHERE id = ?::uuid", id);
    ResetDatabase.update(
      "UPDATE plan_places SET visit_date = current_date - 10 WHERE plan_id = ?::uuid",
      id
    );
  }

  private String userId(String email) {
    return ResetDatabase.value("SELECT id FROM users WHERE email = ?", email);
  }

  private String placeId() {
    return ResetDatabase.value(
      "SELECT place_id FROM plan_places ORDER BY plan_id, sort_order LIMIT 1"
    );
  }

  // --- Lo que se recorre ------------------------------------------------------------------------

  private void visit(String path) {
    open(path);
    // Sin nadie elegido es la prueba del detector, la única que abre páginas en español.
    assertThat(page.locator("html")).hasAttribute("lang", role == null ? "es" : "en");
    read(path);
  }

  private void read(String where) {
    page.waitForLoadState(LoadState.NETWORKIDLE);
    @SuppressWarnings("unchecked")
    List<String> texts = (List<String>) page.evaluate(TEXTS_OF_THE_PAGE);
    for (String text : new LinkedHashSet<>(texts)) {
      List<String> found = spanish.foundIn(text);
      if (!found.isEmpty()) {
        findings.add("%s · %s: «%s» %s".formatted(role, where, text, found));
      }
    }
  }

  private void submitAndRead(String form, String where) {
    page.waitForNavigation(() -> page.locator(form + " [type=submit]").first().click());
    read(where);
  }

  private void assertNothingInSpanish() {
    MatcherAssert.assertThat(
      String.join("\n", new ArrayList<>(findings)),
      findings,
      Matchers.empty()
    );
  }

  /** Abre el diálogo de confirmación, lo lee y lo cierra sin confirmar. */
  private void confirmAndCancel(Locator trigger) {
    trigger.click();
    assertThat(page.locator("#confirm-dialog")).isVisible();
    read("confirmation");
    page.keyboard().press("Escape");
  }

  private void openExplorePlace() {
    page.locator("#explore-app article button").first().click();
    read("explore, a place");
  }

  private void openPlanDialogs(String which) {
    openAndRead(which + ", edit", "#plan-summary button[aria-controls='plan-config-dialog']");
    if (page.locator("#plan-config-dialog").isVisible()) {
      for (Locator tab : page.locator("#plan-config-dialog [role=tab]").all()) {
        tab.click();
        read(which + ", settings tab");
      }
      page.keyboard().press("Escape");
    }
    openAndRead(which + ", participants", ".plan-side button[aria-controls='participants-dialog']");
    openAndRead(which + ", invite", "button[aria-controls='invite-panel']");
    openAndRead(which + ", banned", "button[aria-controls='banned-participants']");
    page.keyboard().press("Escape");
    page.keyboard().press("Escape");
    openAndRead(which + ", requests", ".plan-header button[aria-controls='join-requests-dialog']");
    page.keyboard().press("Escape");
    openAndRead(which + ", add a place", "button[aria-controls='add-place-panel']");
    openAndRead(which + ", a stop", "button.stop-details");
    page.keyboard().press("Escape");
    openAndRead(which + ", share", "button[data-share-plan]");
    page.keyboard().press("Escape");
    page.evaluate("() => { window.print = () => {}; }");
    openAndRead(which + ", print sheet", "button[data-print-plan]");
    Locator delete = page.locator(".plan-primary-actions form[data-confirm-title] [type=submit]");
    if (delete.count() > 0) {
      confirmAndCancel(delete.first());
    }
  }

  /** No todos los planes ofrecen todo: depende de quién mira. */
  private void openAndRead(String where, String selector) {
    Locator trigger = page.locator(selector).first();
    if (trigger.count() > 0 && trigger.isVisible()) {
      trigger.click();
      read(where);
    }
  }

  private void walkThroughTheWizard() {
    visit("/explore?create");
    page.fill("#plan-name", "River trip");
    page.fill("#plan-date", isoDateIn(15));
    Locator next = page.getByRole(
      AriaRole.BUTTON,
      new com.microsoft.playwright.Page.GetByRoleOptions().setName("Next").setExact(true)
    );
    read("wizard, step 1");
    next.click();
    read("wizard, step 2 empty");
    Locator add = page.locator("#explore-app > aside article button[aria-label^='Add ']");
    add.nth(0).click();
    add.nth(1).click();
    read("wizard, step 2");
    add.nth(0).click();
    read("wizard, repeated place");
    page.keyboard().press("Escape");
    next.click();
    page.locator("summary").first().click();
    read("wizard, step 3");
    page.getByLabel("Close form").click();
    read("wizard, discard");
  }
}
