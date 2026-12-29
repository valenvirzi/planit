package com.valhalla.domain.plan;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.CityPrices;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Eleccion de las paradas de un plan sorpresa, al crearlo y en "Otra sugerencia".
 *
 * <p>El catalogo no guarda un precio por lugar, asi que el costo se estima por categoria. Esa
 * estimacion decide cuantas paradas entran: hasta tres, variando categorias mientras se pueda.
 */
public final class SurpriseStops {

  public static final int MAX_STOPS = 3;
  /** Los viajes en colectivo que se reservan al elegir la primera parada de cada categoria. */
  private static final BigDecimal RESERVED_RIDES = BigDecimal.valueOf(2L * (MAX_STOPS - 1));

  private SurpriseStops() {}

  /** Los lugares de la ciudad que van con el estilo. */
  public static List<Place> candidates(SurpriseStyle style, City city, List<Place> places) {
    return places
      .stream()
      .filter(place -> place.getCity() == city && style.includes(place.getCategory()))
      .toList();
  }

  /**
   * Elige hasta tres lugares al azar. Con al menos un candidato que entre en el presupuesto
   * devuelve alguno; si no entra ninguno, la lista vuelve vacia.
   *
   * @param budget tope por persona, o {@code null} si el plan no tiene
   * @param prices los precios de la ciudad del plan
   */
  public static List<Place> pick(List<Place> candidates, BigDecimal budget, CityPrices prices) {
    List<Place> shuffled = new ArrayList<>(candidates);
    Collections.shuffle(shuffled);
    List<Place> selected = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    for (List<Place> sameCategory : byCategory(shuffled)) {
      Place picked = selected.size() < MAX_STOPS
        ? pickAffordable(sameCategory, total, budget, prices)
        : null;
      if (picked != null) {
        selected.add(picked);
        total = costWith(picked, total, prices);
      }
    }
    for (Place place : shuffled) {
      BigDecimal next = costWith(place, total, prices);
      if (selected.size() < MAX_STOPS && !selected.contains(place) && fits(next, budget)) {
        selected.add(place);
        total = next;
      }
    }
    return selected;
  }

  /** Los lugares agrupados por categoria, con los grupos en cualquier orden. */
  private static List<List<Place>> byCategory(List<Place> places) {
    Map<PlaceCategory, List<Place>> groups = new LinkedHashMap<>();
    for (Place place : places) {
      groups.computeIfAbsent(place.getCategory(), category -> new ArrayList<>()).add(place);
    }
    List<List<Place>> shuffled = new ArrayList<>(groups.values());
    Collections.shuffle(shuffled);
    return shuffled;
  }

  /** El primero que deja margen para los traslados o, si ninguno lo deja, el mas barato que entra. */
  private static Place pickAffordable(
    List<Place> pool,
    BigDecimal total,
    BigDecimal budget,
    CityPrices prices
  ) {
    BigDecimal reserve = prices.of(TransportMode.BUS).multiply(RESERVED_RIDES);
    return pool
      .stream()
      .filter(place -> fits(costWith(place, total, prices).add(reserve), budget))
      .findFirst()
      .or(() ->
        pool
          .stream()
          .filter(place -> fits(costWith(place, total, prices), budget))
          .min(Comparator.comparing(place -> prices.of(place.getCategory())))
      )
      .orElse(null);
  }

  private static BigDecimal costWith(Place place, BigDecimal total, CityPrices prices) {
    return total.add(prices.of(place.getCategory()));
  }

  private static boolean fits(BigDecimal cost, BigDecimal budget) {
    return budget == null || cost.compareTo(budget) <= 0;
  }
}
