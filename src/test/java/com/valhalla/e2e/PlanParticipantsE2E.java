package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.valhalla.e2e.views.PlansPage;
import com.valhalla.e2e.views.WebPage;
import org.junit.jupiter.api.Test;

/**
 * [PLN] AC-14/AC-15 (docs/specs/03-PLN.md): el dueño es el único que reasigna roles existentes y
 * el email de los participantes nunca se muestra como texto.
 *
 * <p>El editor se registra en un contexto aparte, acepta la invitación y comprueba que ve el rol
 * como insignia, sin formulario y sin correo. Después el dueño lo degrada a Participante y el
 * editor ve el cambio sin recuperar el control.
 */
public class PlanParticipantsE2E extends E2eBase {

  private static final String PLAN_NAME = "Roles E2E";
  private static final String EDITOR_EMAIL = "editor.participantes@unlam.edu.ar";
  // [STD] La lista completa vive en la card centrada de Participantes.
  private static final String PARTICIPANTS = "#participants-dialog";
  private static final String ROLE_FORM = PARTICIPANTS + " button:has-text('Guardar rol')";

  @Test
  void ownerChangesRoleWhileEditorOnlySeesTheBadgeAndNoEmail() {
    try (BrowserContext editorContext = browser.newContext()) {
      Page editorPage = editorContext.newPage();
      new Arrange(editorContext).registerUser("Editora", "E2E", EDITOR_EMAIL);

      // El dueño crea el plan e invita a la editora con el rol Editor.
      arrange().signInAsAdmin();
      PlansPage plans = new PlansPage(page);
      String planId = arrange().createPlan(PlanDraft.named(PLAN_NAME));
      String detailUrl = plans.baseUrl() + "/plans/" + planId;
      page.navigate(detailUrl);
      // [STD] Invitar es un accordion dentro de la card centrada de Participantes.
      plans.openParticipants();
      page.locator("button[aria-controls='invite-panel']").click();
      page.locator("#invitation-email").fill(EDITOR_EMAIL);
      page.locator("#invitation-role").selectOption("editor");
      page
        .locator(PARTICIPANTS + " form[action*='/participants/invite'] button[type='submit']")
        .click();
      page.waitForLoadState();

      // La editora acepta y entra al detalle.
      editorPage.navigate(plans.baseUrl() + "/plans");
      editorPage.locator("form[action*='/invitations/'] button[value='true']").click();
      editorPage.waitForLoadState();
      editorPage.navigate(detailUrl);
      PlansPage editorPlans = new PlansPage(editorPage);
      editorPlans.waitForDetailPath();
      editorPlans.openParticipants();

      // AC-14/AC-15: insignia visible, sin formulario de rol y sin email como texto.
      Locator editorSection = editorPage.locator(PARTICIPANTS);
      assertThat(editorSection.locator("button:has-text('Guardar rol')")).hasCount(0);
      assertThat(editorSection.locator(".badge:has-text('Editor')")).hasCount(1);
      assertFalse(editorSection.innerText().contains(EDITOR_EMAIL));

      // El dueño sí ve el formulario; su texto visible tampoco expone el correo.
      page.reload();
      plans.openParticipants();
      assertThat(page.locator(ROLE_FORM)).hasCount(1);
      assertFalse(page.locator(PARTICIPANTS).innerText().contains(EDITOR_EMAIL));
      page
        .locator(PARTICIPANTS + " form[action*='/participants/role'] select[name='role']")
        .selectOption("guest");
      page.locator(ROLE_FORM).click();
      page.waitForLoadState();
      plans.openParticipants();
      assertThat(
        page.locator(PARTICIPANTS + " form[action*='/participants/role'] select[name='role']")
      )
        .hasValue("guest");

      // La degradación se ve del lado de la editora, que sigue sin control de roles.
      editorPage.reload();
      editorPlans.openParticipants();
      assertThat(editorPage.locator(PARTICIPANTS + " .badge:has-text('Participante')")).hasCount(1);
      assertThat(editorPage.locator(ROLE_FORM)).hasCount(0);
    }
  }

