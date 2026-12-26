package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.valhalla.e2e.views.PlansPage;
import com.valhalla.e2e.views.WebPage;
import org.junit.jupiter.api.Test;

public class PlanBanE2E extends E2eBase {

  @Test
  void banAndUnbanFromTheParticipantsDialogPreservesPrivatePlanApproval() {
    arrange().signInAsAdmin();
    PlansPage plans = new PlansPage(page);
    String planId = arrange().createPlan(PlanDraft.named("Plan BAN"));
    String detailUrl = plans.baseUrl() + "/plans/" + planId;
    try (BrowserContext visitor = browser.newContext()) {
      Page guest = visitor.newPage();
      new Arrange(visitor).registerUser("Visitante", "BAN", "visitante.ban@unlam.edu.ar");
      guest.navigate(detailUrl + "/public");
      guest.locator("button:has-text('Solicitar participación')").click();
      new WebPage(guest).waitForPath("/plans");
      page.navigate(detailUrl);
      // [STD] Las solicitudes se responden en su card centrada.
      plans.openRequests();
      page.locator("form[action*='/join-requests/'] button[value='accept']").click();
      guest.navigate(detailUrl);
      assertThat(guest.locator(".plan-header h1")).containsText("Plan BAN");
      // El invitado no tiene el botón de baneados (vive en Participantes con th:if de edición).
      assertThat(guest.locator("[aria-controls='banned-participants']")).hasCount(0);
      // [STD-009/AC-09] "Más opciones" salió de la cabecera: ni menú, ni su trigger.
      assertThat(page.locator("#plan-options-menu")).hasCount(0);
      assertThat(page.locator("[aria-controls='plan-options-menu']")).hasCount(0);
      // [STD] Banear vive en la card centrada de Participantes.
      plans.openParticipants();
      Locator ban = page.locator("form[action$='/participants/ban'] button");
      Locator question = page.locator("#confirm-dialog");
      ban.click();
      // Un toque solo pregunta: a quién, qué le pasa y con el foco en la salida que no cambia nada.
      assertThat(question).containsText("¿Banear a Visitante BAN?");
      assertThat(question).containsText("no puede verlo ni volver a unirse");
      assertThat(page.locator("#confirm-dialog-cancel")).isFocused();
      page.keyboard().press("Escape");
      assertThat(question).isHidden();
      assertThat(page.locator("#participants-dialog")).isVisible();
      assertThat(ban).isFocused();
      guest.reload();
      assertThat(guest.locator(".plan-header h1")).containsText("Plan BAN");
      ban.click();
      page.locator("#confirm-dialog-accept").click();
      new WebPage(page).waitForPath("/plans/" + planId);
      guest.reload();
      assertThat(guest.locator("main")).containsText("Fuiste baneado");
      // El banear es un POST: la página recarga y la card de Participantes vuelve a su estado.
      plans.openParticipants();
      page.locator("[aria-controls='banned-participants']").click();
      assertThat(page.locator("#banned-participants")).isVisible();
      assertThat(page.locator("#banned-participants")).containsText("Visitante BAN");
      assertThat(page.locator("#banned-participants"))
        .not()
        .containsText("visitante.ban@unlam.edu.ar");
      // [STD-010] Escape cierra el diálogo y devuelve el foco al botón de Participantes.
      page.locator("#banned-participants").press("Escape");
      assertThat(page.locator("#banned-participants")).isHidden();
      assertThat(page.locator("[aria-controls='banned-participants']")).isFocused();
      page.locator("[aria-controls='banned-participants']").click();
      page.locator("form[action$='/participants/unban'] button").click();
      guest.navigate(detailUrl + "/public");
      assertThat(guest.locator("button:has-text('Solicitar participación')")).isVisible();
      assertThat(guest.locator(".stop-details")).hasCount(0);
      guest.locator("button:has-text('Solicitar participación')").click();
      new WebPage(guest).waitForPath("/plans");
      page.reload();
      plans.openRequests();
      page.locator("form[action*='/join-requests/'] button[value='accept']").click();
      guest.navigate(detailUrl);
      assertThat(guest.locator(".plan-header h1")).containsText("Plan BAN");
      assertThat(guest.locator(".stop-details")).hasCount(1);
    }
  }

  @Test
  void removingSomeoneFromAPhoneAsksFirstWithFingerSizedButtons() {
    newContext(
      new Browser.NewContextOptions().setViewportSize(390, 844).setIsMobile(true).setHasTouch(true)
    );
    arrange().signInAsAdmin();
    PlansPage plans = new PlansPage(page);
    String planId = arrange().createPlan(PlanDraft.named("Plan con gente"));
    try (BrowserContext visitor = browser.newContext()) {
      new Arrange(visitor).registerUser("Visitante", "Celular", "visitante.cel@unlam.edu.ar");
      Page guest = visitor.newPage();
      guest.navigate(plans.baseUrl() + "/plans/" + planId + "/public");
      guest.locator("button:has-text('Solicitar participación')").click();
      new WebPage(guest).waitForPath("/plans");
    }
    open("/plans/" + planId);
    plans.openRequests();
    page.locator("form[action*='/join-requests/'] button[value='accept']").click();
    plans.openParticipants();
    awaitStyles();

    Locator actions = page.locator(".participant-actions :is(button, select)");
    assertThat(actions).hasCount(4);
    for (Locator action : actions.all()) {
      assertTrue(action.boundingBox().height >= 44, "se toca con el dedo: " + action.innerText());
    }

    Locator remove = page.locator("form[action$='/participants/remove'] button");
    Locator question = page.locator("#confirm-dialog");
    remove.tap();
    assertThat(question).containsText("¿Eliminar a Visitante Celular del plan?");
    assertThat(question).containsText("Puede volver a unirse");
    page.locator("#confirm-dialog-cancel").tap();
    assertThat(question).isHidden();
    page.reload();
    plans.openParticipants();
    assertThat(page.locator("#participants-dialog")).containsText("Visitante Celular");

    remove.tap();
    page.locator("#confirm-dialog-accept").tap();
    assertThat(page.locator("#participants-section")).not().containsText("Visitante Celular");
  }
}
