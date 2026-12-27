package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitUntilState;
import com.valhalla.e2e.views.WebPage;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * [PROF] Browser coverage del perfil (docs/specs/11-PROF.md, E-01..E-04): el menú del navbar abre
 * el modal, "Ver perfil" llega a la URL con id, el editor persiste visible con el aviso, la vista
 * pública funciona con y sin sesión. Extra de esta ronda: la guardia de z-order del modal en
 * /explore, cuya barra sticky tapaba el panel.
 *
 * <p>[MARK] "Guardados" ya no es un "Pronto": es un link activo al ancla del perfil propio.
 *
 * <p>[FOLLOW] E-02 (docs/specs/19-FOLLOW.md): "Siguiendo" ya es un link a `/profile#follow`, y la
 * vista pública muestra los contadores reales con las dos listas de `#follow`.
 *
 * <p>El admin seed ("Admin Test", inicial A) es la única cuenta garantizada: ResetDatabase corre
 * en cada test y la seed se recarga.
 */
public class ProfileViewE2E extends E2eBase {

  private static final String FOLLOWED_EMAIL = "rosa.seguida@unlam.edu.ar";

  @BeforeEach
  void signInAsSeedAdmin() {
    arrange().signInAsAdmin();
  }

  // --- E-01: el avatar abre el menú y "Ver perfil" llega al perfil con id en la URL ---

  @Test
  void openingTheMenuAndClickingViewProfileLandsOnTheOwnProfileEditor() {
    open("/admin/home");
    page.locator("#navbar-avatar").click();
    page.waitForSelector("#navbar-menu:not([hidden])");

    page.locator("#menu-view-profile").click();

    // La URL canónica siempre lleva el id (AC-12): /profile es solo el atajo.
    page.waitForURL(Pattern.compile(".*/profile/[0-9a-f-]{36}.*"));
    page.waitForSelector("main h1");
    assertTrue(page.textContent("main h1").contains("Mi perfil"));
  }

  // --- E-03: no quedan entradas "Pronto": cada ancla del modal es un link real ---

  @Test
  void noSoonEntriesRemainInTheMenuAndTheAnchorsAreLinks() {
    open("/admin/home");
    page.locator("#navbar-avatar").click();
    page.waitForSelector("#navbar-menu:not([hidden])");

    // [MARK] activo "Guardados" y [FOLLOW] activo "Siguiendo": el modal ya no tiene placeholders.
    var disabledEntries = page.locator("#navbar-menu [aria-disabled='true']");
    assertEquals(0, disabledEntries.count());

    // [MARK] AC-17: Guardados es un link al ancla de la seccion en el perfil propio.
    var bookmarksLink = page.locator("#navbar-menu a#menu-bookmarks");
    assertEquals(1, bookmarksLink.count());
    assertTrue(bookmarksLink.getAttribute("href").endsWith("/profile#bookmarks"));
    // [MYRAT] T-MYRAT-006: la misma regla para "Mis calificaciones".
    var ratingsLink = page.locator("#navbar-menu a#menu-my-ratings");
    assertEquals(1, ratingsLink.count());
    assertTrue(ratingsLink.getAttribute("href").endsWith("/profile#my-ratings"));

    // [PROF+THEME] AC-17/AC-21: el control de tema vive en el navbar como form POST a
    // /profile/theme (unico en la pagina). El modal ya no ofrece "Tema".
    assertEquals(1, page.locator("body > nav button[data-theme-toggle]").count());
    assertEquals(1, page.locator("#navbar-theme-form").count());
    assertTrue(
      page.locator("#navbar-theme-form").getAttribute("action").endsWith("/profile/theme")
    );
    assertEquals(0, page.locator("#navbar-menu #menu-theme").count());
    assertEquals(0, page.locator("#menu-theme-form").count());

    // El menú sigue abierto y la URL intacta: nada navegó.
    assertTrue(page.locator("#navbar-menu:not([hidden])").count() == 1);
    assertFalse(page.url().contains("/profile"));
  }

  // --- E-07 (AC-28): el menu se usa con el teclado y devuelve el foco ---

