package com.valhalla.e2e.views;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/** Page object for the {@code /admin/places} listing, mirror of {@link UsersPage}. */
public class PlacesAdminPage extends WebPage {

  public PlacesAdminPage(Page page) {
    super(page);
  }

  public void navigateToPlaces() {
    page.navigate(baseUrl() + "/admin/places");
  }

  public String getHeading() {
    return this.getElementText("main h1");
  }

  public void clickNewPlace() {
    this.clickElement("a[href='/admin/places/new']");
  }

  /** El listado va por paginas: un lugar puntual se encuentra con el buscador. */
  public void searchFor(String name) {
    Locator search = page.locator("input[type='search'][name='q']");
    search.fill(name);
    page.waitForNavigation(() -> search.press("Enter"));
  }

  public boolean hasRowWithName(String name) {
    return this.rowWith(name).count() > 0;
  }

  public void clickEditOnRow(String name) {
    this.rowWith(name).locator("a:has-text('Editar')").click();
  }

  /**
   * La baja es el form por fila, que postea {@code _method=DELETE} a /admin/places/{id}/delete.
   * Pide confirmacion: borra recien al aceptarla.
   */
  public void clickDeleteOnRow(String name) {
    this.rowWith(name).locator("button:has-text('Eliminar')").click();
    this.acceptConfirmation();
  }

  private Locator rowWith(String name) {
    return this.page.locator("tbody tr").filter(new Locator.FilterOptions().setHasText(name));
  }
}
