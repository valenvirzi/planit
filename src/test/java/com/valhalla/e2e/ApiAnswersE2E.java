package com.valhalla.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.valhalla.e2e.views.ResetPasswordPage;
import com.valhalla.e2e.views.WebPage;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Qué entiende {@code lib/api.js} de cada respuesta: una sesión que terminó se dice como tal, y una
 * página de error del servidor o de un proxy se dice con su status (docs/guide-js.md, R6). Los casos
 * de sesión terminada son los del servidor de verdad.
 */
public class ApiAnswersE2E extends E2eBase {

  private static final String SESSION_ENDED = "401 Tu sesión venció. Iniciá sesión de nuevo.";
  private static final String EMAIL = "respuestas@unlam.edu.ar";
  private static final String PLAN = "00000000-0000-0000-0000-000000000000";
  private static final String STUBBED = "/api/places";

  @BeforeEach
  void openAPageWithASession() {
    arrange().registerUser("Ana", "Respuesta", EMAIL);
    open("/for-you");
  }

  @Test
  void unaPaginaDeErrorSeDiceConSuStatus() {
    for (int status : new int[] { 404, 500, 502, 503 }) {
      answerWithAPage(status);
      assertEquals(status + " La operación falló (" + status + ").", apiFetch("GET", STUBBED));
      assertEquals(status + " La operación falló (" + status + ").", apiFetch("POST", STUBBED));
    }
  }

  /** Un GET no lleva token: si se lo rechaza, no es porque la sesión haya terminado. */
  @Test
  void unRechazoAlLeerNoEsUnaSesionVencida() {
    answerWithAPage(403);
    assertEquals("403 La operación falló (403).", apiFetch("GET", STUBBED));
  }

  /** Jetty le agrega una página propia al 403 de un POST, y al de un PUT o un DELETE no. */
  @Test
  void loQueSeMandaSinSesionSeDiceComoSesionVencida() {
    context.clearCookies();

    assertEquals(SESSION_ENDED, apiFetch("POST", "/api/plans"));
    assertEquals(SESSION_ENDED, apiFetch("DELETE", "/api/plans/" + PLAN + "/bookmarks"));
    assertEquals(SESSION_ENDED, apiFetch("PUT", "/plans/" + PLAN + "/name?name=x"));
  }

  @Test
  void elLoginEnLugarDeLaRespuestaEsUnaSesionVencida() {
    answerWithAPage(200);
    assertEquals(SESSION_ENDED, apiFetch("GET", STUBBED), "sin redirect a la vista");

    context.clearCookies();
    assertEquals(SESSION_ENDED, apiFetch("GET", "/notifications"), "redirigido al login");
  }

  /**
   * Con la sesión cerrada desde otro lado el pedido se repite como invitado, y lo que era de esa
   * cuenta contesta que no existe: sigue siendo la sesión lo que falta.
   */
  @Test
  void loQueYaNoSePuedeLeerConLaSesionCerradaTambienLoEs() {
    String itinerary = "/api/plans/" + PLAN + "/places";
    assertEquals(
      "404 No encontramos ese plan o esa parada. Recargá la página.",
      apiFetch("GET", itinerary)
    );

    // Solo el primer pedido se entera, y la recarga automática de desarrollo no tiene que ser él.
    page.route("**/reload/version*", Route::abort);
    ResetDatabase.seedPasswordReset(EMAIL, "token-de-las-respuestas");
    Page otherDevice = browser.newContext().newPage();
    new ResetPasswordPage(otherDevice, "token-de-las-respuestas")
      .choosePassword("la-nueva-clave", "la-nueva-clave");
    new WebPage(otherDevice).waitForPath("/auth/login");

    assertEquals(SESSION_ENDED, apiFetch("GET", itinerary));
  }

  private void answerWithAPage(int status) {
    page.unroute("**" + STUBBED);
    page.route(
      "**" + STUBBED,
      route ->
        route.fulfill(
          new Route.FulfillOptions()
            .setStatus(status)
            .setContentType("text/html;charset=utf-8")
            .setBody("<html><body><h1>Una página</h1></body></html>")
        )
    );
  }

  /** El status y el mensaje con que falla, que es lo que ve quien la llama. */
  private String apiFetch(String method, String url) {
    return (String) page.evaluate(
      """
      async ([method, url]) => {
        const { apiFetch } = await import('/js/lib/api.js');
        try {
          return `sin error: ${(await apiFetch(url, { method })).status}`;
        } catch (error) {
          return `${error.status} ${error.message}`;
        }
      }
      """,
      List.of(method, url)
    );
  }
}
