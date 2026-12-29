package com.valhalla.presentation.plan;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanBudget;
import com.valhalla.domain.plan.SurpriseStops;
import com.valhalla.domain.plan.SurpriseStyle;
import com.valhalla.domain.plan.TransportMode;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.language.Texts;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Arma el plan privado del botón "Sorprendeme" con lugares reales del catálogo. */
final class SurprisePlanFactory {

  private static final LocalTime DAY_END = LocalTime.of(23, 0);

  private static final Map<SurpriseStyle, String> TITLE_KEYS = Map.of(
    SurpriseStyle.GASTRONOMIA,
    "surprise.plan-title.gastronomia",
    SurpriseStyle.CULTURA,
    "surprise.plan-title.cultura",
    SurpriseStyle.AIRE_LIBRE,
    "surprise.plan-title.aire-libre",
    SurpriseStyle.MIXTO,
    "surprise.plan-title.mixto"
  );

  private static final Map<SurpriseStyle, LocalTime> START_TIMES = Map.of(
    SurpriseStyle.GASTRONOMIA,
    LocalTime.of(19, 0),
    SurpriseStyle.CULTURA,
    LocalTime.of(10, 0),
    SurpriseStyle.AIRE_LIBRE,
    LocalTime.of(10, 0),
    SurpriseStyle.MIXTO,
    LocalTime.of(11, 0)
  );

  private SurprisePlanFactory() {}

  /**
   * Construye el borrador del plan. No persiste nada: el controlador lo entrega a {@code
   * PlanService}, que resuelve los lugares y deriva el horario.
   *
   * @param form respuestas del formulario
   * @param city ciudad del plan, de donde salen los lugares y los precios
   * @param places catálogo completo de lugares
   * @return plan privado con las paradas elegidas
   * @throws IllegalArgumentException si no hay lugares o el presupuesto no alcanza para el mínimo
   */
  static Plan build(SurpriseRequest form, City city, List<Place> places) {
    SurpriseStyle style = SurpriseStyle.of(form.getStyle());
    List<Place> candidates = SurpriseStops.candidates(style, city, places);
    if (candidates.isEmpty()) {
      throw new IllegalArgumentException(Texts.get("surprise.error.no-places"));
    }
    BigDecimal minimum = candidates
      .stream()
      .map(place -> city.getPrices().of(place.getCategory()))
      .min(Comparator.naturalOrder())
      .orElse(BigDecimal.ZERO);
    BigDecimal budget = form.getBudget();
    if (budget.compareTo(minimum) < 0) {
      throw new IllegalArgumentException(
        Texts.get(
          "surprise.error.budget-too-low",
          formatAmount(city, budget),
          style.getLabel(),
          formatAmount(city, minimum)
        )
      );
    }

    Plan plan = new Plan();
    plan.setCity(city);
    plan.setName(Texts.get(TITLE_KEYS.get(style)));
    plan.setDescription(style.getDescription());
    plan.setEventDate(form.getDate());
    plan.setEventTime(START_TIMES.get(style));
    plan.setDayEndTime(DAY_END);
    plan.setTransportMode(TransportMode.WALK);
    plan.setIsPublic(false);
    plan.setBudget(new PlanBudget(budget, budget, null, form.getPeople()));
    plan.setSurpriseStyle(style);
    int order = 1;
    for (Place place : SurpriseStops.pick(candidates, budget, city.getPrices())) {
      PlanPlace stop = new PlanPlace();
      stop.setPlace(place);
      stop.setSortOrder(order);
      order++;
      plan.addPlanPlace(stop);
    }
    return plan;
  }

  private static String formatAmount(City city, BigDecimal amount) {
    return city.getCurrency() + " " + amount.stripTrailingZeros().toPlainString();
  }
}
