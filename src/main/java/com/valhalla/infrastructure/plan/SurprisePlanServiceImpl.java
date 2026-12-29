package com.valhalla.infrastructure.plan;

import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.plan.PlanScheduler;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.plan.SurprisePlanService;
import com.valhalla.domain.plan.SurpriseStops;
import com.valhalla.domain.planplace.PlanPlace;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lives in infrastructure, not domain: the domain package must not depend on the framework. */
@Service
@Transactional
public class SurprisePlanServiceImpl implements SurprisePlanService {

  private final PlanRepository planRepository;
  private final PlanService planService;
  private final PlaceRepository placeRepository;

  public SurprisePlanServiceImpl(
    PlanRepository planRepository,
    PlanService planService,
    PlaceRepository placeRepository
  ) {
    this.planRepository = planRepository;
    this.planService = planService;
    this.placeRepository = placeRepository;
  }

  @Override
  public Suggestion suggestOtherStops(UUID id, boolean discardEdits, String userEmail) {
    // Dos pedidos a la vez van de a uno: el segundo ve las paradas que dejo el primero, en vez de
    // sumar las suyas a las del otro.
    planRepository.lockById(id);
    Plan plan = planService.getEditablePlan(id, userEmail);
    if (!plan.isSurprise()) {
      throw new PlanNotFoundException();
    }
    List<PlanPlace> stops = plan.getPlanPlaces();
    List<Place> others = pickOthers(plan);
    if (others.isEmpty()) {
      return Suggestion.NO_OTHER_PLACES;
    }
    if (!discardEdits && losesWork(stops)) {
      return Suggestion.WOULD_LOSE_EDITS;
    }
    boolean fewer = others.size() < Math.min(stops.size(), SurpriseStops.MAX_STOPS);
    stops.clear();
    for (Place place : others) {
      PlanPlace stop = new PlanPlace();
      stop.setPlace(place);
      stop.setSortOrder(stops.size() + 1);
      plan.addPlanPlace(stop);
    }
    PlanScheduler.apply(plan);
    // Cambiar solo las paradas no reescribe la fila del plan: asi un plan viejo estrena su columna.
    plan.setSurpriseStyle(plan.getSurpriseStyle());
    planRepository.save(plan);
    return fewer ? Suggestion.CHANGED_WITH_FEWER_STOPS : Suggestion.CHANGED;
  }

  /** Una sugerencia nunca trae mas de tres paradas: si hay mas, alguna la agrego una persona. */
  private static boolean losesWork(List<PlanPlace> stops) {
    return (stops.size() > SurpriseStops.MAX_STOPS || stops.stream().anyMatch(PlanPlace::hasEdits));
  }

  private List<Place> pickOthers(Plan plan) {
    Set<UUID> current = plan
      .getPlanPlaces()
      .stream()
      .map(stop -> stop.getPlace().getId())
      .collect(Collectors.toSet());
    List<Place> others = SurpriseStops
      .candidates(plan.getSurpriseStyle(), plan.getCity(), placeRepository.findAll())
      .stream()
      .filter(place -> !current.contains(place.getId()))
      .toList();
    return SurpriseStops.pick(others, plan.getBudget().getMaximum(), plan.getCity().getPrices());
  }
}
