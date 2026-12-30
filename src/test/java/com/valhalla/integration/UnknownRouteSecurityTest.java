package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.ServletContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Qué recibe alguien sin sesión según la ruta: una que existe y está protegida lo manda al login,
 * una que no existe responde 404. La segunda mitad no puede abrir nada de la primera, así que las
 * rutas protegidas se prueban dos veces: una tabla escrita a mano y otra sacada de los controllers.
 */
@WebIntegrationTest
public class UnknownRouteSecurityTest {

  private static final String ID = "00000000-0000-0000-0000-000000000000";
  private static final String PAGE_NOT_FOUND = "Esta página no existe";
  private static final String PLAN_NOT_FOUND = "Este plan ya no existe o el link está incompleto";

  /** Lo que SecurityConfig abre sin sesión. Una ruta nueva que no esté acá tiene que pedir login. */
  private static final Set<String> PUBLIC_ROUTES = Set.of(
    "GET /",
    "GET /explore",
    "GET /for-you",
    "GET /language/{code}",
    "GET /city",
    "GET /photo-credits",
    "GET /city/{slug}",
    "GET /places/{id}",
    "GET /profile/{id}",
    "GET /sitemap.xml",
    "GET /reload/version",
    "GET /plans/{id}",
    "GET /plans/{id}/public",
    "GET /plans/{id}/og-image",
    "GET /plans/{id}/invitations/{token}/accept",
    "GET /api/places",
    "GET /api/plans",
    "GET /api/plans/public",
    "GET /api/plans/{planId}/places"
  );

  @Autowired
  private WebApplicationContext wac;

  @Autowired
  private RequestMappingHandlerMapping requestMappingHandlerMapping;

  private MockMvc mockMvc;

  @BeforeEach
  public void setUp() {
    this.mockMvc = MockMvcBuilders.webAppContextSetup(this.wac).apply(springSecurity()).build();
  }

  // --- Rutas protegidas: siguen mandando al login ---

  @ParameterizedTest
  @CsvSource(
    {
      "GET, /plans",
      "HEAD, /plans",
      "GET, /plans?error=x",
      "GET, /plans/calendar",
      "GET, /plans/surprise",
      "GET, /plans/" + ID + "/settings",
      "HEAD, /plans/" + ID,
      "GET, /notifications",
      "GET, /notifications?partial=true",
      "GET, /profile",
      "GET, /profile/change-password",
      "GET, /users",
      "POST, /plans",
      "POST, /plans/join",
      "POST, /plans/surprise",
      "POST, /plans/" + ID,
      "PUT, /plans/" + ID,
      "PUT, /plans/" + ID + "/name",
      "POST, /plans/" + ID + "/public",
      "POST, /plans/" + ID + "/delete",
      "DELETE, /plans/" + ID + "/delete",
      "POST, /plans/" + ID + "/clone",
      "POST, /plans/" + ID + "/leave",
      "POST, /plans/" + ID + "/invitations/token/accept",
      "POST, /plans/" + ID + "/join-requests",
      "POST, /bookmarks/" + ID,
      "POST, /notifications/read-all",
      "POST, /profile",
      "POST, /profile/theme",
      "PUT, /profile/theme",
      "POST, /users/" + ID + "/follow",
      "POST, /for-you",
      "POST, /api/plans/" + ID + "/places",
      "POST, /api/plans/" + ID + "/publish",
      "DELETE, /api/plans/" + ID + "/bookmarks",
    }
  )
  public void aProtectedRouteAsksForLogin(String method, String path) throws Exception {
    this.mockMvc.perform(request(HttpMethod.valueOf(method), path).with(csrf()))
      .andExpect(status().is3xxRedirection())
      .andExpect(redirectedUrlPattern("**/auth/login"));
  }

