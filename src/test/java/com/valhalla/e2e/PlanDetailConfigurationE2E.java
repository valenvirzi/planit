package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.valhalla.e2e.views.PlansPage;
import org.junit.jupiter.api.Test;

/**
 * [T-PLN-B06] La configuración del plan vive en el detalle y se guarda sin navegar a
 * {@code /plans/{id}/settings}. El dueño abre la card centrada desde la cabecera, cambia los datos
 * básicos y las capacidades de los roles, y el detalle sigue siendo la URL actual.
 */
public class PlanDetailConfigurationE2E extends E2eBase {

  /** E-PRE-01: budget editing shares the metadata dialog, including server errors. */
  @Test
  void ownerEditsBudgetInThePlanDialogAndRecoversFromInvalidRange() {
    arrange().signInAsAdmin();
    PlansPage plans = new PlansPage(page);
    open("/plans/" + arrange().createPlan(PlanDraft.named("Plan con presupuesto")));
    String detailUrl = page.url();
    Locator config = page.locator("#plan-config-dialog");
    Locator budget = config.locator("#config-presupuesto");
    Locator summary = page.locator("#presupuesto");

    assertThat(summary).containsText("Sin estimar");
    assertThat(config).isHidden();
    assertThat(page.locator("#plan-summary form[action$='/budget']")).hasCount(0);
    plans.openConfigTab("Presupuesto");
    assertThat(config).isVisible();
    assertThat(budget).isVisible();
    budget.locator("#budget-min").fill("1500.50");
    budget.locator("#budget-max").fill("2500");
    budget.locator("#budget-notes").fill("Comida y entradas. Transporte aparte.");
    budget.locator("button[type='submit']").click();
    assertThat(page).hasURL(detailUrl + "#presupuesto");
    assertThat(config).isHidden();
    assertThat(summary).containsText("$1.500 a $2.500 por persona");
    assertThat(summary).containsText("Comida y entradas. Transporte aparte.");

    page.reload();
    plans.openConfigTab("Presupuesto");
    assertThat(budget.locator("#budget-min")).hasValue("1500.50");
    assertThat(budget.locator("#budget-max")).hasValue("2500.00");
    budget.locator("#budget-min").fill("3000");
    budget.locator("#budget-max").fill("1000");
    budget.locator("button[type='submit']").click();

    // Both values satisfy HTML constraints; their order must be rejected by the server.
    assertThat(page).hasURL(detailUrl + "/budget");
    assertThat(config).isVisible();
    assertThat(budget.locator("[role='alert']")).isVisible();
    assertThat(budget.locator("#budget-min")).isFocused();
    assertThat(budget.locator("#budget-min")).hasValue("3000");
    assertThat(budget.locator("#budget-max")).hasValue("1000");
    assertThat(budget.locator("#budget-notes")).hasValue("Comida y entradas. Transporte aparte.");
    assertThat(summary).containsText("$1.500 a $2.500 por persona");

    // Lo rechazado tampoco se pierde sin preguntar; descartarlo trae lo guardado.
    page.keyboard().press("Escape");
    Locator question = config.locator("#configuracion > [role='alert']");
    assertThat(question).containsText("Si cerrás, se pierden.");
    question.locator("button:has-text('Descartar y cerrar')").click();
    assertThat(page).hasURL(detailUrl);
    assertThat(config).isHidden();
    plans.openConfigTab("Presupuesto");
    assertThat(budget.locator("[role='alert']")).hasCount(0);
    assertThat(budget.locator("#budget-min")).hasValue("1500.50");

    budget.locator("#budget-min").fill("2000");
    budget.locator("#budget-max").fill("2000");
    budget.locator("button[type='submit']").click();
    assertThat(page).hasURL(detailUrl + "#presupuesto");
    assertThat(config).isHidden();
    plans.openConfigTab("Presupuesto");
    assertThat(budget.locator("[role='alert']")).hasCount(0);
    assertThat(budget.locator("#budget-min")).hasValue("2000.00");
    assertThat(budget.locator("#budget-max")).hasValue("2000.00");
    page.keyboard().press("Escape");
    assertThat(config).isHidden();
    assertThat(summary).containsText("$2.000 por persona");
  }

