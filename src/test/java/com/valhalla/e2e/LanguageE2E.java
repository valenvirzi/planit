package com.valhalla.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.RequestOptions;
import com.valhalla.e2e.views.WebPage;
import java.util.regex.Pattern;
import org.hamcrest.MatcherAssert;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;

/** El sitio en inglés: a quien le toca, cómo se cambia, y que los scripts sigan a la página. */
public class LanguageE2E extends E2eBase {

  private static Browser.NewContextOptions inEnglish() {
    return new Browser.NewContextOptions().setLocale("en-US");
  }

  @Test
  void aGuestSwitchesTheLanguageAndTheChoiceStays() {
    newContext(inEnglish());
    String baseUrl = new WebPage(page).baseUrl();

    page.navigate(baseUrl + "/auth/login?redirect=/explore");
    assertThat(page.locator("html")).hasAttribute("lang", "en");
    assertThat(page.locator("main h1")).hasText("Sign in");

    page.locator("nav [data-language-link]").click();
    assertThat(page).hasURL(Pattern.compile("/auth/login\\?redirect="));
    assertThat(page.locator("html")).hasAttribute("lang", "es");
    assertThat(page.locator("main h1")).hasText("Iniciar sesión");

    page.navigate(baseUrl + "/auth/register");
    assertThat(page.locator("main h1")).hasText("Crear cuenta");
  }

  @Test
  void theAccountMenuSwitchesTheLanguageAndTheScriptsFollow() {
    newContext(inEnglish());
    arrange().registerUser("Ada", "Lovelace", "ada.idioma@unlam.edu.ar");
    page.navigate(new WebPage(page).baseUrl() + "/plans?saved=true");
    Locator closeNotice = page.locator(".planit-toast button");
    assertThat(page.locator(".planit-toast")).containsText("Settings saved.");
    assertThat(closeNotice).hasAttribute("aria-label", "Close notice");

    page.locator("#navbar-avatar").click();
    Locator language = page.locator("#menu-language");
    assertThat(language).hasText("Español");
    language.click();

    assertThat(page.locator("html")).hasAttribute("lang", "es");
    assertThat(page).hasURL(Pattern.compile("/plans"));
  }

  /** Los filtros de seguridad contestan antes de que Spring MVC sepa el idioma. */
  @Test
  void aPageDrawnBeforeReachingAControllerIsInTheSameLanguage() {
    APIResponse response = context
      .request()
      .post(
        new WebPage(page).baseUrl() + "/auth/register",
        RequestOptions
          .create()
          .setHeader("Sec-Fetch-Mode", "navigate")
          .setHeader("Accept-Language", "en")
      );
    MatcherAssert.assertThat(response.status(), Matchers.is(403));
    MatcherAssert.assertThat(response.text(), Matchers.containsString("Skip to content"));
  }
}
