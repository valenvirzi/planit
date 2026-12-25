package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalToIgnoringCase;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;

import com.microsoft.playwright.*;
import com.microsoft.playwright.BrowserContext;
import com.valhalla.e2e.views.UserFormPage;
import com.valhalla.e2e.views.UsersPage;
import java.net.MalformedURLException;
import java.net.URL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class UserViewABME2E extends E2eBase {

  UsersPage usersPage;

  @BeforeEach
  void loginAsAdmin() {
    arrange().signInAsAdmin();
    usersPage = new UsersPage(page);
  }

  @Test
  void shouldListTheSeedAdminAndTheUserItCreates() throws MalformedURLException {
    givenAdminIsOnUsersPage();
    thenShouldSeeHeading("Usuarios");
    thenShouldSeeRowWithEmail("test@unlam.edu.ar");
    whenAdminClicksNewUser();
    thenShouldSeeHeading("Nuevo usuario");
    whenAdminFillsForm("newe2e@unlam.edu.ar", "USER");
    whenAdminClicksCreate();
    thenShouldBeRedirectedToUsersList();
    thenShouldSeeRowWithEmail("newe2e@unlam.edu.ar");
  }

  @Test
  void shouldEditExistingUser() throws MalformedURLException {
    givenAUserExists("editable@unlam.edu.ar");
    givenAdminIsOnUsersPage();

    whenAdminClicksEditOnRow("editable@unlam.edu.ar");
    thenShouldSeeHeading("Editar usuario");
    whenAdminFillsForm("edited@unlam.edu.ar", "ADMIN");
    whenAdminClicksUpdate();
    thenShouldBeRedirectedToUsersList();
    thenShouldSeeRowWithEmail("edited@unlam.edu.ar");
  }

  @Test
  void shouldDeactivateAndThenDeleteUser() throws MalformedURLException {
    givenAUserExists("deactivatable@unlam.edu.ar");
    givenAdminIsOnUsersPage();
    thenShouldSeeRowWithEmail("deactivatable@unlam.edu.ar");

    whenAdminClicksDeactivateOnRow("deactivatable@unlam.edu.ar");
    thenShouldBeRedirectedToUsersList();
    thenShouldSeeInactiveOnRow("deactivatable@unlam.edu.ar");

    whenAdminClicksDeleteOnRow("deactivatable@unlam.edu.ar");
    thenShouldBeRedirectedToUsersList();
    thenShouldNotSeeRowWithEmail("deactivatable@unlam.edu.ar");
  }

  /** Rotar deja a la persona sin su contraseña: la pregunta dice de quien es y cancelar no cambia nada. */
  @Test
  void shouldRotateAPasswordOnlyAfterConfirmingWhoseItIs() throws MalformedURLException {
    String email = "rotable@unlam.edu.ar";
    givenAUserExists(email);
    givenAdminIsOnUsersPage();
    Locator question = page.locator("#confirm-dialog");
    Locator newPassword = page.locator("code");

    usersPage.clickRotatePasswordOnRow(email);
    assertThat(question.getAttribute("role"), is("alertdialog"));
    assertThat(question.textContent(), containsString("¿Rotar la contraseña de Test User?"));
    assertThat(question.textContent(), containsString("La contraseña actual de " + email));
    assertThat(focusedId(), is("confirm-dialog-cancel"));

    // Enter sobre la opcion segura cancela, y el foco vuelve al boton de la fila.
    page.keyboard().press("Enter");
    assertThat(question.isVisible(), is(false));
    assertThat(
      page.evaluate("() => document.activeElement.getAttribute('aria-label')"),
      is("Rotar contraseña: " + email)
    );

    usersPage.clickRotatePasswordOnRow(email);
    page.keyboard().press("Escape");
    assertThat(question.isVisible(), is(false));
    assertThat(newPassword.count(), is(0));
    thenPasswordStillWorks(email);

    usersPage.clickRotatePasswordOnRow(email);
    usersPage.acceptConfirmation();
    newPassword.waitFor();
    assertThat(newPassword.textContent().isBlank(), is(false));
  }

  // --- given ---

  /** Registered from a context of its own, so the admin session of the page stays as it is. */
  private void givenAUserExists(String email) {
    try (BrowserContext other = browser.newContext()) {
      new Arrange(other).registerUser("Test", "User", email);
    }
  }

  private void givenAdminIsOnUsersPage() throws MalformedURLException {
    usersPage.navigateToUsers();
    usersPage.waitForPath("/admin/users");
    URL url = usersPage.getCurrentUrl();
    assertThat(url.getPath(), matchesPattern("^/admin/users(?:;jsessionid=[^/\\s]+)?$"));
  }

  // --- when ---

  private void whenAdminClicksNewUser() {
    usersPage.clickNewUser();
  }

  private void whenAdminClicksEditOnRow(String email) {
    usersPage.clickEditOnRow(email);
  }

  private void whenAdminClicksDeactivateOnRow(String email) {
    usersPage.clickDeactivateOnRow(email);
  }

  private void whenAdminClicksDeleteOnRow(String email) {
    usersPage.clickDeleteOnRow(email);
  }

  private void whenAdminFillsForm(String email, String role) {
    UserFormPage formPage = new UserFormPage(context.pages().get(0));
    formPage.typeFirstName("Test");
    formPage.typeLastName("User");
    formPage.typeEmail(email);
    formPage.selectRole(role);
  }

  private void whenAdminClicksCreate() {
    UserFormPage formPage = new UserFormPage(context.pages().get(0));
    formPage.clickCreate();
  }

  private void whenAdminClicksUpdate() {
    UserFormPage formPage = new UserFormPage(context.pages().get(0));
    formPage.clickCreate();
  }

  // --- then ---

  private Object focusedId() {
    return page.evaluate("() => document.activeElement.id");
  }

  private void thenPasswordStillWorks(String email) {
    try (BrowserContext other = browser.newContext()) {
      new Arrange(other).signInAs(email);
    }
  }

  private void thenShouldSeeHeading(String expected) throws MalformedURLException {
    String heading;
    String path = usersPage.getCurrentUrl().getPath();
    boolean onFormPage = path.contains("/users/new") || path.matches(".*/users/[0-9a-f-]{36}/edit");
    if (onFormPage) {
      heading = new UserFormPage(context.pages().get(0)).getHeading();
    } else {
      heading = usersPage.getHeading();
    }
    assertThat(heading, equalToIgnoringCase(expected));
  }

  private void thenShouldSeeRowWithEmail(String email) {
    usersPage.waitForPath("/admin/users");
    assertThat(usersPage.hasRowWithEmail(email), is(true));
  }

  private void thenShouldNotSeeRowWithEmail(String email) {
    usersPage.waitForPath("/admin/users");
    assertThat(usersPage.hasRowWithEmail(email), is(false));
  }

  private void thenShouldBeRedirectedToUsersList() {
    usersPage.waitForPath("/admin/users");
  }

  private void thenShouldSeeInactiveOnRow(String email) {
    usersPage.waitForDeactivated(email);
  }
}
