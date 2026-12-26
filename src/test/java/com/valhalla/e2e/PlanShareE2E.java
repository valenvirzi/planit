package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Route;
import com.valhalla.e2e.views.WebPage;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** [STD] AC-22: compartir un plan privado explica antes qué va a necesitar quien reciba el link. */
public class PlanShareE2E extends E2eBase {

  /** El menú del sistema y el portapapeles anotan qué recibieron, y si fue desde un gesto. */
  private static final String RECORD_SHARING =
    """
    const record = (where) => (data) => {
      window.__shared = where + ' ' + (data.url || data) + ' ' + navigator.userActivation.isActive;
      return Promise.resolve();
    };
    Object.defineProperty(Navigator.prototype, 'share', {
      configurable: true, value: SHEET ? record('sheet') : undefined
    });
    Object.defineProperty(Navigator.prototype, 'clipboard', {
      configurable: true, value: { writeText: record('clipboard') }
    });
    """;

  private String planId;

  @BeforeEach
  void signIn() {
    arrange().signInAsAdmin();
  }

  @Test
  void compartirUnPlanPrivadoExplicaYCopiaIgual() {
    openPlan(PlanDraft.named("Compartir E2E"), false);
    share().press("Enter");
    assertThat(dialog()).containsText("Este plan es privado");
    assertThat(dialog()).containsText("va a necesitar una cuenta y que le aprueben la solicitud");
    assertThat(action("Copiar igual")).isFocused();
    page.keyboard().press("Escape");
    assertThat(dialog()).isHidden();
    assertThat(share()).isFocused();
    assertNull(shared(), "cerrar no comparte");

    share().press("Enter");
    page.keyboard().press("Enter");
    assertThat(dialog()).isHidden();
    assertEquals("clipboard " + publicUrl() + " true", shared());
    assertThat(share()).hasText("Link copiado");
    assertThat(share()).isFocused();
    assertThat(visibility()).hasText("Privado");
  }

  /** Con el dedo: el menú del sistema necesita el gesto, y sale del toque en el diálogo. */
  @Test
  void hacerloPublicoActualizaLaPaginaYSigueConCompartir() {
    onAPhone();
    openPlan(PlanDraft.named("Publicar E2E"), true);
    share().tap();
    assertThat(action("Compartir igual")).isVisible();
    page.route("**/publish", route -> route.fulfill(new Route.FulfillOptions().setStatus(500)));
    action("Hacer público").tap();
    assertThat(dialog().locator("[role='alert']")).containsText("El plan sigue siendo privado.");
    assertThat(visibility()).hasText("Privado");
    assertNull(shared(), "si no se guardó no se comparte");

    page.unrouteAll();
    action("Hacer público").tap();
    assertThat(dialog()).isHidden();
    assertThat(page.locator(".planit-toast")).containsText("El plan ahora es público.");
    assertEquals("sheet " + publicUrl() + " true", shared());
    assertThat(visibility()).hasText("Público");
    assertThat(share()).isFocused();
    page.locator("[data-dialog='plan-config-dialog']").first().tap();
    assertThat(page.locator("#plan-config-dialog [name='isPublic']")).isChecked();
    page.keyboard().press("Escape");

    assertEquals(
      "Público",
      page.locator("[data-print-sheet] [data-plan-visibility]").textContent().trim(),
      "la hoja impresa"
    );
    share().tap();
    assertThat(dialog()).isHidden();
    page.reload();
    assertThat(visibility()).hasText("Público");
  }

  /** Con la red lenta el permiso del toque vence: el diálogo queda para compartir con otro. */
  @Test
  void siGuardarTardaQuedaUnBotonParaCompartir() {
    openPlan(PlanDraft.named("Publicar lento E2E"), true);
    page.evaluate(
      "() => Object.defineProperty(navigator, 'userActivation', { configurable: true, value: { isActive: false } })"
    );
    share().click();
    action("Hacer público").click();
    assertThat(dialog()).containsText("El plan ya es público");
    assertThat(action("Compartir el link")).isFocused();
    assertNull(shared());
    page.evaluate("() => { delete navigator.userActivation; }");
    page.keyboard().press("Enter");
    assertThat(dialog()).isHidden();
    assertEquals("sheet " + publicUrl() + " true", shared());
  }

  @Test
  void unPlanPublicoSeComparteDirecto() {
    openPlan(PlanDraft.named("Ya público E2E").published(), false);
    share().click();
    assertThat(share()).hasText("Link copiado");
    assertThat(dialog()).hasCount(0);
    assertEquals("clipboard " + publicUrl() + " true", shared());
  }

  @Test
  void misPlanesAvisaAntesDeCompartirUnoPrivado() {
    page.addInitScript(RECORD_SHARING.replace("SHEET", "false"));
    arrange().createPlan(PlanDraft.named("Público en Mis planes").published());
    planId = arrange().createPlan(PlanDraft.named("Privado en Mis planes"));
    open("/plans");
    Locator share = page.locator("[aria-label='Compartir Privado en Mis planes']");
    share.press("Enter");
    assertThat(dialog()).containsText("va a necesitar una cuenta y que le aprueben la solicitud");
    assertThat(action("Copiar igual")).isFocused();
    action("Cancelar").click();
    assertThat(dialog()).isHidden();
    assertThat(share).isFocused();
    assertNull(shared(), "cancelar no comparte");

    share.press("Enter");
    page.keyboard().press("Enter");
    assertThat(dialog()).isHidden();
    assertEquals("clipboard " + publicUrl() + " true", shared());

    page.evaluate("() => { window.__shared = null; }");
    page.locator("[aria-label='Compartir Público en Mis planes']").click();
    page.waitForFunction("() => window.__shared !== null");
    assertThat(dialog()).isHidden();
  }

  private void onAPhone() {
    newContext(new Browser.NewContextOptions().setViewportSize(390, 844).setHasTouch(true));
    arrange().signInAsAdmin();
  }

  private void openPlan(PlanDraft draft, boolean withSheet) {
    page.addInitScript(RECORD_SHARING.replace("SHEET", String.valueOf(withSheet)));
    planId = arrange().createPlan(draft);
    open("/plans/" + planId);
    awaitStyles();
    assertThat(page.locator(".drag-handle").first()).isEnabled();
  }

  private String publicUrl() {
    return WebPage.serverUrl() + "/plans/" + planId + "/public";
  }

  private Object shared() {
    return page.evaluate("() => window.__shared ?? null");
  }

  private Locator share() {
    return page.locator(".plan-primary-actions [data-share-plan]");
  }

  private Locator visibility() {
    return page.locator("#plan-summary [data-plan-visibility]");
  }

  private Locator dialog() {
    return page.locator("#private-share-dialog");
  }

  private Locator action(String label) {
    return dialog()
      .locator("button")
      .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^\\s*" + label + "\\s*$")));
  }
}
