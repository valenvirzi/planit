package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThan;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.valhalla.e2e.views.PlansPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Browser coverage of the plan CRUD.
 *
 * <p>E2eBase wipes the database before every test, so the seeded admin is the only account that
 * exists and it owns everything it creates. The session comes from {@link Arrange#signInAsAdmin()}
 * instead of hardcoded URLs: {@code /plans} is behind Spring Security, and the old suite navigated
 * to it straight from {@code about:blank} and then asserted on whatever page it got.
 */
public class PlansViewE2E extends E2eBase {

  private static final String PLAN_NAME = "Viaje E2E de prueba";

  private PlansPage plans;

  @BeforeEach
  void signInAndOpenPlans() {
    arrange().signInAsAdmin();
    this.plans = new PlansPage(page);
  }

  @Test
  void T_PLN_014_crearPlan_loMuestraEnElListadoYEnElDetalle() {
    this.plans.createPlanViaExplore(PLAN_NAME, "Un viaje de prueba", isoDateIn(30));

    this.plans.navigateToPlans();
    this.plans.waitForPath("/plans");
    assertThat(this.plans.getPlanCount(), is(1));
    assertThat(this.plans.hasPlanNamed(PLAN_NAME), is(true));

    this.plans.clickDetailOnCard(PLAN_NAME);
    this.plans.waitForDetailPath();
    assertThat(this.plans.getDetailHeading(), containsString(PLAN_NAME));
  }

  @Test
  void T_PLN_015_borrarDesdeLaListado_haceDesaparecerElPlan() {
    arrange().createPlan(PlanDraft.named(PLAN_NAME));

    this.plans.navigateToPlans();
    this.plans.waitForPath("/plans");
    assertThat(
      "the delete button is only meaningful with a row to delete",
      this.plans.getPlanCount(),
      is(1)
    );

    this.plans.deletePlanNamed(PLAN_NAME);
    this.plans.waitForPath("/plans");

    // Counting rows instead of grepping the markup: the plan name is also in the delete form's
    // action URL, so the old "the page does not contain the name" assertion passed even when the
    // row was still on screen.
    assertThat(this.plans.getPlanCount(), is(0));
    assertThat(this.plans.hasPlanNamed(PLAN_NAME), is(false));
  }

  @Test
  void T_PLN_016_losPasadosQuedanPlegadosYSeAbrenConElTeclado() {
    arrange().createPlan(PlanDraft.named("Ya pasó").on(isoDateIn(-10)));
    arrange().createPlan(PlanDraft.named("Después").on(isoDateIn(20)));
    arrange().createPlan(PlanDraft.named("Antes").on(isoDateIn(5)));

    this.plans.navigateToPlans();
    Locator past = page.locator("[data-plan-group='past']");
    assertThat(
      page.locator("[data-plan-group='upcoming'] h3").allTextContents(),
      contains("Antes", "Después")
    );
    PlaywrightAssertions.assertThat(past.locator("h3")).isHidden();

    past.locator("summary").focus();
    page.keyboard().press("Enter");
    PlaywrightAssertions.assertThat(past.locator("h3")).isVisible();
    PlaywrightAssertions.assertThat(past.locator("h3")).hasText("Ya pasó");
  }

  @Test
  void T_PLN_017_enUnTelefonoLaInvitacionEstaAntesQueLaListaYLosAccesosEntran() {
    String planId = arrange().createPlan(PlanDraft.named("Noche de cine"));
    newContext();
    arrange().registerUser("Invitada", "E2E", "invitada.lista@unlam.edu.ar");
    arrange().createPlan(PlanDraft.named(PLAN_NAME));
    newContext();
    arrange().signInAsAdmin();
    arrange().invite(planId, "invitada.lista@unlam.edu.ar", "guest");
    newContext();
    arrange().signInAs("invitada.lista@unlam.edu.ar");

    this.plans = new PlansPage(page);
    page.setViewportSize(320, 568);
    this.plans.navigateToPlans();
    awaitStyles();
    Locator accept = page.locator("form[action*='/invitations/'] button[value='true']");
    double firstCard = page.locator("[data-plan-card]").first().boundingBox().y;
    assertThat(accept.boundingBox().y, is(lessThan(firstCard)));
    assertThat(
      (Boolean) page.evaluate("() => document.documentElement.scrollWidth <= innerWidth"),
      is(true)
    );

    accept.click();
    this.plans.waitForPath("/plans");
    PlaywrightAssertions
      .assertThat(page.locator("[data-plan-card='participating']"))
      .containsText("Organiza");

    page.locator("main").getByText("Mi calendario").click();
    this.plans.waitForPath("/plans/calendar");
  }
}
