package com.valhalla.e2e.views;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

public class UsersPage extends WebPage {

  public UsersPage(Page page) {
    super(page);
  }

  public void navigateToUsers() {
    page.navigate(baseUrl() + "/admin/users");
  }

  public String getHeading() {
    return this.getElementText("main h1");
  }

  public int getUserCount() {
    return this.page.locator("tbody tr").count();
  }

  public boolean hasRowWithEmail(String email) {
    return (
      this.page.locator("tbody tr").filter(new Locator.FilterOptions().setHasText(email)).count() >
      0
    );
  }

  public void clickNewUser() {
    this.clickElement("a[href='/admin/users/new']");
  }

  public void clickEditOnRow(String email) {
    this.page.locator("tbody tr")
      .filter(new Locator.FilterOptions().setHasText(email))
      .locator("a:has-text('Editar')")
      .click();
  }

  /** Desactivar cierra sus sesiones: pide confirmacion y sigue al aceptarla. */
  public void clickDeactivateOnRow(String email) {
    this.page.locator("tbody tr")
      .filter(new Locator.FilterOptions().setHasText(email))
      .locator("button:has-text('Desactivar')")
      .click();
    this.acceptConfirmation();
  }

  /** La baja pide confirmacion: borra recien al aceptarla. */
  public void clickDeleteOnRow(String email) {
    this.page.locator("tbody tr")
      .filter(new Locator.FilterOptions().setHasText(email))
      .locator("button:has-text('Eliminar')")
      .click();
    this.acceptConfirmation();
  }

  /** Solo abre la pregunta: la contraseña cambia al aceptarla. */
  public void clickRotatePasswordOnRow(String email) {
    this.page.locator("tbody tr")
      .filter(new Locator.FilterOptions().setHasText(email))
      .locator("button:has-text('Rotar contraseña')")
      .click();
  }

  public void waitForDeactivated(String email) {
    this.page.locator("tbody tr")
      .filter(new Locator.FilterOptions().setHasText(email))
      .locator("span:has-text('Desactivado')")
      .waitFor();
  }
}