  /** Una ruta que existe con otro método no es una ruta desconocida. */
  @ParameterizedTest
  @CsvSource(
    {
      "DELETE, /plans",
      "GET, /plans/" + ID + "/clone",
      "GET, /plans/" + ID + "/leave",
      "GET, /bookmarks/" + ID,
      "GET, /notifications/read-all",
      "PUT, /plans/" + ID + "/public",
    }
  )
  public void aKnownRouteWithAnotherMethodAsksForLogin(String method, String path)
    throws Exception {
    this.mockMvc.perform(request(HttpMethod.valueOf(method), path).with(csrf()))
      .andExpect(redirectedUrlPattern("**/auth/login"));
  }

  /**
   * La misma pregunta para todos los controllers: ninguna ruta que mapean responde otra cosa que el
   * login, salvo las públicas. Un controller nuevo entra solo en esta cuenta.
   */
  @Test
  public void everyMappedRouteOutsideThePublicOnesAsksForLogin() throws Exception {
    List<String> open = new ArrayList<>();
    int checked = 0;
    for (RequestMappingInfo mapping : this.requestMappingHandlerMapping.getHandlerMethods()
      .keySet()) {
      for (String pattern : mapping.getPatternValues()) {
        for (HttpMethod method : methodsOf(mapping)) {
          String route = method + " " + pattern;
          if (pattern.startsWith("/auth") || pattern.startsWith("/admin/login")) {
            continue;
          }
          if (PUBLIC_ROUTES.contains(route)) {
            continue;
          }
          checked++;
          String path = pattern.replaceAll("\\{[^/]+}", ID);
          MockHttpServletResponse response =
            this.mockMvc.perform(request(method, path).with(csrf())).andReturn().getResponse();
          String login = pattern.startsWith("/admin") ? "/admin/login" : "/auth/login";
          String location = response.getRedirectedUrl();
          if (response.getStatus() != 302 || location == null || !location.endsWith(login)) {
            open.add(route + " -> " + response.getStatus() + " " + location);
          }
        }
      }
    }
    assertThat(open, is(empty()));
    assertThat("se recorrieron los controllers", checked, is(greaterThan(60)));
  }

  /** Unknown admin paths keep their own chain: nothing there says whether a route exists. */
  @ParameterizedTest
  @CsvSource({ "GET, /admin/nope", "POST, /admin/nope", "GET, /admin/plans/" + ID + "/nope" })
  public void theAdminAreaAlwaysAsksForItsOwnLogin(String method, String path) throws Exception {
    this.mockMvc.perform(request(HttpMethod.valueOf(method), path).with(csrf()))
      .andExpect(redirectedUrlPattern("**/admin/login"));
  }

  /** La API no cambia de contrato: su cliente reconoce la sesión vencida por el redirect. */
  @Test
  public void anUnknownApiWriteStillAsksForLogin() throws Exception {
    this.mockMvc.perform(request(HttpMethod.POST, "/api/nope").with(csrf()))
      .andExpect(redirectedUrlPattern("**/auth/login"));
  }

  @Test
  public void theLoginRedirectKeepsTheSavedRequest() throws Exception {
    MvcResult result = this.mockMvc.perform(get("/plans/calendar?month=2027-01")).andReturn();

    SavedRequest saved = (SavedRequest) result
      .getRequest()
      .getSession()
      .getAttribute("SPRING_SECURITY_SAVED_REQUEST");
    assertThat(saved, is(notNullValue()));
    assertThat(saved.getRedirectUrl(), containsString("/plans/calendar?month=2027-01"));
  }

  /** Iniciar sesión después de un link roto no puede devolver al link roto. */
  @Test
  public void anUnknownRouteIsNotRememberedForTheLogin() throws Exception {
    MvcResult result = this.mockMvc.perform(get("/nope")).andReturn();

    assertThat(
      result.getRequest().getSession().getAttribute("SPRING_SECURITY_SAVED_REQUEST"),
      is(nullValue())
    );
  }

  // --- Rutas que no existen: 404 con la página de error ---

