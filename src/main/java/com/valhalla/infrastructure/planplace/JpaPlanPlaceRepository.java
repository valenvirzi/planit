package com.valhalla.infrastructure.planplace;

import com.valhalla.domain.planplace.PlanPlace;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaPlanPlaceRepository extends JpaRepository<PlanPlace, UUID> {
  @EntityGraph(attributePaths = { "place" })
  List<PlanPlace> findByPlanIdOrderBySortOrder(UUID planId);

  boolean existsByPlanIdAndPlaceId(UUID planId, UUID placeId);

  boolean existsByPlaceId(UUID placeId);

  /** Un plan que repite el lugar cuenta una vez. */
  @Query(
    "select entry.place.id as placeId, count(distinct entry.plan.id) as plans" +
    " from PlanPlace entry where entry.place.id in :placeIds group by entry.place.id"
  )
  List<PlaceUsage> countPlansByPlaceId(@Param("placeIds") Collection<UUID> placeIds);

  interface PlaceUsage {
    UUID getPlaceId();

    Long getPlans();
  }
}