  /** Un nombre vacío o de espacios no se guarda, y corregirlo no obliga a cargar lo demás de nuevo. */
  @Test
  void aBlankNameKeepsTheDialogOpenWithTheOtherChanges() {
    arrange().signInAsAdmin();
    PlansPage plans = new PlansPage(page);
    open("/plans/" + arrange().createPlan(PlanDraft.named("Plan con nombre")));
    String detailUrl = page.url();
    Locator config = page.locator("#plan-config-dialog");
    Locator name = config.locator("#name");
    Locator description = config.locator("#description");
    Locator save = config.locator("#config-datos button[type='submit']");
    page.locator("#plan-summary button:has-text('Editar')").click();
    description.fill("Una descripción larga de reescribir");
    config.locator("#transportMode").selectOption("BIKE");

    // El navegador lo frena en el campo, sin salir del diálogo.
    for (String blank : new String[] { "", "   " }) {
      name.fill(blank);
      save.click();
      assertThat(name).isFocused();
      assertThat(config).isVisible();
      assertThat(page.locator(".plan-header h1")).containsText("Plan con nombre");
    }

    // Y si llega igual al servidor, el diálogo se reabre con el aviso y todo lo que se cambió.
    page.evaluate("() => { document.querySelector('#config-datos form').noValidate = true; }");
    save.click();
    assertThat(config.locator("#name-error")).hasText("El nombre del plan es obligatorio");
    assertThat(config).isVisible();
    assertThat(name).isFocused();
    assertThat(description).hasValue("Una descripción larga de reescribir");
    assertThat(config.locator("#transportMode")).hasValue("BIKE");
    assertThat(page.locator(".plan-header h1")).containsText("Plan con nombre");

    name.fill("Plan renombrado");
    save.click();
    plans.waitForDetailPath();
    assertThat(page).hasURL(detailUrl);
    assertThat(config).isHidden();
    assertThat(page.locator(".plan-header h1")).containsText("Plan renombrado");
    assertThat(page.locator("#plan-description")).hasText("Una descripción larga de reescribir");
  }

  /** Cada pestaña guarda lo suyo: pasar a otra con cambios sin guardar pregunta qué hacer. */
  @Test
  void changingTabsWithUnsavedChangesAsksFirst() {
    arrange().signInAsAdmin();
    PlansPage plans = new PlansPage(page);
    open("/plans/" + arrange().createPlan(PlanDraft.named("Plan con pestañas")));
    Locator name = page.locator("#config-datos #name");
    Locator question = page.locator("#configuracion [role='alert']");
    Locator dataTab = page.locator("#tab-config-datos");
    Locator budgetTab = page.locator("#tab-config-presupuesto");
    Locator budget = page.locator("#config-presupuesto");
    plans.openPlanConfig();

    // Sin cambios se pasa derecho, también con las flechas.
    dataTab.focus();
    page.keyboard().press("ArrowRight");
    assertThat(budgetTab).isFocused();
    assertThat(budgetTab).hasAttribute("aria-selected", "true");
    assertThat(budget).isVisible();
    assertThat(name).isHidden();
    page.keyboard().press("Home");
    assertThat(name).isVisible();

    name.fill("Nombre a medio escribir");
    budgetTab.click();
    assertThat(question).containsText("cambios sin guardar");
    assertThat(budget).isHidden();
    question.locator("button:has-text('Seguir editando')").click();
    assertThat(question).hasCount(0);
    assertThat(dataTab).isFocused();
    assertThat(name).hasValue("Nombre a medio escribir");

    budgetTab.click();
    question.locator("button:has-text('Descartar y cambiar')").click();
    assertThat(question).hasCount(0);
    assertThat(budget).isVisible();
    assertThat(budgetTab).isFocused();
    dataTab.click();
    assertThat(name).hasValue("Plan con pestañas");
    assertThat(page.locator("#config-datos #eventDate")).not().hasValue("");
  }

  /** Cerrar con cambios sin guardar pregunta; sin cambios, o con lo escrito deshecho, no. */
  @Test
  void closingWithUnsavedChangesAsksFirst() {
    arrange().signInAsAdmin();
    PlansPage plans = new PlansPage(page);
    open("/plans/" + arrange().createPlan(PlanDraft.named("Plan que se cierra")));
    Locator config = page.locator("#plan-config-dialog");
    Locator close = config.locator("[data-close-dialog]");
    Locator name = config.locator("#name");
    Locator question = config.locator("#configuracion > [role='alert']");
    Locator keep = question.locator("button:has-text('Seguir editando')");
    plans.openPlanConfig();
    close.click();
    assertThat(config).isHidden();
    plans.openPlanConfig();
    name.fill("Otro nombre");
    name.fill("Plan que se cierra");
    page.keyboard().press("Escape");
    assertThat(config).isHidden();

    plans.openPlanConfig();
    name.fill("Otro nombre");
    page.keyboard().press("Escape");
    assertThat(question).containsText("Si cerrás, se pierden.");
    assertThat(keep).isFocused();
    // El navegador no deja frenar varios Escape seguidos: la pregunta sigue igual.
    page.keyboard().press("Escape");
    page.keyboard().press("Escape");
    assertThat(keep).isFocused();
    keep.click();
    assertThat(question).hasCount(0);
    assertThat(name).isFocused();
    assertThat(name).hasValue("Otro nombre");

    close.click();
    question.locator("button:has-text('Descartar y cerrar')").click();
    assertThat(config).isHidden();
    assertThat(page.locator("#plan-summary button[aria-controls='plan-config-dialog']"))
      .isFocused();
    plans.openPlanConfig();
    assertThat(name).hasValue("Plan que se cierra");
    assertThat(question).hasCount(0);
  }