  @Test
  void theMenuTakesTheFocusAndEscapeReturnsItToTheOpener() {
    open("/for-you");
    awaitStyles();
    page.locator("#navbar-avatar").focus();
    page.keyboard().press("Enter");
    assertEquals("navbar-menu", focusedId());
    // Una lista de links, no un role="menu": la primera entrada esta a un Tab.
    assertEquals(0, page.locator("#navbar-menu [role^='menu']").count());
    page.keyboard().press("Tab");
    assertEquals("menu-admin-panel", focusedId());

    page.keyboard().press("Escape");
    assertFalse(page.locator("#navbar-menu").isVisible());
    assertEquals("navbar-avatar", focusedId());

    // Con el menu cerrado, Escape no mueve el foco de donde esta.
    page.locator("#navbar-notifications").focus();
    page.keyboard().press("Escape");
    assertEquals("navbar-notifications", focusedId());
  }

  // [NAV] AC-17: salir del menu con Tab lo cierra y deja el foco en la pagina, sin tapar el
  // control alcanzado; Shift+Tab desde el panel tambien lo cierra.
  @Test
  void leavingTheMenuWithTabClosesItAndKeepsFocusOnThePage() {
    open("/plans");
    awaitStyles();
    page.locator("#navbar-avatar").focus();
    page.keyboard().press("Enter");
    assertEquals("navbar-menu", focusedId());

    int tabs = 0;
    while (!"btn-logout".equals(focusedId()) && tabs < 20) {
      page.keyboard().press("Tab");
      tabs++;
    }
    assertEquals("btn-logout", focusedId());
    page.keyboard().press("Tab");

    assertFalse(page.locator("#navbar-menu").isVisible());
    assertEquals("false", page.locator("#navbar-avatar").getAttribute("aria-expanded"));
    assertTrue(
      focusIsOnUncoveredPageControl(),
      "el foco queda en un control de la pagina sin tapar"
    );

    page.locator("#navbar-avatar").focus();
    page.keyboard().press("Enter");
    assertEquals("navbar-menu", focusedId());
    page.keyboard().press("Shift+Tab");

    assertFalse(page.locator("#navbar-menu").isVisible());
    assertEquals("false", page.locator("#navbar-avatar").getAttribute("aria-expanded"));
    assertTrue(focusIsOnUncoveredPageControl(), "Shift+Tab deja el foco en un control sin tapar");
  }

  /** El foco esta fuera del menu y el punto central del control no lo tapa el panel. */
  private boolean focusIsOnUncoveredPageControl() {
    return (Boolean) page.evaluate(
      "() => { const a = document.activeElement;" +
      " const menu = document.getElementById('navbar-menu');" +
      " if (!a || a === document.body || menu.contains(a)) return false;" +
      " const r = a.getBoundingClientRect();" +
      " if (r.width === 0 || r.height === 0) return false;" +
      " const top = document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2);" +
      " return !!top && !menu.contains(top); }"
    );
  }

  // --- E-08 (AC-27): el admin va del sitio al panel y vuelve ---

  @Test
  void theAdminGoesFromTheSiteToThePanelAndBack() {
    open("/for-you");
    page.locator("#navbar-avatar").click();
    page.locator("#menu-admin-panel").click();
    page.waitForURL("**/admin/home");

    page.locator("#navbar-avatar").click();
    assertEquals(0, page.locator("#menu-admin-panel").count());
    page.locator("#menu-view-site").click();
    page.waitForURL("**/for-you");
  }

  private String focusedId() {
    return (String) page.evaluate("() => document.activeElement.id");
  }

  // --- E-02 ([FOLLOW] AC-06): "Siguiendo" es navegable y lleva al anchor del perfil ---

  @Test
  void followingEntryInTheMenuNavigatesToTheFollowSection() {
    open("/admin/home");
    page.locator("#navbar-avatar").click();
    page.waitForSelector("#navbar-menu:not([hidden])");

    var followingEntry = page.locator("#navbar-menu a#menu-following");
    assertEquals(1, followingEntry.count());
    assertTrue(followingEntry.getAttribute("href").endsWith("/profile#follow"));
    // Dejo de ser un span "Pronto": el badge ya no esta dentro de la entrada.
    assertFalse(followingEntry.innerText().contains("Pronto"));

    followingEntry.click();

    // /profile resuelve el id propio con un 302 y el fragmento sobrevive al redirect.
    page.waitForURL(Pattern.compile(".*/profile/[0-9a-f-]{36}#follow"));
    page.waitForSelector("#follow");
    assertTrue(page.locator("#follow").isVisible());
    assertEquals("Seguidores y seguidos", page.textContent("#follow h2").trim());
  }

