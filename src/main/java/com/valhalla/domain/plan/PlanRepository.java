package com.valhalla.domain.plan;

import com.valhalla.domain.paging.ResultPage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlanRepository {
  List<Plan> findAll();
  /**
   * [PABM] Una página de planes por nombre o por dueño, ordenados por nombre. El texto llega
   * normalizado y escapado; {@code isPublic} y {@code active} nulos no filtran.
   */
  ResultPage<Plan> search(
    String normalizedText,
    Boolean isPublic,
    Boolean active,
    int page,
    int size
  );
  Optional<Plan> findById(UUID id);
  /** Reserva el plan hasta que termine la transaccion: otro pedido igual espera su turno. */
  void lockById(UUID id);
  List<Plan> findByIsPublicTrue();
  /** [FOLLOW] Planes publicos de un conjunto de autores: el scope Siguiendo en una sola query. */
  List<Plan> findByIsPublicTrueAndAdministratorIdIn(Collection<UUID> administratorIds);
  /**
   * [PSHARE] Los planes PUBLICOS que incluyen un lugar (join por plan_places), para la ficha
   * /places/{id}. Explicita como findByIsPublicTrue: el atributo isPublic resuelve ambiguo en
   * derived queries. Orden por nombre para que la ficha muestre la lista estable.
   */
  List<Plan> findByIsPublicTrueAndPlaceId(UUID placeId);
  List<Plan> findByAdministratorId(UUID administratorId);
  List<Plan> findByParticipantsEmail(String email);
  List<Plan> findByBannedUsersEmail(String email);
  List<Plan> findByInvitationsRecipientEmail(String email);
  List<Plan> findByJoinRequestsRequesterEmail(String email);
  Optional<Plan> findByShortCode(String shortCode);
  Optional<Plan> findByDraftId(UUID draftId, String administratorEmail);
  boolean existsByShortCode(String shortCode);
  Plan save(Plan plan);
  void deleteById(UUID id);
  List<PlanParticipantCount> countParticipantsByPlanIds(Collection<UUID> planIds);
  /** IDs ordenados por popularidad en la base, sin materializar agregados en la aplicacion. */
  List<UUID> findIdsByPopularity(Collection<UUID> planIds);
}
