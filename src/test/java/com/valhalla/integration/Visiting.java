package com.valhalla.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.valhalla.domain.place.City;
import jakarta.servlet.http.Cookie;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Los pedidos de quien eligió una ciudad: sin eso le toca Nueva York, y los planes que arman los
 * tests son de Buenos Aires.
 */
final class Visiting {

  private Visiting() {}

  /** Para {@code MockMvcBuilders...defaultRequest(...)}. */
  static MockHttpServletRequestBuilder buenosAires() {
    return in(City.BUENOS_AIRES);
  }

  static MockHttpServletRequestBuilder in(City city) {
    return get("/").cookie(new Cookie("planit-city", city.getSlug()));
  }
}