  // --- E-02 ([FOLLOW] AC-04/AC-05): contadores reales y las dos listas en la vista publica ---

  @Test
  void publicProfileShowsRealFollowCountersAndLists() {
    // Segundo usuario real: ResetDatabase deja solo al admin, asi que el seguido se registra y su
    // URL canonica sale del atajo /profile.
    newContext();
    arrange().registerUser("Rosa", "Seguidora", FOLLOWED_EMAIL);
    String followedProfileUrl = currentOwnProfileUrl();

    // Vuelvo a la sesion del admin para seguir a ese usuario desde su perfil publico.
    newContext();
    arrange().signInAsAdmin();
    page.navigate(followedProfileUrl);
    page.waitForSelector("#btn-follow[data-following='false']");
    page.locator("#btn-follow").click();
    page.waitForSelector("#btn-follow[data-following='true']");

    // Vista publica del seguido: contadores reales (AC-04) y las dos listas (AC-05).
    assertTrue(page.textContent("#follow").contains("1 seguidor ·"));
    assertTrue(page.textContent("#follow").contains("0 seguidos"));
    var followersList = page.locator("[data-testid='followers-list']");
    assertEquals(1, followersList.count());
    assertTrue(followersList.innerText().contains("Admin Test"));
    // El seguido no sigue a nadie: su lista vacia muestra su propio mensaje y no se renderiza.
    assertEquals(0, page.locator("[data-testid='following-list']").count());
    assertTrue(page.textContent("#follow").contains("Todavía no sigue a nadie."));
    // AC-12 de [FOLLOW]: la seccion expone nombre, avatar y link, nunca el email del usuario.
    assertFalse(page.textContent("main").contains(FOLLOWED_EMAIL));

    // La otra cara de la misma relacion: el perfil propio (edit.html) lista al seguido.
    open("/profile");
    page.waitForSelector("[data-testid='following-list']");
    assertTrue(
      page.locator("[data-testid='following-list']").innerText().contains("Rosa Seguidora")
    );
  }

  // --- z del modal: en /explore (mapa Leaflet bajo la barra) el panel queda ENCIMA del <nav> ---

  @Test
  void theMenuOpensAboveTheStickyNavbarOnExplore() {
    WebPage explore = new WebPage(page);
    page.navigate(explore.baseUrl() + "/explore");
    page.waitForSelector("#navbar-avatar");
    page.locator("#navbar-avatar").click();
    page.waitForSelector("#navbar-menu:not([hidden])");

    // Regresion: places/list.html pisaba body > nav con position:sticky z-index 1000 (para
    // ganarle a las capas del mapa Leaflet) y el modal quedaba debajo. [NAV] Ese override se
    // retiro (el mapa se aisla con .leaflet-container z-index 0), pero la regla sigue: el
    // z-index computado del menu tiene que superar al del navbar en la pagina del mapa.
    int navZ = Integer.parseInt(
      (String) page.evaluate("() => getComputedStyle(document.querySelector('nav')).zIndex")
    );
    int menuZ = Integer.parseInt(
      (String) page.evaluate(
        "() => getComputedStyle(document.getElementById('navbar-menu')).zIndex"
      )
    );
    assertTrue(
      menuZ > navZ,
      "el menu (" + menuZ + ") queda tapado por el navbar sticky (" + navZ + ")"
    );
  }

  // --- E-02: la vista pública funciona con sesión ajena y con anonimo (link compartible) ---

  @Test
  void theSharedProfileLinkWorksLoggedOut() {
    String profileUrl = currentOwnProfileUrl();

    // Contexto nuevo = sin sesión: el mismo /profile/{id} sigue mostrando el escaparate.
    newContext();
    page.navigate(profileUrl, new Page.NavigateOptions().setWaitUntil(WaitUntilState.COMMIT));
    page.waitForSelector("main h1");

    assertTrue(page.textContent("main h1").contains("Admin Test"));
    assertTrue(page.textContent("main").contains("seguidores"));
    assertFalse(page.textContent("main").contains("Guardar perfil"));
  }

