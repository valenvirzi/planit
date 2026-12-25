package com.valhalla.domain.planplace;

import java.util.List;
import java.util.UUID;

public interface PlanPlaceService {
  PlanPlace addPlaceToPlan(UUID planId, UUID placeId, String ownerEmail);
  List<PlanPlace> getItinerary(UUID planId, String ownerEmail);
  PlanPlace updatePlanPlace(UUID planId, UUID id, PlanPlaceUpdate changes, String ownerEmail);

  /**
   * Vuelve a poner una parada quitada: {@code position} (desde 0) es su lugar en el recorrido y
   * {@code visit}, lo que tenia cargado.
   */
  PlanPlace restorePlace(
    UUID planId,
    UUID placeId,
    int position,
    PlanPlaceUpdate visit,
    String ownerEmail
  );

  void removePlaceFromPlan(UUID planId, UUID id, String ownerEmail);
  void reorderPlaces(UUID planId, List<UUID> entryIds, String ownerEmail);
  boolean isPlaceInPlan(UUID planId, UUID placeId);
}
