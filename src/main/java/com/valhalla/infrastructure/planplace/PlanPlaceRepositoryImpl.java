package com.valhalla.infrastructure.planplace;

import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.planplace.PlanPlaceRepository;
import com.valhalla.infrastructure.planplace.JpaPlanPlaceRepository.PlaceUsage;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

@Repository
public class PlanPlaceRepositoryImpl implements PlanPlaceRepository {

  private final JpaPlanPlaceRepository jpa;

  public PlanPlaceRepositoryImpl(JpaPlanPlaceRepository jpa) {
    this.jpa = jpa;
  }

  @Override
  public PlanPlace save(PlanPlace entry) {
    return jpa.save(entry);
  }

  @Override
  public List<PlanPlace> findByPlanId(UUID id) {
    return jpa.findByPlanIdOrderBySortOrder(id);
  }

  @Override
  public Optional<PlanPlace> findById(UUID id) {
    return jpa.findById(id);
  }

  @Override
  public boolean existsByPlanIdAndPlaceId(UUID planId, UUID placeId) {
    return jpa.existsByPlanIdAndPlaceId(planId, placeId);
  }

  @Override
  public boolean existsByPlaceId(UUID placeId) {
    return jpa.existsByPlaceId(placeId);
  }

  @Override
  public Map<UUID, Long> countPlansByPlaceId(Collection<UUID> placeIds) {
    return jpa
      .countPlansByPlaceId(placeIds)
      .stream()
      .collect(Collectors.toMap(PlaceUsage::getPlaceId, PlaceUsage::getPlans));
  }

  @Override
  public void deleteById(UUID id) {
    jpa.deleteById(id);
  }
}
