package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.Geolocation;
import com.valhalla.e2e.views.PlansPage;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** La ciudad en la que se mira el sitio: se adivina, se cambia, y un plan se queda en la suya. */
public class VisitorCityE2E extends E2eBase {

  @Test
  void theFirstVisitFollowsTheTimeZoneOfTheBrowser() {
    arriveFrom(new Browser.NewContextOptions().setTimezoneId("Asia/Tokyo"));

    open("/explore");

    assertThat(page.locator("#explore-app")).hasAttribute("data-city", "TOKYO");
    assertThat(citySwitch()).containsText("Tokio");
  }

  @Test
  void aTimeZoneWithoutACityGetsNewYork() {
    arriveFrom(new Browser.NewContextOptions().setTimezoneId("Atlantic/Reykjavik"));

    open("/for-you");

    assertThat(citySwitch()).containsText("Nueva York");
  }

  @Test
  void aGuestChangesTheCityAndItStays() {
    open("/for-you?when=upcoming");
    citySwitch().click();
    page.locator("[data-city=paris]").click();

    assertThat(page).hasURL(Pattern.compile("/for-you\\?when=upcoming"));
    assertThat(citySwitch()).containsText("París");
    open("/explore");
    assertThat(page.locator("#explore-app")).hasAttribute("data-city", "PARIS");
    assertThat(page.getByText("Todavía no hay lugares en esta ciudad.").last()).isAttached();
  }

  @Test
  void theLocationPicksTheNearestCity() {
    newContext(
      new Browser.NewContextOptions()
        .setGeolocation(new Geolocation(41.9, 12.5))
        .setPermissions(List.of("geolocation"))
    );
    open("/city?redirect=/for-you");

    page.locator("[data-locate]").click();

    assertThat(citySwitch()).containsText("Roma");
  }

  @Test
  void withoutPermissionTheCityStaysAndThePageSaysSo() {
    open("/city");

    page.locator("[data-locate]").click();

    assertThat(page.locator("[data-locate-status]")).containsText("Seguís en Buenos Aires");
    assertThat(page.locator("[data-locate]")).isEnabled();
    assertThat(page.locator("[aria-current=true][data-city]"))
      .hasAttribute("data-city", "buenos-aires");
  }

  /** Mirar otra ciudad a mitad de camino no muda un plan que ya tiene paradas. */
  @Test
  void aPlanStaysInTheCityOfItsFirstStop() {
    arrange().registerUser("Vera", "Viajera", "vera.viajera@unlam.edu.ar");
    PlansPage plans = new PlansPage(page);
    plans.navigateToCreatePlanModal();
    assertThat(page.locator("#plan-city")).hasText("El plan es en Buenos Aires.");
    plans.typeName("Plan con paradas");
    plans.typeEventDate(isoDateIn(9));
    plans.clickNextStep();
    plans.addFirstDraftPlace();

    open("/city/rome");

    assertThat(page.locator("#explore-app")).hasAttribute("data-city", "ROME");
    assertThat(page.locator("#draft-notes")).containsText("sigue siendo en Buenos Aires");
    plans.clickNextStep();
    plans.clickCreate();
    plans.waitForDetailPath();
    assertThat(page.locator("[data-plan-city]")).hasText("Buenos Aires");
    assertThat(page.locator("li.place-item")).hasCount(1);
  }

  private Locator citySwitch() {
    return page.locator("[data-city-switch]");
  }

  /** Sin la ciudad elegida que traen los demás tests. */
  private void arriveFrom(Browser.NewContextOptions options) {
    newContext(options);
    context.clearCookies();
  }
}