  @Test
  void aFailedInvitationKeepsWhatWasTypedAndAPendingOneCanBeCancelled() {
    try (BrowserContext guestContext = browser.newContext()) {
      new Arrange(guestContext).registerUser("Invitada", "Pendiente", "invitada.e2e@unlam.edu.ar");
      arrange().signInAsAdmin();
      PlansPage plans = new PlansPage(page);
      open("/plans/" + arrange().createPlan(PlanDraft.named("Plan con invitaciones")));
      Locator dialog = page.locator(PARTICIPANTS);
      Locator email = page.locator("#invitation-email");
      Locator role = page.locator("#invitation-role");
      Locator send = page.locator("#invite-panel button[type='submit']");
      Locator pending = page.locator("#pending-sent-invitations");

      plans.openParticipants();
      assertThat(pending).hasCount(0);
      page.locator("button[aria-controls='invite-panel']").click();
      email.fill("nadie@unlam.edu.ar");
      role.selectOption("editor");
      send.click();
      assertThat(page.locator("#invitation-error"))
        .hasText("No hay una persona registrada con ese correo.");
      assertThat(dialog).isVisible();
      assertThat(email).isFocused();
      assertThat(email).hasValue("nadie@unlam.edu.ar");
      assertThat(role).hasValue("editor");

      email.fill("invitada.e2e@unlam.edu.ar");
      send.click();
      assertThat(page.locator(".planit-toast[role='status']")).containsText("Invitación enviada");
      plans.openParticipants();
      assertThat(pending).containsText("Invitada Pendiente");
      assertThat(pending).containsText("Editor");
      assertFalse(pending.innerText().contains("@"), "el correo no se muestra");

      pending.locator("button:has-text('Cancelar')").click();
      assertThat(page.locator(".planit-toast[role='status']")).containsText("Invitación cancelada");
      assertThat(pending).hasCount(0);
      Page guest = guestContext.newPage();
      guest.navigate(plans.baseUrl() + "/plans");
      assertThat(guest.locator("form[action*='/invitations/']")).hasCount(0);
    }
  }

  @Test
  void leavingAPrivatePlanAsksFirst() {
    try (BrowserContext guestContext = browser.newContext()) {
      new Arrange(guestContext).registerUser("Invitado", "Salida", "salida.e2e@unlam.edu.ar");
      arrange().signInAsAdmin();
      PlansPage plans = new PlansPage(page);
      String planId = arrange().createPlan(PlanDraft.named("Plan para salir"));
      Page guest = guestContext.newPage();
      guest.navigate(plans.baseUrl() + "/plans/" + planId + "/public");
      guest.locator("button:has-text('Solicitar participación')").click();
      new WebPage(guest).waitForPath("/plans");
      open("/plans/" + planId);
      plans.openRequests();
      page.locator("form[action*='/join-requests/'] button[value='accept']").click();
      assertThat(page.locator("#participants-heading")).containsText("2");

      guest.navigate(plans.baseUrl() + "/plans/" + planId);
      Locator leave = guest.locator("form[action$='/leave'] button");
      Locator question = guest.locator("#confirm-dialog");
      leave.click();
      assertThat(question).containsText("¿Salir de Plan para salir?");
      assertThat(question).containsText("una nueva invitación");
      guest.keyboard().press("Escape");
      assertThat(question).isHidden();
      assertThat(leave).isFocused();
      guest.reload();
      assertThat(guest.locator(".plan-header h2")).containsText("Plan para salir");

      leave.click();
      guest.locator("#confirm-dialog-accept").click();
      new WebPage(guest).waitForPath("/plans");
      assertThat(guest.locator(".planit-toast[role='status']")).isVisible();
      page.reload();
      assertThat(page.locator("#participants-heading")).containsText("1");
    }
  }
}
