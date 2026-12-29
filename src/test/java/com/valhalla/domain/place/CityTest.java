package com.valhalla.domain.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Currency;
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

  @Test
  void whatExistedBeforeTheCitiesIsFromBuenosAires() {
    assertThat(new Place().getCity(), is(City.BUENOS_AIRES));
    assertThat(City.ORIGINAL_COLUMN_DEFAULT, is("'" + City.ORIGINAL.name() + "'"));
  }
}