  @Test
  void ownerConfiguresThePlanFromTheDetailWithoutLeavingThePage() {
    arrange().signInAsAdmin();
    PlansPage plans = new PlansPage(page);
    String planId = arrange().createPlan(PlanDraft.named("Plan configurable"));
    open("/plans/" + planId);
    String detailUrl = page.url();

    assertThat(page.locator("#plan-app")).isVisible();
    assertThat(page.locator(".plan-header h1")).containsText("Plan configurable");

    // [STD] AC-04: invitar vive plegado dentro de la card centrada de Participantes; se abre esa
    // card y después el accordion (con un modal abierto el resto del documento queda inerte).
    plans.openParticipants();
    page.locator("button[aria-controls='invite-panel']").click();
    assertThat(page.locator("form[action*='/participants/invite']")).isVisible();
    page.keyboard().press("Escape");
    assertThat(page.locator("#participants-dialog")).isHidden();

    assertThat(page.getByText("Datos, solicitudes, roles y baneos en un solo lugar.")).hasCount(0);
    assertThat(page.locator("#configuracion nav")).hasCount(0);
    assertThat(page.locator("#configuracion a[href='#config-datos']")).hasCount(0);
    assertThat(page.locator("#configuracion a[href='#config-roles']")).hasCount(0);
    assertThat(page.locator("#configuracion a[href='#banned-participants']")).hasCount(0);

    // [STD] La configuración es una card centrada: se abre desde "Editar" de la ficha, sin scroll.
    Locator config = page.locator("#plan-config-dialog");
    Locator configTrigger = page.locator(
      "#plan-summary button[aria-controls='plan-config-dialog']"
    );
    assertThat(config).isHidden();
    configTrigger.click();
    assertThat(config).isVisible();
    assertThat(page.locator("#config-datos")).isVisible();
    assertThat(page.locator("#config-roles")).isHidden();

    page.locator("#config-datos input[name='name']").fill("Plan configurable ajustado");
    page
      .locator("#config-datos textarea[name='description']")
      .fill("Configuración actualizada desde el detalle");
    // Fecha dinámica: el input del wizard lleva min=${today}, un literal duro vence contra el reloj.
    page.locator("#config-datos input[name='eventDate']").fill(isoDateIn(45));
    page.locator("#config-datos input[name='eventTime']").fill("19:30");
    page.locator("#config-datos button[type='submit']").click();
    plans.waitForDetailPath();

    assertThat(page).hasURL(detailUrl);
    assertThat(page.locator(".plan-header h1")).containsText("Plan configurable ajustado");
    assertThat(page.locator("#plan-description"))
      .containsText("Configuración actualizada desde el detalle");

    // Los roles se guardan desde la misma card, que se reabre tras cada redirect.
    plans.openConfigTab("Roles y permisos");
    page.locator("#permission-inviteInternal").selectOption("PARTICIPANTS");
    page.locator("#permission-inviteByEmail").selectOption("EDITORS");
    page.locator("#permission-handleRequests").selectOption("EDITORS");
    page.locator("#config-roles button[type='submit']").click();
    plans.waitForDetailPath();

    assertThat(page).hasURL(detailUrl);
    assertThat(page.locator(".planit-toast[role='status']")).containsText("Permisos guardados.");
    // La ruta vieja de la configuración abre directo esa pestaña.
    open("/plans/" + planId + "/settings");
    assertThat(page.locator("#config-roles")).isVisible();
    assertThat(page.locator("#permission-inviteInternal")).hasValue("PARTICIPANTS");
    assertThat(page.locator("#permission-inviteByEmail")).hasValue("EDITORS");
    assertThat(page.locator("#permission-handleRequests")).hasValue("EDITORS");
    page.keyboard().press("Escape");
    assertThat(config).isHidden();

    // Los baneados tienen su propio diálogo, abierto desde la card centrada de Participantes.
    plans.openParticipants();
    page.locator("[aria-controls='banned-participants']").click();
    assertThat(page.locator("#banned-participants"))
      .containsText("No hay usuarios baneados en este plan.");
    page.keyboard().press("Escape");
    assertThat(page.locator("#banned-participants")).isHidden();
    page.keyboard().press("Escape");
    assertThat(page.locator("#participants-dialog")).isHidden();

    assertThat(page.locator("#plan-share-link")).hasCount(0);
    assertThat(page.locator("form[action$='/settings']")).hasCount(1);
  }
}
