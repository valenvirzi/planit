package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.valhalla.e2e.views.UserFormPage;
import com.valhalla.e2e.views.UsersPage;
import com.valhalla.e2e.views.WebPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * [SEC] El texto que escribe una persona se muestra tal cual en el navegador de las demás. Con
 * llaves dobles, Vue lo ejecutaba: el título decía 49 en vez de {@code {{ 7 * 7 }}}, y en lugar de
 * una cuenta podía ir cualquier código. {@code VueServerTextTest} cuida la regla en las fuentes;
 * esto comprueba el resultado en las dos páginas donde más duele.
 */
public class VueServerTextE2E extends E2eBase {

  private static final String CODE = "{{ 7 * 7 }}";

  @BeforeEach
  void signIn() {
    arrange().signInAsAdmin();
  }

  @Test
  void aPlanNameWithBracesIsTextInTheDetail() {
    String name = CODE + " asado";
    String description = "Llevar " + CODE + " sillas";
    open("/plans/" + arrange().createPlan(PlanDraft.named(name).describedAs(description)));

    assertThat(page.locator("main h1")).hasText(name);
    assertThat(page.locator("#plan-description")).hasText(description);
    assertThat(page.locator("textarea#description")).hasValue(description);
  }

  @Test
  void aNameWithBracesIsTextInTheButtonsThatAnswerItsRequest() {
    String planId = arrange().createPlan(PlanDraft.named("Encuentro privado"));
    try (BrowserContext visitor = browser.newContext()) {
      new Arrange(visitor).registerUser(CODE, "Peralta", "llaves.pet@unlam.edu.ar");
      Page visitorPage = visitor.newPage();
      visitorPage.navigate(WebPage.serverUrl() + "/plans/" + planId + "/public");
      visitorPage.locator("button:has-text('Solicitar participación')").click();
      new WebPage(visitorPage).waitForPath("/plans");
    }

    open("/plans/" + planId + "#join-requests-heading");

    Locator request = page.locator("#join-requests-dialog form");
    assertThat(request.locator("[value='accept']"))
      .hasAccessibleName("Aceptar a " + CODE + " Peralta");
    assertThat(request.locator("[value='reject']"))
      .hasAccessibleName("Rechazar a " + CODE + " Peralta");
  }

  @Test
  void aUserNameWithBracesIsTextInTheAdminTableAndDeletingAsksFirst() {
    UsersPage users = new UsersPage(page);
    String email = "llaves@unlam.edu.ar";
    users.navigateToUsers();
    users.clickNewUser();
    UserFormPage form = new UserFormPage(page);
    form.typeFirstName(CODE);
    form.typeLastName("Llaves");
    form.typeEmail(email);
    form.selectRole("USER");
    form.clickCreate();

    Locator row = page.locator(
      "tbody tr",
      new com.microsoft.playwright.Page.LocatorOptions().setHasText(email)
    );
    assertThat(row.locator("td").first()).hasText(CODE + " Llaves");

    // Cancelar la confirmación no borra nada: Playwright descarta el diálogo si nadie lo acepta.
    row.getByText("Eliminar").click();
    page.reload();
    assertThat(row).hasCount(1);
  }
}