  @ParameterizedTest
  @CsvSource(
    {
      "GET, /nope",
      "GET, /nope/",
      "GET, /nope.html",
      "GET, /administrador",
      "GET, /explore/",
      "GET, /plan/" + ID,
      "GET, /profile/123",
      "GET, /places/123",
      "POST, /nope",
      "DELETE, /nope",
    }
  )
  public void anUnknownRouteAnswersNotFound(String method, String path) throws Exception {
    this.mockMvc.perform(request(HttpMethod.valueOf(method), path).with(csrf()))
      .andExpect(status().isNotFound())
      .andExpect(content().contentTypeCompatibleWith("text/html"))
      .andExpect(content().string(containsString(PAGE_NOT_FOUND)))
      .andExpect(content().string(containsString("href=\"/for-you\"")))
      // La barra del visitante: la página se dibuja fuera de un controller, igual que cualquier otra.
      .andExpect(content().string(containsString("Iniciar sesión")))
      .andExpect(content().string(not(containsString("Mis planes"))));
  }

  @ParameterizedTest
  @CsvSource(
    {
      "GET, /plans/",
      "GET, /plans/01a2ac0e-ea6a-7efb",
      "GET, /plans/01a2ac0e-ea6a-7efb/public",
      "GET, /plans/" + ID,
      "GET, /plans/" + ID + "/public",
      "GET, /plans/" + ID + "/publi",
      "GET, /plans/" + ID + "/public/",
      "GET, /plans/" + ID + "/invitations/token/accept",
      "POST, /plans/01a2ac0e-ea6a-7efb/clone",
    }
  )
  public void aBrokenPlanLinkSaysSo(String method, String path) throws Exception {
    this.mockMvc.perform(request(HttpMethod.valueOf(method), path).with(csrf()))
      .andExpect(status().isNotFound())
      .andExpect(content().string(containsString(PLAN_NOT_FOUND)))
      .andExpect(content().string(containsString("Ver planes públicos")));
  }

  /** Con sesión la página es la misma, con la barra de siempre y la vuelta a Mis planes. */
  @Test
  public void aSignedInPersonGetsTheSamePageWithTheirOwnWayOut() throws Exception {
    for (String path : List.of("/nope", "/plans/" + ID)) {
      this.mockMvc.perform(get(path).with(user("nadie@test.com")))
        .andExpect(status().isNotFound())
        .andExpect(model().attributeExists("userInitial"))
        .andExpect(content().string(containsString("Ver planes públicos")))
        .andExpect(content().string(containsString("Mis planes")))
        .andExpect(content().string(not(containsString("Volver al inicio"))));
    }
  }

  @Test
  public void aHeadToAnUnknownRouteAnswersNotFound() throws Exception {
    this.mockMvc.perform(request(HttpMethod.HEAD, "/nope")).andExpect(status().isNotFound());
  }

  /**
   * MockMvc registra un contexto raíz que el servidor no tiene. Sin él, la página se dibuja con el
   * contexto del DispatcherServlet, como en producción.
   */
  @Test
  public void thePageDoesNotNeedARootContext() throws Exception {
    ServletContext servletContext = this.wac.getServletContext();
    String key = WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE;
    Object root = servletContext.getAttribute(key);
    servletContext.removeAttribute(key);
    try {
      this.mockMvc.perform(get("/nope"))
        .andExpect(status().isNotFound())
        .andExpect(content().string(containsString(PAGE_NOT_FOUND)));
    } finally {
      servletContext.setAttribute(key, root);
    }
  }

  /** El texto de la página nunca sale de la URL. */
  @Test
  public void theUrlIsNeverPrinted() throws Exception {
    this.mockMvc.perform(get("/nope").param("error", "texto-de-la-url"))
      .andExpect(status().isNotFound())
      .andExpect(content().string(not(containsString("texto-de-la-url"))));
  }

  private static List<HttpMethod> methodsOf(RequestMappingInfo mapping) {
    Set<RequestMethod> methods = mapping.getMethodsCondition().getMethods();
    if (methods.isEmpty()) {
      return List.of(HttpMethod.GET, HttpMethod.POST);
    }
    return methods.stream().map(RequestMethod::asHttpMethod).toList();
  }
}
