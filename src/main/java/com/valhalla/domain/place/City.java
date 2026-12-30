package com.valhalla.domain.place;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.zone.ZoneRules;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Las ciudades donde se usa PlanIt. De la ciudad salen el día de hoy, la moneda, los precios
 * estimados y la zona del mapa.
 */
public enum City {
  BUENOS_AIRES(
    "America/Argentina/Buenos_Aires",
    new CityPrices("ARS", 12_000, 750, 2_000),
    new GeoPoint(-34.6037, -58.3816),
    new BoundingBox(-34.7058, -58.5315, -34.5266, -58.3351)
  ),
  NEW_YORK(
    "America/New_York",
    CityPrices.inDollars(35, 3, 15),
    new GeoPoint(40.7306, -73.9866),
    new BoundingBox(40.57, -74.05, 40.88, -73.8)
  ),
  LOS_ANGELES(
    "America/Los_Angeles",
    CityPrices.inDollars(30, 2, 12),
    new GeoPoint(34.0522, -118.2437),
    new BoundingBox(33.7, -118.67, 34.34, -118.15)
  ),
  CHICAGO(
    "America/Chicago",
    CityPrices.inDollars(30, 3, 12),
    new GeoPoint(41.8781, -87.6298),
    new BoundingBox(41.64, -87.95, 42.03, -87.52)
  ),
  MIAMI(
    "America/New_York",
    CityPrices.inDollars(30, 2, 12),
    new GeoPoint(25.7743, -80.1937),
    new BoundingBox(25.68, -80.33, 25.88, -80.11)
  ),
  MEXICO_CITY(
    "America/Mexico_City",
    new CityPrices("MXN", 300, 6, 70),
    new GeoPoint(19.427, -99.1677),
    new BoundingBox(19.26, -99.3, 19.55, -99.04)
  ),
  SAO_PAULO(
    "America/Sao_Paulo",
    new CityPrices("BRL", 80, 5, 15),
    new GeoPoint(-23.5614, -46.6559),
    new BoundingBox(-23.7, -46.78, -23.45, -46.5)
  ),
  LONDON(
    "Europe/London",
    new CityPrices("GBP", 25, 2, 10),
    new GeoPoint(51.5074, -0.1278),
    new BoundingBox(51.42, -0.25, 51.58, 0.03)
  ),
  PARIS(
    "Europe/Paris",
    new CityPrices("EUR", 25, 2, 10),
    new GeoPoint(48.8566, 2.3522),
    new BoundingBox(48.815, 2.25, 48.902, 2.42)
  ),
  MADRID(
    "Europe/Madrid",
    new CityPrices("EUR", 20, 2, 7),
    new GeoPoint(40.4168, -3.7038),
    new BoundingBox(40.36, -3.76, 40.48, -3.62)
  ),
  ROME(
    "Europe/Rome",
    new CityPrices("EUR", 22, 2, 8),
    new GeoPoint(41.8986, 12.4769),
    new BoundingBox(41.84, 12.42, 41.95, 12.55)
  ),
  ISTANBUL(
    "Europe/Istanbul",
    new CityPrices("TRY", 700, 35, 150),
    new GeoPoint(41.0151, 28.9795),
    new BoundingBox(40.95, 28.88, 41.1, 29.1)
  ),
  TOKYO(
    "Asia/Tokyo",
    new CityPrices("JPY", 2_000, 210, 900),
    new GeoPoint(35.6762, 139.6503),
    new BoundingBox(35.58, 139.58, 35.78, 139.84)
  ),
  BANGKOK(
    "Asia/Bangkok",
    new CityPrices("THB", 300, 20, 80),
    new GeoPoint(13.7563, 100.5018),
    new BoundingBox(13.66, 100.44, 13.86, 100.62)
  ),
  SYDNEY(
    "Australia/Sydney",
    new CityPrices("AUD", 35, 4, 12),
    new GeoPoint(-33.8688, 151.2093),
    new BoundingBox(-33.94, 151.14, -33.8, 151.29)
  );

  /** La ciudad de lo que se cargó cuando PlanIt era solo de Buenos Aires. */
  public static final City ORIGINAL = BUENOS_AIRES;

  /** {@link #ORIGINAL} como valor por defecto de una columna. */
  public static final String ORIGINAL_COLUMN_DEFAULT = "'BUENOS_AIRES'";

  private static final Map<String, City> BY_TIME_ZONE = byTimeZone();

  private final ZoneId zone;
  // transient: un enum se serializa por su nombre, nunca con sus campos.
  private final transient CityPrices prices;
  private final transient GeoPoint center;
  private final transient BoundingBox area;

  City(String zone, CityPrices prices, GeoPoint center, BoundingBox area) {
    this.zone = ZoneId.of(zone);
    this.prices = prices;
    this.center = center;
    this.area = area;
  }

  /** La ciudad que se llama así en una dirección ("new-york"); vacío si no es una de las nuestras. */
  public static Optional<City> ofSlug(String slug) {
    return Arrays.stream(values()).filter(city -> city.getSlug().equals(slug)).findFirst();
  }

  /** La ciudad en cuya zona del mapa cae el punto; vacío si está fuera de todas. */
  public static Optional<City> at(double latitude, double longitude) {
    return Arrays
      .stream(values())
      .filter(city -> city.area.contains(latitude, longitude))
      .findFirst();
  }

  /** Las ciudades por zona horaria, para adivinar en cuál está alguien. */
  public static Map<String, City> perTimeZone() {
    return BY_TIME_ZONE;
  }

  /**
   * Cada zona con su ciudad; si dos la comparten, la primera de la lista. Se comparan las reglas y
   * no los nombres: una misma zona tiene varios, y Chrome dice "America/Buenos_Aires".
   */
  private static Map<String, City> byTimeZone() {
    Map<String, City> cities = new TreeMap<>();
    for (String id : ZoneId.getAvailableZoneIds()) {
      ZoneRules rules = ZoneId.of(id).getRules();
      Arrays
        .stream(values())
        .filter(city -> city.zone.getRules().equals(rules))
        .findFirst()
        .ifPresent(city -> cities.put(id, city));
    }
    return Collections.unmodifiableMap(cities);
  }

  /** El nombre de la ciudad en una dirección: "new-york". */
  public String getSlug() {
    return name().toLowerCase(Locale.ROOT).replace('_', '-');
  }

  /**
   * El día de hoy en la ciudad. La JVM corre en UTC, que a las nueve de la noche de Buenos Aires ya
   * está en mañana: con ese día, el plan de esta noche figuraría como pasado.
   */
  public LocalDate today(Clock clock) {
    return dayOf(clock.instant());
  }

  /** El día en que cae un instante en la ciudad. */
  public LocalDate dayOf(Instant instant) {
    return LocalDate.ofInstant(instant, zone);
  }

  public ZoneId getZone() {
    return zone;
  }

  public CityPrices getPrices() {
    return prices;
  }

  /** El código ISO de la moneda: "$" solo no distingue pesos de dólares. */
  public String getCurrency() {
    return prices.currency();
  }

  public GeoPoint getCenter() {
    return center;
  }

  public BoundingBox getArea() {
    return area;
  }
}
