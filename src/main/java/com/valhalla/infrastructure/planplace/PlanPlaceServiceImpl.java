package com.valhalla.infrastructure.planplace;

import com.valhalla.domain.exception.ItineraryChangedException;
import com.valhalla.domain.exception.PlanBannedException;
import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.exception.VisitDurationOutOfRangeException;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanScheduleCalculator;
import com.valhalla.domain.plan.PlanScheduler;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.planplace.PlanPlaceRepository;
import com.valhalla.domain.planplace.PlanPlaceService;
import com.valhalla.domain.planplace.PlanPlaceUpdate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// The proposal places this Spring service in domain; existing services and component scanning use infrastructure.
@Service
@Transactional
public class PlanPlaceServiceImpl implements PlanPlaceService {

  private final PlanPlaceRepository repository;
  private final PlanService planService;
  private final PlaceRepository places;

  public PlanPlaceServiceImpl(
    PlanPlaceRepository repository,
    PlanService planService,
    PlaceRepository places
  ) {
    this.repository = repository;
    this.planService = planService;
    this.places = places;
  }

  @Override
  public PlanPlace addPlaceToPlan(UUID planId, UUID placeId, String ownerEmail) {
    Plan plan = planService.getEditablePlan(planId, ownerEmail);
    PlanPlace entry = new PlanPlace();
    plan.addPlanPlace(entry);
    entry.setPlace(places.findById(placeId).orElseThrow(PlanNotFoundException::new));
    entry.setSortOrder(
      repository.findByPlanId(planId).stream().mapToInt(PlanPlace::getSortOrder).max().orElse(0) + 1
    );
    // [SCH] La parada nueva entra en el orden del itinerario y el horario se recalcula entero: su
    // traslado depende de la parada anterior y la cadena de las siguientes arranca desde ella.
    PlanScheduler.apply(plan);
    return repository.save(entry);
  }

  @Transactional(readOnly = true)
  @Override
  public List<PlanPlace> getItinerary(UUID planId, String ownerEmail) {
    Plan plan = planService.getSharedPlan(planId, ownerEmail);
    if (plan.isBanned(ownerEmail)) {
      throw new PlanBannedException();
    }
    if (!plan.getIsPublic()) {
      if (ownerEmail == null) {
        throw new PlanNotFoundException();
      }
      if (!plan.isParticipant(ownerEmail)) {
        planService.getEditablePlan(planId, ownerEmail);
      }
    }
    List<PlanPlace> itinerary = repository.findByPlanId(planId);
    itinerary.forEach(entry -> entry.getPlace().getName());
    // Las notas dependen de quien mira: el controller lo pregunta con la sesion ya cerrada.
    Hibernate.initialize(plan.getParticipants());
    return itinerary;
  }

  @Override
  public PlanPlace updatePlanPlace(
    UUID planId,
    UUID id,
    PlanPlaceUpdate changes,
    String ownerEmail
  ) {
    PlanPlace entry = ownedEntry(planId, id, ownerEmail);
    requireValidDuration(changes.durationMinutes(), entry.getDurationMinutes());
    applyChanges(entry, changes);
    // [SCH] La parada editada puede correr a las siguientes: se deriva el plan completo, no la fila.
    PlanScheduler.apply(entry.getPlan());
    entry.getPlace().getName();
    return repository.save(entry);
  }

  private static void applyChanges(PlanPlace entry, PlanPlaceUpdate changes) {
    entry.setDurationMinutes(changes.durationMinutes());
    entry.setTransportModeToNext(changes.transportModeToNext());
    // [SCH] Nulo no es "dejar como esta": es volver al calculo por distancia y modo.
    entry.setTravelMinutesToNext(changes.travelMinutesToNext());
    entry.setVisitDate(changes.visitDate());
    entry.setVisitTime(changes.visitTime());
    // [SCH] Una fecha u hora enviada es un pin aunque llegue una sola de las dos: el usuario eligio
    // ese dato y la derivacion tiene que arrancar de ahi en vez de pisarlo.
    entry.setTimePinned(changes.visitDate() != null || changes.visitTime() != null);
    if (changes.description() != null) {
      entry.setDescription(changes.description().isBlank() ? null : changes.description());
    }
  }

