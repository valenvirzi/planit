package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import com.valhalla.e2e.views.WebPage;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * [NOTIF/NGRP] E-01 a E-06 (docs/specs/25-NOTIF.md): badge, centro y acciones sin recargar.
 *
 * <p>Arrange como en {@link FollowE2E}: el admin (unico usuario garantizado por la seed) publica
 * un plan y una follower recien registrada lo sigue. La segunda sesion (newContext) entra como el
 * autor seguido, que es quien tiene la notificacion pendiente. El badge se mide por el atributo
 * {@code data-notifications-count} de la campana: el numero se pinta por CSS y no es texto del
 * DOM, asi que el pinneo de {@code getNavbarItems} no lo ve.
 */
public class NotificationE2E extends E2eBase {

  private static final String PLAN_NAME = "Plan del autor notificado";

  @Test
  void E01_seguirAAlguienLePintaElBadgeYElCentroMarcaYBorraLeidas() {
    // --- arrange: el admin publica un plan publico ---
    arrange().signInAsAdmin();
    arrange().createPlan(PlanDraft.named(PLAN_NAME).published());

    // --- una usuaria nueva sigue al admin ---
    newContext();
    WebPage web = new WebPage(page);
    arrange().registerUser("Rosa", "Seguidora", "rosa.notif@unlam.edu.ar");
    open("/for-you");
    open(authorPathFromFeed());
    page.waitForSelector("#btn-follow[data-following='false']");
    page.locator("#btn-follow").click();
    page.waitForSelector("#btn-follow[data-following='true']");

    // --- el autor, en sesion nueva, ve el badge con 1 no leida ---
    // `web` apuntaba a la pagina del contexto anterior: habita de reconstruirlo contra la pagina
    // nueva, si no waitForPath esperaria sobre una pagina que este contexto nunca ve.
    newContext();
    web = new WebPage(page);
    arrange().signInAsAdmin();
    open("/for-you");
    Locator bell = page.locator("#navbar-notifications");
    assertEquals("1", bell.getAttribute("data-notifications-count"));

    // --- AC-04/AC-05: la campana navega al centro y la actividad esta listada ---
    bell.click();
    web.waitForPath("/notifications");
    assertTrue(page.textContent("#notifications-list").contains("Rosa Seguidora"));
    assertTrue(page.textContent("#notifications-list").contains("te empezó a seguir"));

    // --- AC-06: marcar leida con el teclado no recarga, y el foco sigue en la fila ---
    markDocument();
    assertThat(bell).hasAttribute("aria-label", "Notificaciones, 1 sin leer");
    page.locator(".btn-mark-read").press("Enter");
    assertThat(bell).hasAttribute("data-notifications-count", "0");
    assertThat(bell).hasAttribute("aria-label", "Notificaciones");
    assertThat(page.locator("#notifications-summary")).hasText("Todo al día");
    assertThat(page.locator(".btn-mark-read")).hasCount(0);
    assertThat(page.locator("#btn-mark-all-read")).isHidden();
    Locator row = page.locator("[data-testid=\"notification\"]");
    assertThat(row).hasAttribute("data-read", "true");
    assertThat(row).isFocused();

    // --- la limpieza de leidas pregunta, tira la fila y la bandeja queda vacia ---
    page.locator("[data-testid=\"notifications-delete-read\"]").click();
    web.acceptConfirmation();
    page.waitForSelector("#notifications-empty");
    assertThat(row).hasCount(0);
    assertThat(page.locator("#btn-delete-read")).isHidden();
    assertThat(page.locator("#notifications-title")).isFocused();
    assertSameDocument();

    // --- lo que se ve es lo que quedo guardado ---
    page.reload();
    assertThat(page.locator("#notifications-empty")).isVisible();
  }

