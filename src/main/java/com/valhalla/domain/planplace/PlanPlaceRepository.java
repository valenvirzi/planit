package com.valhalla.domain.planplace;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PlanPlaceRepository {
  PlanPlace save(PlanPlace entry);
  List<PlanPlace> findByPlanId(UUID planId);
  Optional<PlanPlace> findById(UUID id);
  boolean existsByPlanIdAndPlaceId(UUID planId, UUID placeId);
  boolean existsByPlaceId(UUID placeId);

  /** En cuántos planes está cada uno de esos lugares; el que no está en ninguno no aparece. */
  Map<UUID, Long> countPlansByPlaceId(Collection<UUID> placeIds);

  void deleteById(UUID id);
}