  @Override
  public PlanPlace restorePlace(
    UUID planId,
    UUID placeId,
    int position,
    PlanPlaceUpdate visit,
    String ownerEmail
  ) {
    Plan plan = planService.getEditablePlan(planId, ownerEmail);
    requireValidDuration(visit.durationMinutes(), null);
    PlanPlace entry = new PlanPlace();
    entry.setPlan(plan);
    entry.setPlace(places.findById(placeId).orElseThrow(PlanNotFoundException::new));
    applyChanges(entry, visit);
    // El recorrido pudo cambiar desde que se quito: la posicion se ajusta a lo que hay ahora.
    List<PlanPlace> stops = plan.getPlanPlaces();
    stops.sort(Comparator.comparing(PlanPlace::getSortOrder));
    stops.add(Math.max(0, Math.min(position, stops.size())), entry);
    for (int index = 0; index < stops.size(); index++) {
      stops.get(index).setSortOrder(index + 1);
    }
    PlanScheduler.apply(plan);
    return repository.save(entry);
  }

  @Override
  public void removePlaceFromPlan(UUID planId, UUID id, String ownerEmail) {
    PlanPlace entry = ownedEntry(planId, id, ownerEmail);
    Plan plan = entry.getPlan();
    plan.getPlanPlaces().remove(entry);
    // [SCH] Sacar una parada corre las siguientes: el hueco que deja su visita y su traslado se
    // cierra en la misma pasada, antes de que la fila desaparezca.
    PlanScheduler.apply(plan);
    repository.deleteById(id);
  }

  @Override
  public void reorderPlaces(UUID planId, List<UUID> entryIds, String ownerEmail) {
    Plan plan = planService.getEditablePlan(planId, ownerEmail);
    List<PlanPlace> entries = repository.findByPlanId(planId);
    requireCurrentStops(entryIds, entries);
    reorder(entries, entryIds);
    // [SCH] El planificador recorre la coleccion del plan, que conserva el orden con el que se
    // cargo: hay que reordenarla en memoria antes de derivar, o el horario nuevo seguiria al viejo.
    plan.getPlanPlaces().sort(Comparator.comparing(PlanPlace::getSortOrder));
    // [SCH] Con el recalculo automatico apagado el usuario conserva las horas que fijo: el nuevo
    // orden mueve la posicion de las paradas, no su horario.
    if (plan.getSettings().getAutoSchedule()) {
      PlanScheduler.apply(plan);
    }
  }

  /**
   * [SCH] El PUT manda la fila entera: una duracion guardada antes de que existieran los limites
   * viaja repetida al editar otro campo, y ese guardado no se puede rechazar por ella.
   */
  private static void requireValidDuration(Integer minutes, Integer stored) {
    if (minutes == null || Objects.equals(minutes, stored)) {
      return;
    }
    if (
      minutes < PlanScheduleCalculator.MIN_VISIT_MINUTES ||
      minutes > PlanScheduleCalculator.MAX_VISIT_MINUTES
    ) {
      throw new VisitDurationOutOfRangeException();
    }
  }

  /** Una lista con ids repetidos o vacios esta mal armada; una con otras paradas quedo vieja. */
  private static void requireCurrentStops(List<UUID> entryIds, List<PlanPlace> entries) {
    java.util.Set<UUID> sent = entryIds == null
      ? java.util.Set.of()
      : new java.util.HashSet<>(entryIds);
    if (entryIds == null || sent.size() != entryIds.size() || sent.contains(null)) {
      throw new IllegalArgumentException("Provide each itinerary entry exactly once");
    }
    java.util.Set<UUID> actual = new java.util.HashSet<>();
    for (PlanPlace entry : entries) {
      actual.add(entry.getId());
    }
    if (!sent.equals(actual)) {
      throw new ItineraryChangedException();
    }
  }

  private void reorder(List<PlanPlace> entries, List<UUID> entryIds) {
    for (int i = 0; i < entryIds.size(); i++) {
      UUID id = entryIds.get(i);
      for (PlanPlace entry : entries) {
        if (entry.getId().equals(id)) {
          entry.setSortOrder(i + 1);
          repository.save(entry);
          break;
        }
      }
    }
  }

  @Transactional(readOnly = true)
  @Override
  public boolean isPlaceInPlan(UUID planId, UUID placeId) {
    return repository.existsByPlanIdAndPlaceId(planId, placeId);
  }

  private PlanPlace ownedEntry(UUID planId, UUID id, String ownerEmail) {
    planService.getEditablePlan(planId, ownerEmail);
    PlanPlace entry = repository.findById(id).orElseThrow(ItineraryChangedException::new);
    if (!planId.equals(entry.getPlan().getId())) {
      throw new ItineraryChangedException();
    }
    return entry;
  }
}
