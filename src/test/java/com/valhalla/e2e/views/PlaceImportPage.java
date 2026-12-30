package com.valhalla.e2e.views;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;
import java.util.List;

/**
 * Page object for {@code /admin/places/import}: la lista de POIs, los markers del mapa y el mensaje
 * de error. La lista es la via de texto para elegir un punto, igual que el click en el marker.
 */
public class PlaceImportPage extends WebPage {

  public PlaceImportPage(Page page) {
    super(page);
  }

  public void navigateToImport() {
    page.navigate(baseUrl() + "/admin/places/import");
  }

  /**
   * Espera a que la lista tenga exactamente {@code count} POIs: el fetch resuelve despues del load.
   * Antes de que Vue monte, la plantilla cruda ya tiene un {@code li}: esa no cuenta.
   */
  public void waitForPois(int count) {
    page.waitForFunction(
      "(n) => !document.querySelector('#place-import-app[v-cloak]') &&" +
      " document.querySelectorAll('#place-import-app > aside ul li').length === n",
      count
    );
  }

  /** El boton se habilita cuando el mapa ya tiene un area (y esa area toca la ciudad). */
  public void waitForLoadButton() {
    page.waitForSelector("#load-pois:not([disabled])");
  }

  public void clickLoad() {
    this.clickElement("#load-pois");
  }

  /** El buscador existe recien cuando hay una lista que filtrar. */
  public boolean hasSearchInput() {
    return page.locator("#poi-search").count() > 0;
  }

  public String hintText() {
    return this.getElementText("#zone-never-loaded").trim();
  }

  /** Lo que el boton va a hacer: la primera vez trae, despues actualiza la zona. */
  public String buttonLabel() {
    return this.getElementText("#load-pois").trim();
  }

  /** Aviso de que la zona (y el tipo) que se mira nunca se cargo. */
  public void waitForNeverLoadedNotice() {
    page.waitForSelector("#zone-never-loaded");
  }

  public boolean hasNeverLoadedNotice() {
    return page.locator("#zone-never-loaded").count() > 0;
  }

  /** Frescura de lo guardado: solo aparece cuando la zona ya se cargo alguna vez. */
  public void waitForFreshnessNotice() {
    page.waitForSelector("#zone-freshness");
  }

  public boolean hasFreshnessNotice() {
    return page.locator("#zone-freshness").count() > 0;
  }

  public String freshnessText() {
    return this.getElementText("#zone-freshness").trim();
  }

  public void waitForError() {
    page.waitForSelector("#place-import-app > aside p[role='alert']");
  }

  public int poiCount() {
    return page.locator("#place-import-app > aside ul li").count();
  }

  public String statusText() {
    return this.getElementText("#place-import-app > aside p[aria-live='polite']").trim();
  }

  /**
   * Los puntos sueltos del mapa. Un POI sin coordenadas no se dibuja y los que caen juntos se
   * agrupan, asi que el total puede ser menor que el de la lista.
   */
  public int markerCount() {
    return page.locator("#map path.leaflet-interactive").count();
  }

  /** La cantidad que muestra cada grupo de puntos. */
  public List<String> groupLabels() {
    return page.locator("#map .poi-group").allInnerTexts();
  }

  public void clickFirstGroup() {
    page.locator("#map .poi-group").first().click();
  }

  public void waitForMarkers(int count) {
    page.waitForFunction(
      "(n) => document.querySelectorAll('#map path.leaflet-interactive').length === n",
      count
    );
  }

  /** El elegido esta en el mapa con su aro, y ni el panel, ni un grupo, ni el borde lo tapan. */
  public void waitForRingInSight() {
    page.waitForFunction(
      "() => {" +
      " const ring = document.querySelector('#map .poi-ring')?.getBoundingClientRect();" +
      " const panel = document.querySelector('#poi-preview')?.getBoundingClientRect();" +
      " const map = document.querySelector('#map').getBoundingClientRect();" +
      " if (!ring || !panel) return false;" +
      " const covered = ring.left < panel.right && ring.right > panel.left &&" +
      "   ring.top < panel.bottom && ring.bottom > panel.top;" +
      " const top = document.elementFromPoint(" +
      "   (ring.left + ring.right) / 2, (ring.top + ring.bottom) / 2);" +
      " return top?.classList.contains('poi-dot') && !covered && ring.left >= map.left && ring.right <= map.right &&" +
      "   ring.top >= map.top && ring.bottom <= map.bottom;" +
      "}"
    );
  }

  public int moves() {
    return moveCount();
  }

  public void waitForMoveAfter(int before) {
    page.waitForFunction("(n) => Number(document.querySelector('#map').dataset.moves) > n", before);
  }

  /** Marca la fila de un punto para crearlo junto con otros. */
  public void choose(String name) {
    page.getByLabel("Elegir " + name).check();
  }

  public boolean isChosen(String name) {
    return page.getByLabel("Elegir " + name).isChecked();
  }

  public void chooseAll() {
    page.locator("#poi-select-all").check();
  }

  public boolean hasCreateChosen() {
    return page.locator("#poi-create-chosen").count() > 0;
  }

  public boolean canChooseCity() {
    return page.locator("#import-city").isEnabled();
  }

  public void chooseCity(String name) {
    page.locator("#import-city").selectOption(new SelectOption().setLabel(name));
  }

  public String createChosenLabel() {
    return this.getElementText("#poi-create-chosen").trim();
  }

  public void clickCreateChosen() {
    this.clickElement("#poi-create-chosen");
  }

