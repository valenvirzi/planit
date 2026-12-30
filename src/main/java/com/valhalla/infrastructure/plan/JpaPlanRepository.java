package com.valhalla.infrastructure.plan;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanParticipantCount;
import com.valhalla.infrastructure.paging.Folded;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaPlanRepository extends JpaRepository<Plan, UUID> {
  String WITH_ITINERARY =
    "left join fetch plan.administrator administrator " +
    "left join fetch plan.planPlaces stop left join fetch stop.place ";

  /**
   * Mis planes y el calendario miran las fechas de las paradas de todos los planes de la persona:
   * el itinerario y el dueño vienen en la misma consulta, y no en varias por plan.
   */
  @Query(
    "select distinct plan from Plan plan " +
    WITH_ITINERARY +
    "where administrator.id = :administratorId"
  )
  List<Plan> findByAdministratorId(@Param("administratorId") UUID administratorId);

  /** Trae el itinerario por el mismo motivo que {@link #findByAdministratorId}. */
  @Query(
    "select distinct plan from Plan plan join plan.planManager.participants participant " +
    WITH_ITINERARY +
    "where participant.email = :email"
  )
  List<Plan> findByParticipantsEmail(@Param("email") String email);

  @Query(
    "select distinct plan from Plan plan join plan.planManager.invitations invitation where invitation.recipient.email = :email"
  )
  List<Plan> findByInvitationsRecipientEmail(@Param("email") String email);

  @Query(
    "select distinct plan from Plan plan join plan.planManager.joinRequests request where request.requester.email = ?1"
  )
  List<Plan> findByJoinRequestsRequesterEmail(String email);

  @Query(
    "select distinct plan from Plan plan join plan.planManager.bannedUsers bannedUser where bannedUser.email = :email"
  )
  List<Plan> findByBannedUsersEmail(@Param("email") String email);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select plan from Plan plan where plan.id = :id")
  Optional<Plan> findForUpdate(@Param("id") UUID id);

  Optional<Plan> findByShortCode(String shortCode);
  Optional<Plan> findByDraftIdAndAdministratorEmail(UUID draftId, String administratorEmail);
  boolean existsByShortCode(String shortCode);

  /**
   * El listado publico. Sin ORDER BY a proposito: todavia no hay criterio de relevancia. La query
   * es explicita en vez de derived porque el atributo se llama
   * {@code isPublic} y la resolucion derived-query de ese prefijo es ambigua.
   */
  @Query("select p from Plan p where p.isPublic = true")
  List<Plan> findByIsPublicTrue();

  /**
   * Planes publicos de un conjunto de autores, en una sola consulta. Sin
   * ORDER BY a proposito: el orden y los filtros siguen siendo de {@code PlanDiscovery}. La query
   * es explicita por el mismo motivo que {@link #findByIsPublicTrue()}: el atributo se llama
   * {@code isPublic} y la resolucion derived de ese prefijo es ambigua.
   */
  @Query(
    "select plan from Plan plan where plan.isPublic = true and plan.administrator.id in :administratorIds"
  )
  List<Plan> findByIsPublicTrueAndAdministratorIdIn(
    @Param("administratorIds") Collection<UUID> administratorIds
  );

  /**
   * Los planes publicos que incluyen un lugar, para la ficha /places/{id}. El join es
   * por la tabla puente plan_places; explicita como {@link #findByIsPublicTrue()} porque el
   * atributo isPublic resuelve ambiguo en derived queries. Orden por nombre: la ficha muestra la
   * lista en un orden estable.
   */
  @Query(
    "select distinct plan from Plan plan join plan.planPlaces entry " +
    "where entry.place.id = :placeId and plan.isPublic = true order by plan.name asc"
  )
  List<Plan> findByIsPublicTrueAndPlaceId(@Param("placeId") UUID placeId);

  /**
   * Participantes por plan, con {@code left join} para que un plan sin participantes
   * aparezca con {@code 0} en vez de ausente. El owner no cuenta: no vive en esta tabla.
   */
  @Query(
    "select new com.valhalla.domain.plan.PlanParticipantCount(plan.id, count(participant)) " +
    "from Plan plan left join plan.planManager.participants participant " +
    "where plan.id in :planIds group by plan.id"
  )
  List<PlanParticipantCount> countParticipantsByPlanIds(@Param("planIds") Collection<UUID> planIds);

  /** El ranking se calcula en SQL y devuelve solo IDs; las cards consultan agregados
   * unicamente para la pagina visible. Las subconsultas replican el score bayesiano de
   * {@code PlanDiscovery.popularityOrder}; el plan de PlanIt lo destaca despues
   * {@code PlanDiscovery.highlightOnePlanIt}. */
  @Query(
    "select plan.id from Plan plan where plan.id in :planIds " +
    "order by case when (select count(rating) from PlanRating rating where rating.plan = plan) > 0 then 0 else 1 end, " +
    "((18.5 + coalesce((select sum(rating.score) from PlanRating rating where rating.plan = plan), 0)) / " +
    "(5.0 + (select count(rating) from PlanRating rating where rating.plan = plan))) desc, " +
    "(select count(participant) from Plan candidate left join candidate.planManager.participants participant " +
    "where candidate = plan) desc, plan.schedule.date asc nulls last, lower(plan.name), plan.id"
  )
  List<UUID> findIdsByPopularity(@Param("planIds") Collection<UUID> planIds);

  /**
   * Listado del panel: por nombre del plan, nombre y apellido del dueño o su correo, sin
   * acentos. {@code isPublic} y {@code active} nulos no filtran. Los {@code coalesce} siguen a los
   * getters de {@code Plan}: una fila vieja sin el dato es privada y está activa.
   */
  @Query(
    "select plan from Plan plan left join plan.administrator owner " +
    "where (:isPublic is null or coalesce(plan.isPublic, false) = :isPublic) " +
    "and (:active is null or coalesce(plan.active, true) = :active) " +
    "and (" +
    Folded.OPEN +
    "plan.name" +
    Folded.CLOSE +
    " like concat('%', :text, '%') escape '!' " +
    "or " +
    Folded.OPEN +
    "coalesce(plan.nameEn, '')" +
    Folded.CLOSE +
    " like concat('%', :text, '%') escape '!' " +
    "or " +
    Folded.OPEN +
    "concat(coalesce(owner.firstName, ''), ' ', coalesce(owner.lastName, ''))" +
    Folded.CLOSE +
    " like concat('%', :text, '%') escape '!' " +
    "or lower(owner.email) like concat('%', :text, '%') escape '!') " +
    "order by " +
    Folded.OPEN +
    "plan.name" +
    Folded.CLOSE +
    ", plan.id"
  )
  Page<Plan> search(
    @Param("text") String normalizedText,
    @Param("isPublic") Boolean isPublic,
    @Param("active") Boolean active,
    Pageable page
  );
}
