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

  public void clickDeactivateOnRow(String email) {
    this.page.locator("tbody tr")
      .filter(new Locator.FilterOptions().setHasText(email))
      .locator("button:has-text('Desactivar')")
      .click();
  }

  /** La baja pide confirmacion, y Playwright descarta los dialogos que nadie atiende. */
  public void clickDeleteOnRow(String email) {
    this.page.onceDialog(dialog -> dialog.accept());
    this.page.locator("tbody tr")
      .filter(new Locator.FilterOptions().setHasText(email))
      .locator("button:has-text('Eliminar')")
      .click();
  }

  public void waitForDeactivated(String email) {
    this.page.locator("tbody tr")
      .filter(new Locator.FilterOptions().setHasText(email))
      .locator("span:has-text('Inactivo')")
      .waitFor();
  }
}
