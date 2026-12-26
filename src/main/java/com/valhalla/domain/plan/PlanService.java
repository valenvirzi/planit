package com.valhalla.domain.plan;

import com.valhalla.domain.paging.ResultPage;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PlanService {
  void updateBudget(UUID id, PlanBudget budget, String userEmail);

  /**
   * El plan de un link, para quien lo abre. Es la puerta de toda ruta que recibe un id de plan sin
   * saber si quien pregunta participa.
   *
   * @param viewerEmail quien lo pide, o null sin sesion
   * @throws com.valhalla.domain.exception.PlanNotFoundException si no existe, o si esta desactivado
   *     y quien lo pide no es su dueno, un participante ni un admin
   */
  Plan getSharedPlan(UUID id, String viewerEmail);

  /**
   * Pide sumarse a un plan privado.
   *
   * @throws com.valhalla.domain.exception.PlanPastException si el plan ya pasó
   */
  void requestToJoin(UUID id, String userEmail);
  void respondToJoinRequest(UUID id, UUID requestId, String action, String userEmail);
  List<PendingJoinRequest> getPendingJoinRequests(UUID id, String userEmail);
  void updateSettings(
    UUID id,
    PlanPermission handleRequests,
    PlanPermission inviteInternal,
    PlanPermission inviteByEmail,
    String userEmail
  );

  record PendingJoinRequest(UUID id, UUID requesterId, String requesterName) {}

  /** Las solicitudes de esa persona que nadie respondió todavía, la más reciente primero. */
  List<SentJoinRequest> getSentJoinRequests(String userEmail);

  // De un plan privado, solo lo que ya dice su link: el nombre. sentOn es null si no se sabe.
  record SentJoinRequest(UUID planId, String planName, LocalDate sentOn) {}

  Plan createPlan(Plan plan, String ownerEmail);
  /** [APL] El plan que ya salió de un borrador de esa persona, si se había creado. */
  Optional<Plan> getPlanFromDraft(UUID draftId, String ownerEmail);
  List<Plan> getPlansByUserEmail(String ownerEmail);
  List<Plan> getPublicPlans();
  /**
   * [FOLLOW] Planes publicos de los autores indicados: la fuente del scope Siguiendo. Conjunto
   * vacio cuando no se sigue a nadie; el orden y los filtros siguen siendo de {@code PlanDiscovery}.
   */
  List<Plan> getPublicPlansByAdministrators(Collection<UUID> administratorIds);
  /**
   * [PSHARE] Los planes PUBLICOS que incluyen un lugar: los que lista la ficha /places/{id}.
   * Mismo filtro de visibilidad que {@link #getPublicPlans()} (solo publicos y activos).
   */
  List<Plan> getPublicPlansByPlaceId(UUID placeId);
  Plan getOwnedPlan(UUID id, String ownerEmail);
  Plan getEditablePlan(UUID id, String userEmail);
  void changeParticipantRole(UUID id, String participantEmail, String role, String userEmail);
  void banParticipant(UUID id, String participantEmail, String userEmail);
  void unbanParticipant(UUID id, String participantEmail, String userEmail);
  List<BannedParticipant> getBannedParticipants(UUID id, String userEmail);

  record BannedParticipant(String email, String firstName, String lastName) {}

  void removeParticipant(UUID id, String participantEmail, String userEmail);
  void inviteParticipant(UUID id, String participantEmail, String role, String userEmail);
  void inviteParticipant(
    UUID id,
    String participantEmail,
    String role,
    String channel,
    String userEmail
  );
  void acceptInvitationToken(UUID id, String token, String userEmail);
  /** Falla si el link de invitación ya no sirve. Alcanza el token: no pregunta de quién es. */
  void requireInvitationToken(UUID id, String token);
  /** Lo que muestra el link de invitación. Falla si ya no sirve o si es para otra cuenta. */
  PendingInvitation getInvitation(UUID id, String token, String userEmail);
  List<PendingInvitation> getPendingInvitations(String userEmail);
  /** Las invitaciones sin responder del plan, para quien lo edita o puede invitar. */
  List<SentInvitation> getSentInvitations(UUID id, String userEmail);
  /** La cancela quien edita el plan o quien la mandó, mientras siga participando. */
  void cancelInvitation(UUID id, UUID invitationId, String userEmail);
  void respondToInvitation(UUID planId, UUID invitationId, boolean accept, String userEmail);

  record SentInvitation(
    UUID id,
    UUID recipientId,
    String recipientName,
    String role,
    boolean canCancel
  ) {}

  // Para quien la recibe: de quién es la dice el nombre, nunca el correo. inviterId es null si ese
  // perfil no abre.
  record PendingInvitation(
    UUID id,
    UUID planId,
    String planName,
    boolean isPublic,
    String inviterName,
    UUID inviterId,
    String role,
    LocalDate eventDate,
    LocalTime eventTime
  ) {}

  Plan getParticipatingPlan(UUID id, String userEmail);
  Plan getPublicPlan(UUID id);
  List<Plan> getParticipantPlans(String userEmail);
  List<BannedPlan> getBannedPlans(String userEmail);

  record BannedPlan(String name) {}

  void leavePlan(UUID id, String userEmail);

  /**
   * Suma a quien trae el código, o deja su solicitud si el plan es privado.
   *
   * @throws com.valhalla.domain.exception.PlanPastException si el plan ya pasó y todavía no es parte
   */
  JoinResult joinPlan(String shortCode, String userEmail);

  /** {@code justJoined}: quedó adentro recién ahora, y no de antes. */
  record JoinResult(Plan plan, boolean justJoined) {}

  /**
   * Guarda los datos del plan y recalcula su horario. Con otra fecha, las paradas de horario fijo se
   * corren la misma cantidad de dias.
   *
   * @return lo que se corrio, para contarlo
   */
  PlanDateMove updatePlan(UUID id, Plan changes, String ownerEmail);
  /** Hace publico un plan que quien pide puede editar, sin tocar otro dato. */
  void publishPlan(UUID id, String userEmail);
  void updatePlanName(UUID id, String name, String ownerEmail);
  void deleteOwnedPlan(UUID id, String ownerEmail);
  /** [CLO] Copia propia y editable de un plan accesible: nuevo dueÃ±o, nuevo shortCode. */
  Plan clonePlan(UUID id, String clonerEmail);
  /** [TOP] Participantes por plan, para el ranking del feed. Vacio si no hay ids. */
  Map<UUID, Long> getParticipantCounts(Collection<UUID> planIds);
  /** [PAGE-008] Orden global calculado en persistencia, devuelve solo los IDs rankeados. */
  List<UUID> orderPublicPlanIdsByPopularity(Collection<UUID> planIds);

  // [PABM] Operaciones del ABM de admin (AC-01 a AC-11): sin chequeo de ownership, el admin de
  // la plataforma gestiona cualquier plan, incluidos participantes y settings.
  /**
   * Una página de todos los planes, filtrada por nombre del plan o por dueño (nombre, apellido o
   * correo) sin importar mayúsculas ni acentos. {@code isPublic} y {@code active} nulos no filtran.
   */
  ResultPage<Plan> search(String query, Boolean isPublic, Boolean active, int page, int size);
  Plan getAnyPlan(UUID id);
  Plan createAdminPlan(Plan plan);
  /**
   * Guarda la edición del admin. Si cambia el estado, pasa lo mismo que con
   * {@link #togglePlanActive}, con el motivo que traiga {@code changes}.
   */
  PlanDateMove updateAnyPlan(UUID id, Plan changes, String adminEmail);
  void deleteAnyPlan(UUID id);
  /**
   * Desactiva o vuelve a activar un plan y les avisa a quienes son parte. Pedir el estado que ya
   * tiene no cambia nada ni avisa de nuevo. {@code reason} es opcional y solo cuenta al desactivar.
   */
  void togglePlanActive(UUID id, boolean active, String reason, String adminEmail);
  void changeParticipantRoleAny(UUID id, String participantEmail, String role);
  void removeParticipantAny(UUID id, String participantEmail, String adminEmail);
  /**
   * [PABM] AC-20: invitaciÃ³n desde el admin. ActÃºa con la autoridad del dueÃ±o del plan, asÃ­ que
   * las reglas de {@link #inviteParticipant(UUID, String, String, String, String)} no cambian.
   */
  void inviteParticipantAny(UUID id, String participantEmail, String role);
  void updateAnySettings(
    UUID id,
    PlanPermission handleRequests,
    PlanPermission inviteInternal,
    PlanPermission inviteByEmail,
    boolean autoSchedule
  );
}
