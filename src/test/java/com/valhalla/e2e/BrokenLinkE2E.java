package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Response;
import com.valhalla.e2e.views.PlansPage;
import java.util.regex.Pattern;
import org.hamcrest.MatcherAssert;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;

/** Quien llega con un link que no sirve, o que no es para esa persona, sabe qué pasó y sigue. */
public class BrokenLinkE2E extends E2eBase {

  private static final String MISSING_PLAN = "/plans/00000000-0000-0000-0000-000000000000";

  @Test
  void aGuestWithABrokenLinkGetsAnExplanationAndAWayOut() {
    String baseUrl = new PlansPage(page).baseUrl();
    for (String path : new String[] { MISSING_PLAN, MISSING_PLAN + "/public", "/plans/01a2ac0e" }) {
      Response response = page.navigate(baseUrl + path);
      MatcherAssert.assertThat(path, response.status(), Matchers.is(404));
      assertThat(page.locator("main"))
        .containsText("Este plan ya no existe o el link está incompleto");
    }

    page.navigate(baseUrl + "/nope");
    assertThat(page.locator("main h1")).hasText("Esta página no existe");
    page.locator("main a:has-text('Ver planes públicos')").click();
    assertThat(page).hasURL(Pattern.compile("/for-you$"));
  }

  @Test
  void someoneOutsideThePlanSeesThePublicViewAndAWrongCodeIsExplained() {
    arrange().signInAsAdmin();
    String planId = arrange().createPlan(PlanDraft.named("Plan ajeno").published());
    newContext();
    arrange().registerUser("Visita", "E2E", "visita.link@unlam.edu.ar");
    String baseUrl = new PlansPage(page).baseUrl();

    page.navigate(baseUrl + "/plans/" + planId);
    assertThat(page).hasURL(Pattern.compile(planId + "/public$"));
    assertThat(page.locator("button:has-text('Unirme al plan')")).isVisible();

    page.navigate(baseUrl + "/plans");
    page.locator("#shortCode").fill("ZZZZZZZZ");
    page.locator("form[action$='/plans/join'] button").click();
    assertThat(page.locator("#join-code-error")).containsText("No encontramos ningún plan");
    assertThat(page.locator("#shortCode")).hasValue("ZZZZZZZZ");
    assertThat(page.locator("#shortCode")).isFocused();
    assertThat(page.locator("#shortCode")).hasAttribute("aria-invalid", "true");
    page.reload();
    assertThat(page.locator("main [role=alert]")).hasCount(0);
  }
}