  @Test
  void E02_tresSeguidoresSeVenComoUnGrupoDesplegableYSeMarcanPorFila() {
    followTheAdmin("Ana", "Luis", "Marta");

    // --- el autor ve un solo item con los tres nombres resumidos ---
    open("/notifications");
    markDocument();
    Locator bell = page.locator("#navbar-notifications");
    Locator group = page.locator("[data-testid=\"notification-group\"]");
    Locator members = page.locator("[data-testid=\"notification-group-member\"]");
    assertEquals(1, group.count());
    assertTrue(group.textContent().contains("Ana y 2 más"));
    assertEquals(3, members.count());
    assertFalse(members.first().isVisible());
    assertEquals(
      "3",
      page.locator("#navbar-notifications").getAttribute("data-notifications-count")
    );

    // --- abrir el grupo marca todas sus filas como leidas, sin recargar ni mover el foco ---
    Locator toggle = page.locator("[data-testid=\"notification-group-toggle\"]");
    toggle.press("Enter");
    assertThat(bell).hasAttribute("data-notifications-count", "0");
    assertThat(toggle).isFocused();
    assertTrue(members.first().isVisible());
    assertThat(page.locator("[data-testid=\"notification-group-member\"][data-read=\"true\"]"))
      .hasCount(3);
    assertThat(group).hasClass(Pattern.compile("notification-row--read"));
    assertThat(page.locator("#notifications-list .notification-dot")).hasCount(0);

    // --- borrar una fila deja el grupo abierto, con su nombre nuevo y el foco en la siguiente ---
    Locator deleteMember = page.locator("[data-testid=\"notification-group-member-delete\"]");
    deleteMember.first().press("Enter");
    assertThat(page.locator("#confirm-dialog")).containsText("¿Eliminar esta notificación?");
    new WebPage(page).acceptConfirmation();
    assertThat(members).hasCount(2);
    assertThat(group).containsText("Ana y Luis");
    assertThat(members.first()).isVisible();
    assertThat(members.first()).isFocused();

    // --- el tachito del grupo dice cual borra, y pregunta ---
    Locator deleteGroup = page.locator("[data-testid=\"notification-group-delete\"]");
    assertThat(deleteGroup)
      .hasAccessibleName("Eliminar 2 notificaciones: Ana y Luis te empezaron a seguir");
    deleteGroup.press("Enter");
    assertThat(page.locator("#confirm-dialog")).containsText("¿Eliminar estas 2 notificaciones?");
    page.keyboard().press("Escape");
    assertThat(deleteGroup).isFocused();
    assertThat(members).hasCount(2);
    deleteGroup.click();
    new WebPage(page).acceptConfirmation();
    page.waitForSelector("#notifications-empty");
    assertThat(group).hasCount(0);
    assertSameDocument();
  }

  @Test
  void E03_siNoSePuedeMarcarLoDiceYLaFilaSigueSinLeer() {
    followTheAdmin("Ana");
    open("/notifications");
    page.route("**/api/notifications/**", Route::abort);

    page.locator(".btn-mark-read").click();

    assertThat(page.locator(".planit-toast"))
      .containsText("No se pudo marcar como leída. Intentá de nuevo.");
    assertThat(page.locator("#navbar-notifications")).hasAttribute("data-notifications-count", "1");
    assertThat(page.locator("[data-testid=\"notification\"]")).hasAttribute("data-read", "false");

    // El boton sigue ahi y anda en cuanto vuelve la conexion.
    page.unroute("**/api/notifications/**");
    page.locator(".btn-mark-read").click();
    assertThat(page.locator("#navbar-notifications")).hasAttribute("data-notifications-count", "0");
  }

  @Test
  void E04_sinJavaScriptLosFormsMarcanUnaFilaYUnGrupo() {
    followTheAdmin("Ana", "Luis");
    newContext(new Browser.NewContextOptions().setJavaScriptEnabled(false));
    arrange().signInAsAdmin();
    open("/notifications");

    page.locator("[data-testid=\"notification-group-toggle\"]").click();
    page.locator("[data-testid=\"notification-group-read-form\"] button").click();

    assertThat(page.locator("#navbar-notifications")).hasAttribute("data-notifications-count", "0");
    assertThat(page.locator("[data-testid=\"notification-group-member\"]").first()).isVisible();

    page.locator("[data-testid=\"notification-group-member-delete\"]").first().click();
    page.locator("[data-testid=\"notification\"]").waitFor();
    assertThat(page.locator("[data-testid=\"notification\"]")).hasCount(1);
  }

