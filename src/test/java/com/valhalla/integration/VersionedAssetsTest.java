package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Los estáticos fuera del live reload: la dirección lleva una versión y se guarda por un año. Los
 * demás tests de esta carpeta corren con el live reload prendido, donde no hay versiones.
 */
@WebIntegrationTest
@TestPropertySource(properties = "live.reload=false")
public class VersionedAssetsTest {

  private static final Pattern ADDRESS = Pattern.compile("(?:src|href)=\"(/(?:js|css)/[^\"]+)\"");
  private static final Pattern VERSIONED = Pattern.compile("/(?:js|css)/([0-9a-f]{12})/.+");

  @Autowired
  private WebApplicationContext webApplicationContext;

  private MockMvc mockMvc;

  @BeforeEach
  public void setUp() {
    mockMvc =
      MockMvcBuilders.webAppContextSetup(webApplicationContext).apply(springSecurity()).build();
  }

  /** Las de error también: con unas direcciones sí y otras no, un módulo entraría dos veces. */
  @ParameterizedTest
  @CsvSource(
    { "/, 200", "/explore, 200", "/auth/login, 200", "/admin/login, 200", "/no-existe, 404" }
  )
  public void everyScriptAndStylesheetOfAPageCarriesTheSameVersion(String page, int status)
    throws Exception {
    List<String> addresses = addressesIn(body(page, status));

    assertThat(addresses, not(empty()));
    Set<String> versions = new HashSet<>();
    for (String address : addresses) {
      Matcher versioned = VERSIONED.matcher(address);
      assertThat(address + " lleva versión", versioned.matches(), is(true));
      versions.add(versioned.group(1));
    }
    assertThat(versions, hasSize(1));
  }

  @Test
  public void aVersionedAddressIsKeptForAYearAndServesTheFile() throws Exception {
    for (String file : List.of("/js/lib/api.js", "/css/fonts/josefin-sans-latin.woff2")) {
      MockHttpServletResponse versioned = mockMvc
        .perform(get(withVersion(file, currentVersion())))
        .andExpect(status().isOk())
        .andExpect(
          header()
            .string(
              "Cache-Control",
              allOf(containsString("max-age=31536000"), containsString("immutable"))
            )
        )
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andReturn()
        .getResponse();
      MockHttpServletResponse plain = mockMvc
        .perform(get(file))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", "no-cache"))
        .andReturn()
        .getResponse();

      assertThat(versioned.getContentAsByteArray(), is(plain.getContentAsByteArray()));
    }
  }

  /** Lo que pide una página de antes de actualizar: no puede quedar guardado lo de ahora. */
  @Test
  public void anotherVersionIsNotFoundAndNotCached() throws Exception {
    mockMvc
      .perform(get(withVersion("/js/lib/api.js", "0123456789ab")))
      .andExpect(status().isNotFound())
      .andExpect(header().string("Cache-Control", containsString("no-store")));
    mockMvc
      .perform(get(withVersion("/js/lib/no-existe.js", currentVersion())))
      .andExpect(status().isNotFound())
      .andExpect(header().string("Cache-Control", containsString("no-store")));
  }

  /** Sus direcciones se guardan en la base, viajan en forms o las leen los scrapers. */
  @Test
  public void imagesAndTheManifestKeepTheirAddress() throws Exception {
    String landing = body("/");

    assertThat(landing, containsString("href=\"/manifest.json\""));
    assertThat(landing, containsString("href=\"/images/favicon.svg\""));
    assertThat(landing, containsString("/images/og-image.png\""));
    mockMvc
      .perform(get("/images/favicon.svg"))
      .andExpect(status().isOk())
      .andExpect(header().string("Cache-Control", "no-cache"));
  }

  @Test
  public void thePageDoesNotPollForChanges() throws Exception {
    assertThat(body("/"), not(containsString("/reload/version")));
    mockMvc.perform(get("/reload/version")).andExpect(status().isNotFound());
  }

  private String currentVersion() throws Exception {
    Matcher versioned = VERSIONED.matcher(addressesIn(body("/")).get(0));
    assertThat(versioned.matches(), is(true));
    return versioned.group(1);
  }

  private static String withVersion(String file, String version) {
    return file.replaceFirst("^/(js|css)/", "/$1/" + version + "/");
  }

  private String body(String page) throws Exception {
    return body(page, 200);
  }

  private String body(String page, int status) throws Exception {
    return mockMvc
      .perform(get(page))
      .andExpect(status().is(status))
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  private static List<String> addressesIn(String html) {
    List<String> addresses = new ArrayList<>();
    Matcher address = ADDRESS.matcher(html);
    while (address.find()) {
      addresses.add(address.group(1));
    }
    assertThat(addresses, hasItem(containsString("tailwind-browser.js")));
    return addresses;
  }
}
