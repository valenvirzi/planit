package com.valhalla.e2e;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Tracing;
import com.microsoft.playwright.options.Cookie;
import com.valhalla.domain.place.City;
import com.valhalla.e2e.views.WebPage;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.extension.TestWatcher;

/**
 * Shared Playwright lifecycle for the E2E suite: one browser for the whole run, one context and
 * page per test, and a screenshot plus trace kept whenever a test fails.
 *
 * <p>Headless and pacing come from system properties, so watching a run no longer means editing
 * test code:
 *
 * <pre>
 *   mvn failsafe:integration-test failsafe:verify "-De2e.headed=true" "-De2e.slowMo=300"
 * </pre>
 *
 * <p>Failure artifacts land in {@code target/e2e-artifacts/}, which the CI e2e job uploads.
 */
abstract class E2eBase {

  private static final boolean HEADED = Boolean.getBoolean("e2e.headed");
  private static final int SLOW_MO = Integer.getInteger("e2e.slowMo", 0);
  private static final Path ARTIFACT_DIR = Path.of("target", "e2e-artifacts");

  /**
   * The host the pages link to and the suite must not depend on: the map tiles. It fails to resolve
   * inside the browser, so nothing leaves the machine. Not {@code context.route}: while a route is
   * registered Playwright turns the HTTP cache off, and every page then downloads and compiles its
   * scripts again. A test that needs a tile to load stubs it on its own page.
   */
  static final String BLOCKED_HOSTS =
    "--host-resolver-rules=MAP *.tile.openstreetmap.org ~NOTFOUND";

  /** The suite reads the Spanish texts. LanguageE2E is the one that asks for English. */
  private static final String SPANISH = "--accept-lang=es-AR";

  static Browser browser;

  BrowserContext context;
  Page page;

  /**
   * The browser lives in JUnit's root store: the first class launches it and JUnit closes it after
   * the last one. Tests stay isolated through their context, which is what holds cookies, storage
   * and cache.
   */
  private record SharedBrowser(Playwright playwright, Browser browser) implements AutoCloseable {
    @Override
    public void close() {
      playwright.close();
    }
  }

  @RegisterExtension
  static final BeforeAllCallback sharedBrowser = test ->
    browser =
      test
        .getRoot()
        .getStore(ExtensionContext.Namespace.GLOBAL)
        .computeIfAbsent(SharedBrowser.class, key -> launchBrowser(), SharedBrowser.class)
        .browser();

  private static SharedBrowser launchBrowser() {
    Playwright playwright = Playwright.create();
    // --hide-scrollbars: los viewports del suite (320x568, 390x844) emulan telefonos, cuyos
    // scrollbars son overlay y no ocupan layout. Sin este flag Chromium de escritorio reserva
    // 15px de scrollbar vertical y el ancho util queda en 305px, lo que hace medir celdas del
    // calendario 1px por debajo del target tactil en CalendarE2E por un artefacto del
    // entorno, no del producto.
    Browser chromium = playwright
      .chromium()
      .launch(
        new BrowserType.LaunchOptions()
          .setHeadless(!HEADED)
          .setSlowMo(SLOW_MO)
          .setArgs(List.of("--hide-scrollbars", BLOCKED_HOSTS, SPANISH))
      );
    return new SharedBrowser(playwright, chromium);
  }

  @BeforeEach
  void openContext() {
    ResetDatabase.cleanDatabase();
    newContext();
  }

  /**
   * Owns teardown as well as artifact capture, because the context has to stay open past the test
   * method and {@code TestWatcher} is the only hook that fires while it still is.
   *
   * <p>An {@code @AfterEach} method cannot do this: it runs before {@code testFailed}, so the page
   * is already closed by the time there is anything to capture. Nor can an after-each callback spot
   * the failure — {@code ExtensionContext.getExecutionException()} is still empty there, and an
   * {@code AfterEachCallback} declared on a superclass is never invoked.
   */
  @RegisterExtension
  final TestWatcher lifecycle = new TestWatcher() {
    @Override
    public void testFailed(ExtensionContext test, Throwable cause) {
      saveFailureArtifacts(test);
      closeContexts();
    }

    @Override
    public void testSuccessful(ExtensionContext test) {
      closeContexts();
    }

    @Override
    public void testAborted(ExtensionContext test, Throwable cause) {
      closeContexts();
    }
  };

