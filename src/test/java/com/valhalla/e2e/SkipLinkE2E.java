package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import com.microsoft.playwright.Browser;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * "Saltar al contenido" es la primera parada del teclado en todas las páginas, y el Tab que sigue
 * a usarlo cae en el primer control del contenido, a la vista. El detalle del plan lleva directo
 * al recorrido.
 */
public class SkipLinkE2E extends E2eBase {

  private static final String SKIP = "Saltar al contenido";

  /** Lo que se puede tocar con el teclado dentro de la página, en orden. */
  private static final String FIRST_CONTROL =
    """
    () => [...document.querySelectorAll('main :is(a[href], button, input, select, textarea, summary, [tabindex])')]
      .find(control => control.tabIndex >= 0 && !control.disabled
        && control.checkVisibility({ visibilityProperty: true })) === document.activeElement
    """;

  /** Que nada lo tape: ni la barra, que es sticky desde 768px, ni otra capa. */
  private static final String IN_SIGHT =
    """
    () => {
      const control = document.activeElement;
      const box = control.getBoundingClientRect();
      const top = document.elementFromPoint(
        box.x + Math.min(box.width, innerWidth - box.x) / 2, box.y + Math.min(box.height / 2, 20));
      return top !== null && (control.contains(top) || top.contains(control));
    }
    """;

  @Test
  void theFirstStopSkipsTheBarOnEveryPage() {
    assertSkips("/", "/for-you", "/explore", "/auth/login", "/no-existe");

    arrange().signInAsAdmin();
    assertSkips("/plans/surprise", "/profile", "/admin/users", "/admin/places/import");
  }

  @Test
  void theFirstStopSkipsTheBarOnAPhone() {
    newContext(new Browser.NewContextOptions().setViewportSize(390, 844));
    assertSkips("/", "/explore", "/auth/register");

    arrange().signInAsAdmin();
    assertSkips("/plans/calendar", "/admin/places/import");
  }

  @Test
  void thePlanDetailSkipsToItsStops() {
    arrange().signInAsAdmin();
    String plan = arrange().createPlan(PlanDraft.named("Un día en el centro").withStops(2));
    open("/plans/" + plan);
    awaitStyles();

    page.keyboard().press("Tab");
    assertThat(page.evaluate("() => document.activeElement.innerText"), is("Ir a tu recorrido"));
    page.keyboard().press("Enter");
    assertThat(page.evaluate("() => document.activeElement.id"), is("itinerary-heading"));
  }

  private void assertSkips(String... paths) {
    for (String path : List.of(paths)) {
      open(path);
      awaitStyles();
      // Un campo con autofocus deja el Tab a mitad de página: se vuelve a empezar desde arriba.
      page.evaluate(
        "() => { const start = document.createElement('span'); start.tabIndex = -1;" +
        " document.body.prepend(start); start.focus(); start.remove(); }"
      );

      page.keyboard().press("Tab");
      assertThat(path, page.evaluate("() => document.activeElement.innerText"), is(SKIP));
      assertThat(path + " se ve", page.evaluate(IN_SIGHT), is(true));

      page.keyboard().press("Enter");
      page.keyboard().press("Tab");
      assertThat(path + " sigue en el contenido", page.evaluate(FIRST_CONTROL), is(true));
      assertThat(path + " queda a la vista", page.evaluate(IN_SIGHT), is(true));
    }
  }
}
