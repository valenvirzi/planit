package com.valhalla.domain.place;

import com.valhalla.domain.plan.TransportMode;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Precios a ojo de una ciudad, por persona y en su moneda. Una comida fija el nivel de la ciudad y
 * las demás categorías son una parte de ella; el transporte va aparte porque no sigue ese nivel.
 *
 * @param currency código ISO de la moneda
 * @param meal una comida en un restaurante
 * @param bus un viaje en transporte público
 * @param car un viaje corto en auto
 */
public record CityPrices(String currency, int meal, int bus, int car) {
  /** Cuánto cuesta cada categoría cuando una comida cuesta {@link #MEAL_SHARE}. */
  private static final Map<PlaceCategory, Integer> SHARES = Map.of(
    PlaceCategory.RESTAURANT,
    12,
    PlaceCategory.BAR,
    8,
    PlaceCategory.CAFE,
    4,
    PlaceCategory.MUSEUM,
    5,
    PlaceCategory.SHOPPING,
    6,
    PlaceCategory.NIGHTLIFE,
    10,
    PlaceCategory.CULTURE,
    4,
    PlaceCategory.SPORT,
    7
  );

  private static final BigDecimal MEAL_SHARE = BigDecimal.valueOf(12);

  /** Dos cifras: es una estimación, y "17,50" promete una exactitud que no tiene. */
  private static final MathContext ROUGH = new MathContext(2, RoundingMode.HALF_UP);

  /** Los precios de una ciudad de Estados Unidos. */
  static CityPrices inDollars(int meal, int bus, int car) {
    return new CityPrices("USD", meal, bus, car);
  }

  /** Parques y monumentos no están en {@link #SHARES}: se visitan gratis. */
  public BigDecimal of(PlaceCategory category) {
    Integer share = category == null ? null : SHARES.get(category);
    if (share == null) {
      return BigDecimal.ZERO;
    }
    return BigDecimal
      .valueOf((long) meal * share)
      .divide(MEAL_SHARE, ROUGH)
      .setScale(0, RoundingMode.HALF_UP);
  }

  /** Un tramo; a pie y en bici es gratis, y sin modo se supone a pie. */
  public BigDecimal of(TransportMode mode) {
    if (mode == TransportMode.BUS) {
      return BigDecimal.valueOf(bus);
    }
    return mode == TransportMode.CAR ? BigDecimal.valueOf(car) : BigDecimal.ZERO;
  }

  public Map<String, BigDecimal> byCategory() {
    Map<String, BigDecimal> prices = new LinkedHashMap<>();
    for (PlaceCategory category : PlaceCategory.values()) {
      prices.put(category.name(), of(category));
    }
    return prices;
  }

  public Map<String, BigDecimal> byTransport() {
    Map<String, BigDecimal> prices = new LinkedHashMap<>();
    for (TransportMode mode : TransportMode.values()) {
      prices.put(mode.name(), of(mode));
    }
    return prices;
  }
}
