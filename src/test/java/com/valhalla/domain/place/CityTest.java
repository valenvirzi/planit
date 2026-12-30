package com.valhalla.domain.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class CityTest {

  /** Lunes a las 20 en Nueva York: en Tokio ya es martes. */
  @ParameterizedTest
  @CsvSource(
    { "NEW_YORK, 2026-12-28", "LOS_ANGELES, 2026-12-28", "LONDON, 2026-12-29", "TOKYO, 2026-12-29" }
  )
  void todayIsTheDayInTheCity(City city, LocalDate today) {
    Clock clock = Clock.fixed(Instant.parse("2026-12-29T01:00:00Z"), ZoneOffset.UTC);

    assertThat(city.today(clock), is(today));
  }

  @ParameterizedTest
  @EnumSource(City.class)
  void theMapOpensInsideTheCity(City city) {
    BoundingBox area = city.getArea();

    assertThat(
      city.getCenter().latitude(),
      closeTo((area.south() + area.north()) / 2, (area.north() - area.south()) / 2)
    );
    assertThat(
      city.getCenter().longitude(),
      closeTo((area.west() + area.east()) / 2, (area.east() - area.west()) / 2)
    );
    assertThat(city.getZone(), is(notNullValue()));
    assertThat(Currency.getInstance(city.getCurrency()), is(notNullValue()));
  }

  /** El centro está adentro de la suya y de ninguna otra. */
  @ParameterizedTest
  @EnumSource(City.class)
  void aPointBelongsToTheCityAroundIt(City city) {
    GeoPoint center = city.getCenter();

    assertThat(City.at(center.latitude(), center.longitude()), is(Optional.of(city)));
    for (City other : City.values()) {
      assertThat(
        city + " y " + other,
        city.getArea().intersection(other.getArea()),
        is(city == other ? city.getArea() : null)
      );
    }
  }

  @Test
  void aPointOutsideEveryCityHasNone() {
    assertThat("Rosario", City.at(-32.95, -60.65), is(Optional.empty()));
    assertThat("al norte de Buenos Aires", City.at(-34, -58.4), is(Optional.empty()));
    assertThat("al oeste", City.at(-34.6, -59), is(Optional.empty()));
    assertThat("al este", City.at(-34.6, -58), is(Optional.empty()));
  }

  @ParameterizedTest
  @EnumSource(City.class)
  void eachCityIsFoundByItsNameInTheUrl(City city) {
    assertThat(City.ofSlug(city.getSlug()), is(Optional.of(city)));
  }

  @Test
  void aNameInTheUrlHasNoSpacesOrUnderscores() {
    assertThat(City.NEW_YORK.getSlug(), is("new-york"));
    assertThat(City.ofSlug("NEW_YORK"), is(Optional.empty()));
    assertThat(City.ofSlug(null), is(Optional.empty()));
  }

  /** Nueva York y Miami comparten la hora: gana la primera. */
  @Test
  void aTimeZoneIsRecognizedByAnyOfItsNames() {
    Map<String, City> cities = City.perTimeZone();

    assertThat(cities.get("America/New_York"), is(City.NEW_YORK));
    assertThat(cities.get("US/Eastern"), is(City.NEW_YORK));
    assertThat(cities.get("America/Buenos_Aires"), is(City.BUENOS_AIRES));
    assertThat(cities.get("Atlantic/Reykjavik"), is(nullValue()));
  }

  @Test
  void whatExistedBeforeTheCitiesIsFromBuenosAires() {
    assertThat(new Place().getCity(), is(City.BUENOS_AIRES));
    assertThat(City.ORIGINAL_COLUMN_DEFAULT, is("'" + City.ORIGINAL.name() + "'"));
  }
}
