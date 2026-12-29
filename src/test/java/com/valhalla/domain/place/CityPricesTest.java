package com.valhalla.domain.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;

import com.valhalla.domain.plan.TransportMode;
import java.math.BigDecimal;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CityPricesTest {

  @ParameterizedTest
  @CsvSource(
    {
      "RESTAURANT, 12000, 35",
      "BAR, 8000, 23",
      "CAFE, 4000, 12",
      "MUSEUM, 5000, 15",
      "SHOPPING, 6000, 18",
      "NIGHTLIFE, 10000, 29",
      "CULTURE, 4000, 12",
      "SPORT, 7000, 20",
      "PARK, 0, 0",
      "OTHER, 0, 0",
    }
  )
  void eachCityHasItsOwnPrices(PlaceCategory category, BigDecimal pesos, BigDecimal dollars) {
    assertThat(City.BUENOS_AIRES.getPrices().of(category), comparesEqualTo(pesos));
    assertThat(City.NEW_YORK.getPrices().of(category), comparesEqualTo(dollars));
  }

  @Test
  void aPlaceWithoutCategoryIsFree() {
    assertThat(City.TOKYO.getPrices().of((PlaceCategory) null), comparesEqualTo(BigDecimal.ZERO));
  }

  @Test
  void onlyRidesCostMoney() {
    CityPrices prices = City.TOKYO.getPrices();

    assertThat(prices.of(TransportMode.BUS), comparesEqualTo(new BigDecimal("210")));
    assertThat(prices.of(TransportMode.CAR), comparesEqualTo(new BigDecimal("900")));
    assertThat(prices.of(TransportMode.WALK), comparesEqualTo(BigDecimal.ZERO));
    assertThat(prices.of(TransportMode.BIKE), comparesEqualTo(BigDecimal.ZERO));
    assertThat(prices.of((TransportMode) null), comparesEqualTo(BigDecimal.ZERO));
  }

  /** La página del plan suma con estas dos tablas: ninguna clave puede faltar ni ir con exponente. */
  @Test
  void theTablesCoverEveryCategoryAndMode() {
    CityPrices prices = City.BUENOS_AIRES.getPrices();

    assertThat(
      prices.byCategory().keySet(),
      contains(Arrays.stream(PlaceCategory.values()).map(Enum::name).toArray(String[]::new))
    );
    assertThat(
      prices.byTransport().keySet(),
      contains(Arrays.stream(TransportMode.values()).map(Enum::name).toArray(String[]::new))
    );
    assertThat(prices.byCategory().get("RESTAURANT").toString(), is("12000"));
  }
}
