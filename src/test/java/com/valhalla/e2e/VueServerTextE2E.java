package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.valhalla.e2e.views.PlansPage;
import com.valhalla.e2e.views.UserFormPage;
import com.valhalla.e2e.views.UsersPage;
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
    signInAsAdmin();
  }

  @Test
  void aPlanNameWithBracesIsTextInTheDetail() {
    PlansPage plans = new PlansPage(page);
    String name = CODE + " asado";
    String description = "Llevar " + CODE + " sillas";
    plans.createPlanViaExplore(name, description, isoDateIn(30));

    assertThat(page.locator("main h2").first()).hasText(name);
    assertThat(page.locator("#plan-description")).hasText(description);
    assertThat(page.locator("textarea#description")).hasValue(description);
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