  // --- E-04: la edición persiste visible con el aviso de éxito ---

  @Test
  void profileEditRoundsTripWithTheSuccessNotice() {
    page.navigate(currentOwnProfileUrl());
    page.waitForSelector("#firstName");

    // Nombres con acentos a proposito: esta es la guardia del fix de charset en
    // BaseWebConfig. La pagina antes salia como iso-8859-1, el browser armaba
    // el body del form en Latin-1 y Jetty respondia 400 "Unable to parse form
    // content: Invalid UTF-8" con cualquier acento (tambien al enviar el form
    // sin tocar nada, porque el prefill ya traia acentos de la DB).
    page.fill("#firstName", "Simón");
    page.fill("#lastName", "Beltrán");
    // La galeria es la via del usuario: el input VISIBLE de URL propia queda vacio (no filtra
    // el path interno) y el valor persistido viaja por el campo oculto #avatarUrl.
    page.locator("main button[data-avatar-value='/images/avatars/avatar-1.svg']").click();
    assertEquals("", page.inputValue("#avatarUrlText"));
    assertEquals("/images/avatars/avatar-1.svg", page.inputValue("#avatarUrl"));
    // El preview no es una burbuja aparte junto a la galeria: el avatar del header es el que
    // refleja la seleccion en vivo (pages/profile-edit.js le cambia el src).
    assertTrue(page.locator("#avatar-preview-img").isVisible());
    assertEquals(
      "/images/avatars/avatar-1.svg",
      page.locator("#avatar-preview-img").getAttribute("src")
    );
    page.locator("main button[type='submit']").first().click();

    page.waitForSelector("p[role='status']");
    assertEquals("Perfil actualizado", page.textContent("p[role='status']").trim());
    assertEquals("Simón", page.inputValue("#firstName"));
    assertEquals("Beltrán", page.inputValue("#lastName"));
    // Tras el redirect el avatar de galeria sigue sin mostrarse como path interno.
    assertEquals("", page.inputValue("#avatarUrlText"));
    // El navbar server-rendered del redirect ya refleja el avatar nuevo (sin JS ni cache).
    var navbarAvatar = page.locator("#navbar-avatar img");
    assertEquals(1, navbarAvatar.count());
    assertEquals("/images/avatars/avatar-1.svg", navbarAvatar.getAttribute("src"));
    // Server-rendered con avatar ya guardado: la imagen tapa la inicial del header.
    assertTrue(page.locator("#avatar-preview-img").isVisible());
    assertEquals(
      "/images/avatars/avatar-1.svg",
      page.locator("#avatar-preview-img").getAttribute("src")
    );
  }

  // --- E-09 (AC-30): una direccion rechazada vuelve escrita, con el foco puesto ahi ---

  @Test
  void aRejectedAvatarComesBackWithTheFocusOnIt() {
    openOwnProfile();
    page.fill("#firstName", "Simón");
    page.fill("#avatarUrlText", "foto.jpg");
    saveProfile();

    page.waitForSelector("#avatarUrl-error");
    assertThat(page.locator("#avatarUrlText")).isFocused();
    assertThat(page.locator("#avatarUrlText")).hasValue("foto.jpg");
    assertThat(page.locator("#avatarUrlText"))
      .hasAccessibleDescription(Pattern.compile("URL segura"));
    assertThat(page.locator("#firstName")).hasValue("Simón");
  }

  // --- E-10 (AC-24, AC-31): una imagen que no carga deja la inicial y no traba el selector ---