  /** All of them, because a test that switches session leaves the earlier ones open. */
  private void closeContexts() {
    List.copyOf(browser.contexts()).forEach(BrowserContext::close);
  }

  /** Starts a fresh context and page, for a test that has to switch session mid-test. */
  void newContext() {
    newContext(new Browser.NewContextOptions());
  }

  /** Same, for a test that emulates another device. */
  void newContext(Browser.NewContextOptions options) {
    context = browser.newContext(options);
    chooseCity(context, City.BUENOS_AIRES);
    // Snapshots only: the screencast slows every page down, passing tests included, and the
    // snapshots already let the trace viewer show each step.
    context.tracing().start(new Tracing.StartOptions().setSnapshots(true));
    page = context.newPage();
  }

  /** The places and plans of the suite are in Buenos Aires; VisitorCityE2E covers the rest. */
  static void chooseCity(BrowserContext visitor, City city) {
    visitor.addCookies(
      List.of(new Cookie("planit-city", city.getSlug()).setUrl(WebPage.serverUrl()))
    );
  }

  /** Builds state for the current context's session; see {@link Arrange}. */
  Arrange arrange() {
    return new Arrange(context);
  }

  /** Opens a path of the app in the current page. */
  void open(String path) {
    page.navigate(WebPage.serverUrl() + path);
  }

  /**
   * Waits until the browser build of Tailwind has generated its stylesheet and the layout has
   * revealed the page. Before that the utility classes have no effect, so a measurement is
   * meaningless and {@code isVisible()} is false.
   */
  void awaitStyles() {
    page.waitForFunction(
      "() => [...document.querySelectorAll('head style')]" +
      ".some(style => style.textContent.includes('tailwindcss v'))" +
      " && getComputedStyle(document.documentElement).visibility === 'visible'"
    );
  }

  /** Waits two frames: enough for a resize or a scroll to reach the layout being measured. */
  void awaitLayout() {
    page.evaluate(
      "() => new Promise(done => requestAnimationFrame(() => requestAnimationFrame(done)))"
    );
  }

  /**
   * ISO date {@code days} from now, computed at call time: the create wizard's date input renders
   * {@code min=${today}} from the server's own {@code LocalDate.now()}, so a hardcoded literal
   * eventually falls below the min and {@code nextPlanStep()} silently refuses to advance past
   * step 1 (the carousel track then covers the later steps and Playwright times out).
   */
  protected static String isoDateIn(int days) {
    return LocalDate.now().plusDays(days).toString();
  }

  /** The {@code dd/MM/yyyy} label the app renders for an ISO date, to keep assertions in sync. */
  protected static String dateLabel(String isoDate) {
    return LocalDate.parse(isoDate).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
  }

  /** La fecha de un plan en palabras, como la escribe `PlanDates`: "Lunes 4 de enero". */
  protected static String dayInWords(String isoDate) {
    LocalDate date = LocalDate.parse(isoDate);
    String pattern = date.getYear() == LocalDate.now().getYear()
      ? "EEEE d 'de' MMMM"
      : "EEEE d 'de' MMMM 'de' yyyy";
    String label = DateTimeFormatter
      .ofPattern(pattern, Locale.forLanguageTag("es-AR"))
      .format(date);
    return label.substring(0, 1).toUpperCase(Locale.ROOT) + label.substring(1);
  }

  private void saveFailureArtifacts(ExtensionContext test) {
    Path dir = ARTIFACT_DIR.resolve(artifactName(test));
    try {
      page.screenshot(
        new Page.ScreenshotOptions().setPath(dir.resolve("screenshot.png")).setFullPage(true)
      );
      context.tracing().stop(new Tracing.StopOptions().setPath(dir.resolve("trace.zip")));
    } catch (RuntimeException e) {
      // A browser that already died must not replace the real test failure with a harness one.
      System.err.println(
        "Could not save E2E artifacts for " + test.getDisplayName() + ": " + e.getMessage()
      );
    }
  }

  private String artifactName(ExtensionContext test) {
    String className = test.getTestClass().map(Class::getSimpleName).orElse("E2E");
    String methodName = test.getTestMethod().map(Method::getName).orElse("unknown");
    return className + "-" + methodName;
  }
}
