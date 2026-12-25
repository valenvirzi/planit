package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

import com.valhalla.e2e.views.WebPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** [PET] El link de invitación que llega por correo: qué dice, aceptarlo y rechazarlo (21-PET). */
public class InvitationLinkE2E extends E2eBase {

  private static final String PLAN_NAME = "Noche de juegos E2E";
  private static final String GUEST = "invitada.link@unlam.edu.ar";
  private static final String UNAVAILABLE = "Esta invitación no está disponible";

  private String planId;
  private String link;

  @BeforeEach
  void inviteTheGuest() {
    arrange().registerUser("Inés", "Invitada", GUEST);
    newContext();
    arrange().signInAsAdmin();
    planId = arrange().createPlan(PlanDraft.named(PLAN_NAME).on(isoDateIn(30)));
    arrange().invite(planId, GUEST, "editor");
    link = ResetDatabase.invitationLinkOf(GUEST);
    newContext();
  }

  @Test
  void guestSignsInSeesTheInvitationAndAcceptsIt() {
    open(link);
    page.fill("#email", GUEST);
    page.fill("#password", Arrange.PASSWORD);
    page.click("#btn-login");

    assertThat(page.locator("main h1")).hasText("Admin Test te invita a “" + PLAN_NAME + "”");
    assertThat(page.locator("main dl")).containsText("Editor");
    page.click("button:text-is('Aceptar')");

    new WebPage(page).waitForPath("/plans/" + planId);
    open(link);
    assertThat(page.locator("main h1")).hasText(UNAVAILABLE);
  }

  @Test
  void guestRejectsTheInvitationAndTheLinkStopsWorking() {
    arrange().signInAs(GUEST);
    open(link);
    page.click("button:text-is('Rechazar')");

    new WebPage(page).waitForPath("/plans");
    assertThat(page.locator("body")).containsText("Invitación rechazada.");
    assertThat(page.locator("main")).not().containsText(PLAN_NAME);
    open(link);
    assertThat(page.locator("main h1")).hasText(UNAVAILABLE);
    assertThat(page.locator("main a[href='/plans']")).isVisible();
  }

  @Test
  void anotherAccountLearnsNothingAboutThePlan() {
    arrange().registerUser("Otra", "Persona", "otra.link@unlam.edu.ar");
    open(link);

    String text = page.locator("main").innerText();
    assertThat(text, containsString(UNAVAILABLE));
    assertThat(text, not(containsString(PLAN_NAME)));
    assertThat(page.locator("main form").count(), is(0));
  }
}