  @Test
  void E05_unNombreSinEspaciosNoEnsanchaLaBandeja() {
    followTheAdmin("Ana");
    String longName = "Supercalifragilisticoespialidoso".repeat(3);
    arrange().createPlan(PlanDraft.named(longName).published());

    newContext(new Browser.NewContextOptions().setViewportSize(320, 640));
    arrange().signInAs(emailOf("Ana"));
    open("/notifications");
    awaitStyles();

    assertThat(page.locator("[data-testid=\"notification\"] .link")).hasText(longName);
    assertTrue(
      (Boolean) page.evaluate("() => document.documentElement.scrollWidth <= window.innerWidth")
    );
  }

  @Test
  void E06_borrarUnGrupoMientrasTerminaOtroBorradoNoSePierde() {
    followTheAdmin("Ana", "Luis", "Marta");
    open("/notifications");
    page.locator("[data-testid=\"notification-group-toggle\"]").click();
    assertThat(page.locator("#navbar-notifications")).hasAttribute("data-notifications-count", "0");
    AtomicReference<Route> held = new AtomicReference<>();
    page.route(
      "**/api/notifications?ids=*",
      route -> {
        if (!held.compareAndSet(null, route)) route.resume();
      }
    );

    page.locator("[data-testid=\"notification-group-member-delete\"]").first().click();
    new WebPage(page).acceptConfirmation();
    page.locator("[data-testid=\"notification-group-delete\"]").click();
    assertThat(page.locator("#confirm-dialog")).isVisible();
    page.waitForResponse(
      response -> response.url().contains("partial=1"),
      () -> held.get().resume()
    );
    awaitLayout();
    new WebPage(page).acceptConfirmation();

    assertThat(page.locator("#notifications-empty")).isVisible();
  }

  /** Una sola pregunta como un grupo: dice cual es, y cancelar no borra ni pierde el foco. */
  @Test
  void E07_borrarUnaSolaPreguntaCualEsYSePuedeCancelar() {
    followTheAdmin("Ana");
    open("/notifications");
    markDocument();
    Locator row = page.locator("[data-testid=\"notification\"]");
    Locator delete = page.locator(".btn-delete-notification");

    delete.press("Enter");
    assertThat(page.locator("#confirm-dialog")).containsText("¿Eliminar esta notificación?");
    assertThat(page.locator("#confirm-dialog")).containsText("Ana Seguidora te empezó a seguir.");
    page.keyboard().press("Escape");
    assertThat(delete).isFocused();
    assertThat(row).hasCount(1);

    delete.click();
    new WebPage(page).acceptConfirmation();
    assertThat(page.locator("#notifications-empty")).isVisible();
    assertThat(row).hasCount(0);
    assertSameDocument();
  }

  /** El admin publica un plan, cada persona nueva lo sigue y la pagina queda con su sesion. */
  private void followTheAdmin(String... followers) {
    arrange().signInAsAdmin();
    String planId = arrange().createPlan(PlanDraft.named(PLAN_NAME).published());
    for (String follower : followers) {
      newContext();
      arrange().registerUser(follower, "Seguidora", emailOf(follower));
      arrange().followAuthorOf(planId);
    }
    newContext();
    arrange().signInAsAdmin();
  }

  private static String emailOf(String firstName) {
    return firstName.toLowerCase(Locale.ROOT) + ".notif@unlam.edu.ar";
  }

  /** Una marca que se pierde si la pagina se vuelve a cargar. */
  private void markDocument() {
    page.evaluate("() => { window.sameDocument = true; }");
  }

  private void assertSameDocument() {
    assertEquals(true, page.evaluate("() => window.sameDocument === true"));
  }

  /** Ruta del perfil del autor, leida de la tarjeta del plan en el feed (como FollowE2E). */
  private String authorPathFromFeed() {
    Locator card = page
      .locator("main article")
      .filter(new Locator.FilterOptions().setHasText(PLAN_NAME));
    assertEquals(1, card.count());
    return card.locator("a[href*='/profile/']").first().getAttribute("href");
  }
}
