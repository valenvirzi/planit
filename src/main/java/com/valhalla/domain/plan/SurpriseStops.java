package com.valhalla.domain.plan;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceCostEstimator;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * [SURPRISE] Eleccion de las paradas de un plan sorpresa, al crearlo y en "Otra sugerencia".
 *
 * <p>El catalogo no guarda un precio por lugar, asi que el costo se estima por categoria. Esa
 * estimacion decide cuantas paradas entran: hasta tres, variando categorias mientras se pueda.
 */
public final class SurpriseStops {

  public static final int MAX_STOPS = 3;
  /** Lo que se reserva para los traslados al elegir la primera parada de cada categoria. */
  private static final BigDecimal TRAVEL_RESERVE = BigDecimal.valueOf(1500L * (MAX_STOPS - 1));

  private SurpriseStops() {}

  /** Los lugares del catalogo que van con el estilo. */
  public static List<Place> candidates(SurpriseStyle style, List<Place> places) {
    return places.stream().filter(place -> style.includes(place.getCategory())).toList();
  }

  /**
   * Elige hasta tres lugares al azar. Con al menos un candidato que entre en el presupuesto
   * devuelve alguno; si no entra ninguno, la lista vuelve vacia.
   *
   * @param budget tope por persona, o {@code null} si el plan no tiene
   */
  public static List<Place> pick(List<Place> candidates, BigDecimal budget) {
    List<Place> shuffled = new ArrayList<>(candidates);
    Collections.shuffle(shuffled);
    List<Place> selected = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    for (List<Place> sameCategory : byCategory(shuffled)) {
      Place picked = selected.size() < MAX_STOPS
        ? pickAffordable(sameCategory, total, budget)
        : null;
      if (picked != null) {
        selected.add(picked);
        total = total.add(PlaceCostEstimator.estimate(picked));
      }
    }
    for (Place place : shuffled) {
      BigDecimal next = total.add(PlaceCostEstimator.estimate(place));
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
  private static Place pickAffordable(List<Place> pool, BigDecimal total, BigDecimal budget) {
    return pool
      .stream()
      .filter(place -> fits(costWith(place, total).add(TRAVEL_RESERVE), budget))
      .findFirst()
      .or(() ->
        pool
          .stream()
          .filter(place -> fits(costWith(place, total), budget))
          .min(Comparator.comparing(PlaceCostEstimator::estimate))
      )
      .orElse(null);
  }

  private static BigDecimal costWith(Place place, BigDecimal total) {
    return total.add(PlaceCostEstimator.estimate(place));
  }

  private static boolean fits(BigDecimal cost, BigDecimal budget) {
    return budget == null || cost.compareTo(budget) <= 0;
  }
}
