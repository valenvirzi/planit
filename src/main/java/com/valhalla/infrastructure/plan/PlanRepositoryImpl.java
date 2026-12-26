package com.valhalla.infrastructure.plan;

import com.valhalla.domain.paging.ResultPage;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanParticipantCount;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.infrastructure.paging.ResultPages;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

@Repository
public class PlanRepositoryImpl implements PlanRepository {

  private final JpaPlanRepository jpaPlanRepository;

  @Autowired
  public PlanRepositoryImpl(JpaPlanRepository jpaPlanRepository) {
    this.jpaPlanRepository = jpaPlanRepository;
  }

  @Override
  public List<Plan> findAll() {
    return jpaPlanRepository.findAll();
  }

  @Override
  public ResultPage<Plan> search(
    String normalizedText,
    Boolean isPublic,
    Boolean active,
    int page,
    int size
  ) {
    return ResultPages.load(
      page,
      size,
      jpaPlanRepository.count(),
      request -> jpaPlanRepository.search(normalizedText, isPublic, active, request)
    );
  }

  @Override
  public Optional<Plan> findById(UUID id) {
    return jpaPlanRepository.findById(id);
  }

  @Override
  public void lockById(UUID id) {
    jpaPlanRepository.findForUpdate(id);
  }

  @Override
  public List<Plan> findByAdministratorId(UUID administratorId) {
    return jpaPlanRepository.findByAdministratorId(administratorId);
  }

  @Override
  public List<Plan> findByBannedUsersEmail(String email) {
    return jpaPlanRepository.findByBannedUsersEmail(email);
  }

  @Override
  public Optional<Plan> findByShortCode(String shortCode) {
    return jpaPlanRepository.findByShortCode(shortCode);
  }

  @Override
  public Optional<Plan> findByDraftId(UUID draftId, String administratorEmail) {
    return jpaPlanRepository.findByDraftIdAndAdministratorEmail(draftId, administratorEmail);
  }

  @Override
  public List<Plan> findByIsPublicTrue() {
    return jpaPlanRepository.findByIsPublicTrue();
  }

  @Override
  public List<Plan> findByIsPublicTrueAndAdministratorIdIn(Collection<UUID> administratorIds) {
    return jpaPlanRepository.findByIsPublicTrueAndAdministratorIdIn(administratorIds);
  }

  @Override
  public List<Plan> findByIsPublicTrueAndPlaceId(UUID placeId) {
    return jpaPlanRepository.findByIsPublicTrueAndPlaceId(placeId);
  }

  @Override
  public List<Plan> findByParticipantsEmail(String email) {
    return jpaPlanRepository.findByParticipantsEmail(email);
  }

  @Override
  public boolean existsByShortCode(String shortCode) {
    return jpaPlanRepository.existsByShortCode(shortCode);
  }

  @Override
  public List<Plan> findByInvitationsRecipientEmail(String email) {
    return jpaPlanRepository.findByInvitationsRecipientEmail(email);
  }

  @Override
  public List<Plan> findByJoinRequestsRequesterEmail(String email) {
    return jpaPlanRepository.findByJoinRequestsRequesterEmail(email);
  }

  @Override
  public Plan save(Plan plan) {
    return jpaPlanRepository.save(plan);
  }

  @Override
  public void deleteById(UUID id) {
    jpaPlanRepository.deleteById(id);
  }

  @Override
  public List<PlanParticipantCount> countParticipantsByPlanIds(Collection<UUID> planIds) {
    return jpaPlanRepository.countParticipantsByPlanIds(planIds);
  }

  @Override
  public List<UUID> findIdsByPopularity(Collection<UUID> planIds) {
    return planIds == null || planIds.isEmpty()
      ? List.of()
      : jpaPlanRepository.findIdsByPopularity(planIds);
  }
}
