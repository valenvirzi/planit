package com.valhalla;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import jakarta.servlet.SessionCookieConfig;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockServletContext;

public class MyServletInitializerTest {

  @ParameterizedTest
  @CsvSource({ "https://planit.example, true", "http://localhost:8080, false", ", false" })
  public void theSessionCookieTravelsOnlyOverHttpsWhereTheSiteIsPublishedThatWay(
    String baseUrl,
    boolean secure
  ) {
    MockServletContext context = new MockServletContext();

    MyServletInitializer.protectSessionCookie(context, baseUrl);

    SessionCookieConfig cookie = context.getSessionCookieConfig();
    assertThat(cookie.isSecure(), is(secure));
    assertThat(cookie.isHttpOnly(), is(true));
    assertThat(cookie.getAttribute("SameSite"), is("Lax"));
  }
}
