package com.valhalla.e2e;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.options.FormData;
import com.microsoft.playwright.options.RequestOptions;
import com.valhalla.e2e.views.WebPage;
import com.valhalla.presentation.shared.LoginRedirects;
import java.net.URI;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the state a test starts from by posting the app's own forms, without rendering them.
 *
 * <p>Same endpoints, CSRF token, validation and session as the browser, so what it leaves behind is
 * what the UI would leave behind. What it skips is the page: creating a plan through the wizard
 * takes over a second and this takes a tenth of that. A test uses it for what it needs to
 * <em>exist</em>, never for what it is there to prove: the wizard, the sign-in forms and the
 * registration are driven for real by the tests about them ({@link PlansViewE2E}, {@link
 * LoginViewE2E}, {@link UserAuthViewE2E}).
 *
 * <p>The requests share cookies with the browser context, so signing in here signs its pages in.
 * No page navigates: the test opens the one it needs.
 */
final class Arrange {

  /** Password of every account created by {@link #registerUser}. */
  static final String PASSWORD = "secret123";

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Pattern CSRF_META = Pattern.compile("name=\"_csrf\" content=\"([^\"]+)\"");

  private final APIRequestContext http;
  private final String baseUrl;

  Arrange(BrowserContext context) {
    this.http = context.request();
    this.baseUrl = WebPage.serverUrl();
  }

  /** Signs in the seed admin, the only account {@link ResetDatabase} leaves. */
  void signInAsAdmin() {
    FormData form = FormData.create().set("email", "test@unlam.edu.ar").set("password", "password");
    submit("/admin/login", "/admin/validate-login", form, "/admin/home");
  }

  /** Signs in an account created by {@link #registerUser}. */
  void signInAs(String email) {
    FormData form = FormData.create().set("username", email).set("password", PASSWORD);
    submit("/auth/login", "/auth/validate-login", form, LoginRedirects.USER_LANDING);
  }

  /** Creates a USER account. As in the app, registering also opens its session. */
  void registerUser(String firstName, String lastName, String email) {
    FormData form = FormData
      .create()
      .set("firstName", firstName)
      .set("lastName", lastName)
      .set("email", email)
      .set("password", PASSWORD)
      .set("confirmPassword", PASSWORD);
    submit("/auth/register", "/auth/register", form, LoginRedirects.USER_LANDING);
  }

  /** Creates a plan owned by whoever is signed in and returns its id. */
  String createPlan(PlanDraft draft) {
    FormData form = FormData
      .create()
      .set("name", draft.name())
      .set("description", draft.description())
      .set("eventDate", draft.date())
      .set("eventTime", draft.startTime())
      .set("transportMode", draft.transportMode())
      .set("isPublic", draft.isPublic());
    if (draft.stops() > 0) {
      JsonNode catalog = catalog();
      for (int stop = 0; stop < draft.stops(); stop++) {
        form.set("places[" + stop + "].placeId", catalog.get(stop).get("id").asText());
      }
    }
    String detail = submit("/plans", "/plans", form, "/plans/[0-9a-f-]{36}");
    // As the browser would: the page behind the redirect consumes the "Plan creado." toast.
    get(detail);
    return detail.substring(detail.lastIndexOf('/') + 1);
  }

  /** Creates a "Sorprendeme" plan owned by whoever is signed in and returns its id. */
  String createSurprisePlan(String style, String budget) {
    FormData form = FormData
      .create()
      .set("budget", budget)
      .set("date", LocalDate.now().plusDays(30).toString())
      .set("people", "2")
      .set("style", style);
    String detail = submit("/plans/surprise", "/plans/surprise", form, "/plans/[0-9a-f-]{36}");
    return detail.substring(detail.lastIndexOf('/') + 1);
  }

  /** Makes whoever is signed in follow the author of a public plan. */
  void followAuthorOf(String planId) {
    String publicView = get("/plans/" + planId + "/public");
    Matcher author = Pattern.compile("/profile/([0-9a-f-]{36})").matcher(publicView);
    if (!author.find()) {
      throw new IllegalStateException("The public view of plan " + planId + " names no author");
    }
    String profile = "/profile/" + author.group(1);
    submit(profile, profile + "/follow", FormData.create(), profile);
  }

  /** Invites an account, with the role {@code guest} or {@code editor}, to a plan of whoever is signed in. */
  void invite(String planId, String email, String role) {
    FormData form = FormData.create().set("participantEmail", email).set("role", role);
    String detail = "/plans/" + planId;
    submit(detail, detail + "/participants/invite", form, detail);
  }

  /** The places in the order /explore lists them, which is the order the wizard offers them. */
  private JsonNode catalog() {
    try {
      return JSON.readTree(get("/api/places"));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("/api/places did not answer JSON", e);
    }
  }

  /**
   * Posts any other form of the app, with the fields given as name and value pairs. {@code
   * formPage} is a page of the current session and {@code expectedPath} a regex.
   */
  void post(String formPage, String action, String expectedPath, String... fields) {
    FormData form = FormData.create();
    for (int index = 0; index < fields.length; index += 2) {
      form.set(fields[index], fields[index + 1]);
    }
    submit(formPage, action, form, expectedPath);
  }

  /**
   * Posts a form with the CSRF token of the page that carries it and returns the path it redirects
   * to. A rejected form answers 200 or redirects elsewhere: failing here, with the reason, is what
   * keeps a broken arrange from surfacing later as a baffling assertion.
   */
  private String submit(String formPage, String action, FormData form, String expectedPath) {
    Matcher token = CSRF_META.matcher(get(formPage));
    if (!token.find()) {
      throw new IllegalStateException(formPage + " carries no CSRF token");
    }
    APIResponse response = http.post(
      baseUrl + action,
      RequestOptions.create().setForm(form.set("_csrf", token.group(1))).setMaxRedirects(0)
    );
    String location = response.headers().get("location");
    String path = location == null
      ? ""
      : URI.create(location).getPath().replaceAll(";jsessionid=.*", "");
    if (!path.matches(expectedPath)) {
      throw new IllegalStateException(
        "POST " +
        action +
        " had to redirect to " +
        expectedPath +
        " but answered " +
        response.status() +
        " " +
        location
      );
    }
    return path;
  }

  private String get(String path) {
    APIResponse response = http.get(baseUrl + path);
    if (!response.ok()) {
      throw new IllegalStateException("GET " + path + " answered " + response.status());
    }
    return response.text();
  }
}
