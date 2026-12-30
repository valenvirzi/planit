package com.valhalla.presentation.city;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import com.valhalla.domain.place.City;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

class VisitorCityTest {

  @ParameterizedTest
  @CsvSource(
    {
      "Asia/Tokyo, TOKYO",
      "America/Argentina/Buenos_Aires, BUENOS_AIRES",
      "America/Buenos_Aires, BUENOS_AIRES",
      "America/New_York, NEW_YORK",
      "Atlantic/Reykjavik, NEW_YORK",
      "cualquier-cosa, NEW_YORK",
    }
  )
  void theFirstGuessIsTheCityOfTheTimeZone(String zone, City city) {
    MockHttpServletRequest request = visit(new Cookie("planit-time-zone", zone));

    assertThat(VisitorCity.of(request), is(city));
    assertThat("ya se sabe", VisitorCity.zonesToReload(request), is(nullValue()));
  }

  @Test
  void theChosenCityWinsOverTheTimeZone() {
    Cookie inTokyo = new Cookie("planit-time-zone", "Asia/Tokyo");

    assertThat(VisitorCity.of(visit(new Cookie("planit-city", "paris"), inTokyo)), is(City.PARIS));
    assertThat(VisitorCity.of(visit(new Cookie("planit-city", "nada"), inTokyo)), is(City.TOKYO));
  }

  @Test
  void theFirstVisitGetsTheDefaultAndTheZonesThatChangeIt() {
    MockHttpServletRequest request = visit();

    assertThat(VisitorCity.of(request), is(City.NEW_YORK));
    List<String> zones = List.of(VisitorCity.zonesToReload(request).split(" "));
    assertThat(zones, hasItems("Asia/Tokyo", "America/Buenos_Aires", "Europe/London"));
    assertThat("ya salió con esa", zones, not(hasItem("America/New_York")));
  }

  @Test
  void aFormIsNeverSentTwiceToFindTheCity() {
    MockHttpServletRequest request = visit();
    request.setMethod("POST");

    assertThat(VisitorCity.zonesToReload(request), is(nullValue()));
  }

  @Test
  void whoeverChoseDoesNotNeedAGuess() {
    assertThat(
      VisitorCity.zonesToReload(visit(new Cookie("planit-city", "rome"))),
      is(nullValue())
    );
  }

  private static MockHttpServletRequest visit(Cookie... cookies) {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/explore");
    request.setCookies(cookies);
    return request;
  }
}
