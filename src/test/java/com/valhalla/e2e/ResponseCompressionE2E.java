package com.valhalla.e2e;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.Matchers.not;

import com.valhalla.e2e.views.WebPage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Lo que viaja por la red (WEB-INF/jetty-ee10-web.xml). Va contra el servidor levantado porque
 * comprimir es trabajo de Jetty y MockMvc no lo tiene; y con el cliente HTTP de Java porque el
 * navegador descomprime sin contarlo.
 */
public class ResponseCompressionE2E extends E2eBase {

  private static final String SCRIPT = "/js/vue.global.prod.js";
  private static final Pattern CSRF_META = Pattern.compile("name=\"_csrf\" content=\"([^\"]+)\"");

  private final HttpClient client = HttpClient
    .newBuilder()
    .version(HttpClient.Version.HTTP_1_1)
    .build();

  @ParameterizedTest
  @ValueSource(strings = { SCRIPT, "/css/brand.css", "/images/favicon.svg", "/api/places" })
  void shouldCompressTextWithoutChangingIt(String path) throws Exception {
    HttpResponse<byte[]> plain = get(path);
    HttpResponse<byte[]> gzipped = get(path, "Accept-Encoding", "gzip, deflate, br");

    assertThat(header(plain, "Content-Encoding"), is(""));
    assertThat(varyOf(plain), hasItem("Accept-Encoding"));
    assertThat(header(gzipped, "Content-Encoding"), is("gzip"));
    assertThat(varyOf(gzipped), hasItem("Accept-Encoding"));
    assertThat(header(gzipped, "Content-Type"), is(header(plain, "Content-Type")));
    assertThat(header(gzipped, "Cache-Control"), is(header(plain, "Cache-Control")));
    assertThat(gzipped.body().length, is(lessThan(plain.body().length)));
    assertThat("mismo contenido", Arrays.equals(gunzip(gzipped), plain.body()), is(true));
  }

  @Test
  void shouldCompressPagesAndAnswerHeadWithTheSameHeaders() throws Exception {
    HttpResponse<byte[]> page = get("/", "Accept-Encoding", "gzip");
    HttpResponse<byte[]> head = send(
      request("/", "Accept-Encoding", "gzip").method("HEAD", HttpRequest.BodyPublishers.noBody())
    );

    assertThat(header(page, "Content-Encoding"), is("gzip"));
    assertThat(varyOf(page), hasItem("Accept-Encoding"));
    assertThat(text(gunzip(page)).strip(), endsWith("</html>"));
    assertThat(head.statusCode(), is(200));
    assertThat(head.body().length, is(0));
    assertThat(header(head, "Content-Encoding"), is("gzip"));
    assertThat(varyOf(head), hasItem("Accept-Encoding"));
  }

  @Test
  void shouldLeaveImagesAndSmallResponsesAsTheyAre() throws Exception {
    arrange().signInAsAdmin();
    String planId = arrange().createPlan(PlanDraft.named("Plan con portada").published());
    List<String> paths = List.of(
      "/images/og-image.png",
      "/css/fonts/josefin-sans-latin.woff2",
      "/plans/" + planId + "/og-image",
      "/manifest.json"
    );

    for (String path : paths) {
      HttpResponse<byte[]> response = get(path, "Accept-Encoding", "gzip");

      assertThat(path, response.statusCode(), is(200));
      assertThat(path, header(response, "Content-Encoding"), is(""));
      assertThat(
        path,
        header(response, "Content-Length"),
        is(String.valueOf(response.body().length))
      );
    }
  }

  @Test
  void shouldKeepAnsweringNotModified() throws Exception {
    String lastModified = header(get(SCRIPT, "Accept-Encoding", "gzip"), "Last-Modified");

    HttpResponse<byte[]> response = get(
      SCRIPT,
      "Accept-Encoding",
      "gzip",
      "If-Modified-Since",
      lastModified
    );

    assertThat(response.statusCode(), is(304));
    assertThat(response.body().length, is(0));
    assertThat(header(response, "Content-Encoding"), is(""));
    assertThat(varyOf(response), hasItem("Accept-Encoding"));
    assertThat(header(response, "Last-Modified"), is(lastModified));
  }

  /** Un tramo se cuenta sobre los bytes sin comprimir: pegado a una copia comprimida la rompe. */
  @ParameterizedTest
  @ValueSource(strings = { SCRIPT, "/css/brand.css", "/images/favicon.svg" })
  void shouldSendTheWholeTextWhenAskedForARange(String path) throws Exception {
    HttpResponse<byte[]> response = get(path, "Accept-Encoding", "gzip", "Range", "bytes=100-4999");

    assertThat(response.statusCode(), is(200));
    assertThat(header(response, "Content-Range"), is(""));
    assertThat("completo", Arrays.equals(gunzip(response), get(path).body()), is(true));
  }

  @Test
  void shouldKeepRedirectsAndErrorPages() throws Exception {
    HttpResponse<byte[]> redirect = get("/plans", "Accept-Encoding", "gzip");
    HttpResponse<byte[]> missing = get("/no-existe", "Accept-Encoding", "gzip");

    assertThat(redirect.statusCode(), is(302));
    assertThat(header(redirect, "Location"), containsString("/auth/login"));
    assertThat(missing.statusCode(), is(404));
    // Jetty comprime solo las respuestas exitosas.
    assertThat(header(missing, "Content-Encoding"), is(""));
    assertThat(text(missing.body()).strip(), endsWith("</html>"));
  }

  /**
   * Comprimir paginas con el token adentro cuenta con que viaje enmascarado, con una mascara nueva
   * por respuesta: es el default de Spring Security y este test avisa si alguien lo cambia.
   */
  @Test
  void shouldWriteADifferentCsrfTokenInEveryPageOfASession() {
    arrange().signInAsAdmin();

    assertThat(csrfTokenOf("/admin/home"), is(not(equalTo(csrfTokenOf("/admin/home")))));
  }

  private String csrfTokenOf(String path) {
    Matcher token = CSRF_META.matcher(context.request().get(WebPage.serverUrl() + path).text());
    assertThat("hay token en " + path, token.find(), is(true));
    return token.group(1);
  }

  private HttpResponse<byte[]> get(String path, String... headers) throws Exception {
    return send(request(path, headers));
  }

  private static HttpRequest.Builder request(String path, String... headers) {
    HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(WebPage.serverUrl() + path));
    return headers.length == 0 ? request : request.headers(headers);
  }

  private HttpResponse<byte[]> send(HttpRequest.Builder request)
    throws IOException, InterruptedException {
    return client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
  }

  private static String header(HttpResponse<?> response, String name) {
    return response.headers().firstValue(name).orElse("");
  }

  private static List<String> varyOf(HttpResponse<?> response) {
    return response.headers().allValues("Vary");
  }

  private static byte[] gunzip(HttpResponse<byte[]> response) throws IOException {
    try (GZIPInputStream body = new GZIPInputStream(new ByteArrayInputStream(response.body()))) {
      return body.readAllBytes();
    }
  }

  private static String text(byte[] body) {
    return new String(body, StandardCharsets.UTF_8);
  }
}