  public void doubleClickCreateChosen() {
    page.locator("#poi-create-chosen").dblclick();
  }

  public String waitForCreateResult() {
    page.waitForSelector("#import-result");
    return this.getElementText("#import-result").trim();
  }

  /** El aviso de los elegidos que ya no estan en la lista. */
  public String waitForSelectionNote() {
    page.waitForSelector("#poi-selection-note");
    return this.getElementText("#poi-selection-note").trim();
  }

  public void waitForSavedLink() {
    page.waitForSelector("#poi-saved-link");
  }

  public void clickSavedLink() {
    this.clickElement("#poi-saved-link");
  }

  /** Lo que tiene el foco: su id, o su texto si no tiene. */
  public String focusedElement() {
    return page
      .evaluate("() => document.activeElement.id || document.activeElement.textContent.trim()")
      .toString();
  }

  /** Las pestañas del celular: "list" o "map". */
  public void openTab(String tab) {
    this.clickElement("#tab-" + tab);
  }

  public boolean isListVisible() {
    return page.locator("#import-tag").isVisible();
  }

  public boolean isMapVisible() {
    return page.locator("#map").isVisible();
  }

  public boolean hasError() {
    return page.locator("#place-import-app > aside p[role='alert']").count() > 0;
  }

  public String errorText() {
    return this.getElementText("#place-import-app > aside p[role='alert']").trim();
  }

  public void selectPoi(String name) {
    page
      .locator("#place-import-app > aside ul li a")
      .filter(new Locator.FilterOptions().setHasText(name))
      .click();
  }

  /** El click en un marker del mapa: abre el mismo panel que la fila, sin navegar. */
  public void clickFirstMarker() {
    page.locator("#map path.leaflet-interactive").first().click();
  }

  /** El panel de vista previa, superpuesto al mapa. */
  public void waitForPreview() {
    page.waitForSelector("#poi-preview");
  }

  public boolean hasPreview() {
    return page.locator("#poi-preview").count() > 0;
  }

  public String previewName() {
    return this.getElementText("#poi-preview h2").trim();
  }

  /** Todo el texto del panel, con los espacios colapsados para comparar por contenido. */
  public String previewText() {
    return this.getElementText("#poi-preview").replaceAll("\\s+", " ").trim();
  }

  public String previewAddress() {
    return this.getElementText("#poi-preview-address").trim();
  }

  public String previewHours() {
    return this.getElementText("#poi-preview-hours").trim();
  }

  public String previewPhone() {
    return this.getElementText("#poi-preview-phone").trim();
  }

  public String previewWebsite() {
    return this.getElementText("#poi-preview-website").trim();
  }

  public String previewCoordinates() {
    return this.getElementText("#poi-preview-coordinates").trim();
  }

  /** Color ya resuelto del punto de categoria: el mismo token que pinta el marker. */
  public String previewCategoryColor() {
    return page
      .locator("#poi-preview-category-dot")
      .evaluate("el => getComputedStyle(el).backgroundColor")
      .toString();
  }

  /** Las filas que ya son un lugar del catalogo. */
  public int savedBadgeCount() {
    return page.locator("#place-import-app > aside ul li [data-saved-badge]").count();
  }

  public boolean hasCreateAction() {
    return page.locator("#poi-create").count() > 0;
  }

  public void clickCreateFromPreview() {
    this.clickElement("#poi-create");
  }

  public void clickEditBeforeCreating() {
    this.clickElement("#poi-edit");
  }

  /** Href del link al lugar ya guardado, tal como lo escribio la vista. */
  public String savedPlaceHref() {
    return page.locator("#poi-saved-link").getAttribute("href");
  }

  public void closePreview() {
    this.clickElement("#poi-preview-close");
    page.waitForFunction("() => !document.querySelector('#poi-preview')");
  }

  /** Filtro local por nombre: escribe en el input y Vue re-renderiza la lista. */
  public void filterByName(String term) {
    this.typeIntoElement("#poi-search", term);
  }

  /**
   * Arrastra el mapa {@code dx} px desde el centro: es el gesto real de panear. Espera a que Leaflet
   * cierre el movimiento (inclusive la inercia) antes de devolver, asi dos arrastres seguidos no se
   * pisan.
   */
  public void dragMap(int dx) {
    int before = moveCount();
    var map = page.locator("#map").boundingBox();
    double y = map.y + map.height / 2;
    double from = map.x + map.width / 2;
    page.mouse().move(from, y);
    page.mouse().down();
    page.mouse().move(from + dx, y, new Mouse.MoveOptions().setSteps(10));
    page.mouse().up();
    page.waitForFunction("(n) => Number(document.querySelector('#map').dataset.moves) > n", before);
  }

  private int moveCount() {
    return Integer.parseInt(page.locator("#map").getAttribute("data-moves"));
  }

  /**
   * Acerca el mapa hasta {@code level} con el control de zoom de Leaflet. Espera a que el zoom
   * nuevo se refleje en {@code #map[data-zoom]} antes del click siguiente: con animacion en curso
   * Leaflet ignora clicks y el test se volveria flaky.
   */
  public void zoomTo(int level) {
    while (true) {
      int current = Integer.parseInt(page.locator("#map").getAttribute("data-zoom"));
      if (current >= level) {
        return;
      }
      this.clickElement("a.leaflet-control-zoom-in");
      page.waitForFunction(
        "(zoom) => document.querySelector('#map').dataset.zoom === String(zoom)",
        current + 1
      );
    }
  }
}
