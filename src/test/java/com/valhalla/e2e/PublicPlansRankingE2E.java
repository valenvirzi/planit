package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;

import com.microsoft.playwright.Locator;
import com.valhalla.presentation.shared.LoginRedirects;
import org.junit.jupiter.api.Test;

/**
 * [TOP] E-01 (17-TOP.md): the feed ranks public plans by popularity, so a plan with real ratings
 * leads one without any.
 *
 * <p>The test builds its own fixture, like {@link RatingE2E}: {@code E2eBase} wipes the database
 * before every test and re-seeds only the admin and the places, while
 * {@code PublicPlanDataSeeder} is off outside {@code docker-dev.sh}. The admin creates both plans,
 * a freshly registered visitor rates one of them, and the feed that visitor sees must put the rated
 * plan first.
 *
 * <p>The unrated plan is created first, sorts first by name and carries the earlier date, so any
 * ordering that ignored ratings would leave it on top: only the popularity rank can move it down.
 *
 */
public class PublicPlansRankingE2E extends E2eBase {

  private static final String UNRATED_PLAN = "Asado sin votos E2E";
  private static final String RATED_PLAN = "Milonga calificada E2E";

  @Test
  void T_TOP_001_elPlanCalificadoLideraElFeed() {
    // --- arrange: both public plans come from the admin's session.
    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named(UNRATED_PLAN).on(isoDateIn(1)).published());
    String ratedId = arrange()
      .createPlan(PlanDraft.named(RATED_PLAN).on(isoDateIn(30)).published());

    // --- act: a different visitor registers and rates the second plan 5 stars.
    newContext();
    arrange().registerUser("Valeria", "Ranking", "visitante.top@unlam.edu.ar");
    open("/plans/" + ratedId + "/public");
    rateFiveStars();
    assertThat(page.locator("body").innerText(), containsString("1 calificación"));

    // --- assert: the rated plan leads the feed; the unrated one drops to second place.
    open(LoginRedirects.USER_LANDING);
    Locator cards = page.locator("main article");
    assertThat(cards.count(), is(2));
    assertThat(
      "el plan calificado va primero",
      cards.first().innerText(),
      containsString(RATED_PLAN)
    );
    assertThat(cards.nth(1).innerText(), containsString(UNRATED_PLAN));
    // AC-07: the card keeps showing the aggregate that earned it the first place.
    assertThat(cards.first().innerText(), containsString("1 calificación"));
  }

  /**
   * One click on the first star option votes 5: the radio group renders 5..1 and the change
   * handler submits the form, so the wait is the radio re-rendered checked by the POST response.
   */
  private void rateFiveStars() {
    page.locator(".rating-star-option").first().click();
    page.waitForSelector("input[name='score'][value='5']:checked");
  }
}