  @Test
  void anAvatarThatDoesNotLoadShowsTheInitialAndAnotherCanBeChosen() {
    page.route("https://sin-imagen.example/**", route -> route.abort());
    openOwnProfile();
    Locator preview = page.locator("#avatar-preview-img");
    Locator noImage = page.getByRole(
      AriaRole.BUTTON,
      new Page.GetByRoleOptions().setName("Sin imagen, con tu inicial: A")
    );
    assertThat(noImage).hasAttribute("aria-pressed", "true");

    page.fill("#avatarUrlText", "https://sin-imagen.example/foto.png");
    assertThat(noImage).hasAttribute("aria-pressed", "false");
    assertThat(preview).hasAttribute("src", "https://sin-imagen.example/foto.png");
    assertThat(preview).isHidden();

    // Lo mismo con la direccion ya guardada, que la pinta el servidor.
    saveProfile();
    page.waitForSelector("p[role='status']");
    assertThat(preview).hasAttribute("src", "https://sin-imagen.example/foto.png");
    assertThat(preview).isHidden();

    page.locator("button[data-avatar-value='/images/avatars/avatar-3.svg']").click();
    assertThat(preview).isVisible();
    assertThat(page.locator("#avatarUrlText")).hasValue("");

    noImage.focus();
    page.keyboard().press("Enter");
    assertThat(noImage).hasAttribute("aria-pressed", "true");
    assertThat(preview).isHidden();
    saveProfile();
    // El navbar lo arma el servidor: sin imagen ahi, quedo guardado.
    assertThat(page.locator("#navbar-avatar img")).hasCount(0);
  }

  // --- E-11 (AC-32): salir con un nombre a medio escribir pregunta antes ---

  @Test
  void leavingWithAnUnsavedNameAsksFirst() {
    openOwnProfile();
    List<String> asked = new ArrayList<>();
    page.onDialog(dialog -> {
      asked.add(dialog.type());
      dialog.dismiss();
    });
    Locator changePassword = page.locator("main a[href$='/profile/change-password']");
    page.locator("#firstName").click();
    page.keyboard().type("X");
    String typed = page.inputValue("#firstName");

    changePassword.click(new Locator.ClickOptions().setNoWaitAfter(true));
    page.waitForCondition(() -> !asked.isEmpty());
    assertEquals(List.of("beforeunload"), asked);
    assertThat(page.locator("#firstName")).hasValue(typed);

    // Guardar no pregunta, y sin cambios pendientes tampoco.
    saveProfile();
    page.waitForSelector("p[role='status']");
    page.locator("#firstName").click();
    changePassword.click();
    page.waitForURL("**/profile/change-password");
    assertEquals(1, asked.size());
  }

  // --- E-02 (AC-07, AC-08, AC-09): cambiar la contraseña cierra los demas dispositivos y no este ---

  @Test
  void changingThePasswordClosesTheOtherDevicesAndKeepsThisOne() {
    Page otherDevice = page;
    newContext();
    arrange().signInAsAdmin();
    otherDevice.navigate(WebPage.serverUrl() + "/plans");
    assertTrue(otherDevice.url().endsWith("/plans"), "entrar en otro dispositivo no lo cerro");

    open("/profile/change-password");
    awaitStyles();
    Locator chosen = page.locator("#newPassword");
    Locator repeated = page.locator("#confirmPassword");
    page.fill("#currentPassword", "password");
    chosen.fill("corta");
    repeated.fill("otra-distinta");
    page.keyboard().press("Enter");
    assertThat(page.locator("#newPassword-error")).hasText(Pattern.compile("al menos 8"));
    assertThat(page.locator("#confirmPassword-error"))
      .hasText("La contraseña nueva y su confirmación no coinciden");
    assertThat(chosen).isFocused();
    assertThat(page.locator("#currentPassword")).hasValue("password");

    chosen.fill("la-nueva-clave");
    repeated.fill("la-nueva-clave");
    page.keyboard().press("Enter");
    page.waitForURL(Pattern.compile(".*/profile/[0-9a-f-]{36}.*"));
    open("/plans");
    assertTrue(page.url().endsWith("/plans"), "el dispositivo que la cambio sigue adentro");

    otherDevice.navigate(WebPage.serverUrl() + "/plans");
    assertThat(otherDevice.locator("#session-closed")).containsText("Tu sesión se cerró");
  }

  private void openOwnProfile() {
    open("/profile");
    awaitStyles();
  }

  private void saveProfile() {
    page.locator("#profile-form button[type='submit']").click();
  }

  /** URL del perfil propio resolviendo el atajo /profile que redirige a /profile/{id}. */
  private String currentOwnProfileUrl() {
    WebPage nav = new WebPage(page);
    page.navigate(nav.baseUrl() + "/profile");
    page.waitForURL(Pattern.compile(".*/profile/[0-9a-f-]{36}.*"));
    return page.url();
  }
}
