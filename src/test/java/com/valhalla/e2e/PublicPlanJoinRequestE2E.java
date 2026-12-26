package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.valhalla.e2e.views.PlansPage;
import com.valhalla.e2e.views.WebPage;
import org.junit.jupiter.api.Test;

public class PublicPlanJoinRequestE2E extends E2eBase {

  @Test
  void E01_publicUrlRequestAndAcceptanceGrantPrivatePlanAccess() {
    arrange().signInAsAdmin();
    PlansPage plans = new PlansPage(page);
    String planId = arrange().createPlan(PlanDraft.named("Encuentro privado PET"));
    String publicUrl = plans.baseUrl() + "/plans/" + planId + "/public";

    try (BrowserContext visitor = browser.newContext()) {
      Page visitorPage = visitor.newPage();
      new Arrange(visitor).registerUser("Solicitante", "PET", "solicitante.pet@unlam.edu.ar");
      visitorPage.navigate(publicUrl);
      assertThat(visitorPage.locator("main h1")).hasText("Encuentro privado PET");
      assertThat(visitorPage.locator(".stop-details")).hasCount(0);
      visitorPage.locator("button:has-text('Solicitar participación')").click();
      new WebPage(visitorPage).waitForPath("/plans");
      assertThat(visitorPage.locator(".planit-toast[role='status']"))
        .containsText("Solicitud enviada");
      assertThat(visitorPage.locator("#sent-requests a")).hasText("Encuentro privado PET");

      visitorPage.navigate(publicUrl);
      assertThat(visitorPage.locator("main [role='status']"))
        .containsText("Ya enviaste tu solicitud");

      // El link de la notificación deja el botón de aceptar a la vista, sin otro toque.
      open("/plans/" + planId + "#join-requests-heading");
      assertThat(page.locator("#join-requests-dialog")).isVisible();
      page.locator("form[action*='/join-requests/'] button[value='accept']").click();
      assertThat(page.locator(".planit-toast[role='status']")).containsText("Solicitud aceptada.");
      assertThat(page.locator("form[action*='/join-requests/']")).hasCount(0);
      assertThat(page.locator("[aria-controls='join-requests-dialog']")).hasCount(0);
      visitorPage.navigate(new PlansPage(visitorPage).baseUrl() + "/plans");
      assertThat(visitorPage.locator("#sent-requests")).hasCount(0);
      visitorPage.navigate(publicUrl);
      new PlansPage(visitorPage).waitForDetailPath();
      assertThat(visitorPage.locator(".plan-header h1")).containsText("Encuentro privado PET");
      assertThat(visitorPage.locator(".stop-details")).hasCount(1);
    }
  }
}
