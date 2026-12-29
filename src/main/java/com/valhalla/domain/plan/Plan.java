package com.valhalla.domain.plan;

import com.valhalla.domain.place.City;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.user.User;
import com.valhalla.language.Texts;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.format.annotation.DateTimeFormat;

@Entity
@Table(
  name = "plans",
  uniqueConstraints = @UniqueConstraint(
    name = "uk_plans_owner_draft",
    columnNames = { "administrator_id", "draft_id" }
  )
)
// Once columnas tras sumar `active`: la entidad mapea la tabla completa, igual que
// PlanPlace, y bajar de 10 exigiria partir el plan en dos entidades. La complejidad es la suma de sus
// getters y setters: ningun metodo pasa de 5.
@SuppressWarnings({ "PMD.TooManyFields", "PMD.CyclomaticComplexity" })
public class Plan {

  /** Lo que entra en la columna del motivo. */
  public static final int DEACTIVATION_REASON_MAX = 255;

  @Id
  @UuidGenerator(algorithm = UuidVersion7Generator.class)
  private UUID id;

  @Column(nullable = false)
  private String name;

  // Mismo motivo que Place.description: sin @Lob (oid en PostgreSQL) y con largo explicito, para
  // que una descripcion escrita por el usuario (el detalle demo siembra ~1500 caracteres) entre
  // en ambos dialectos.
  @Column(length = 2048)
  private String description;

  /**
   * De la ciudad salen el mapa, la moneda y el día de hoy del plan. Las paradas pueden ser de otra:
   * una excursión de un día no cambia de ciudad el plan.
   */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  @ColumnDefault(City.ORIGINAL_COLUMN_DEFAULT)
  private City city = City.ORIGINAL;

  @Embedded
  private PlanSchedule schedule = new PlanSchedule();

  @Embedded
  private PlanBudget budget = new PlanBudget();

  public PlanBudget getBudget() {
    return budget == null ? new PlanBudget() : budget;
  }

  public void setBudget(PlanBudget budget) {
    // El presupuesto que se reemplaza puede ser el unico que sabe el estilo de un plan viejo.
    this.surpriseStyle = getSurpriseStyle();
    this.budget = budget;
  }

  // Con que estilo se armo el plan sorpresa; nulo en los demas y en los planes sorpresa
  // anteriores a la columna, que lo tienen en las notas del presupuesto.
  @Enumerated(EnumType.STRING)
  @Column(name = "surprise_style", length = 20)
  private SurpriseStyle surpriseStyle;

  public SurpriseStyle getSurpriseStyle() {
    return surpriseStyle == null ? getBudget().oldSurpriseStyle() : surpriseStyle;
  }

  public void setSurpriseStyle(SurpriseStyle surpriseStyle) {
    this.surpriseStyle = surpriseStyle;
  }

  public boolean isSurprise() {
    return getSurpriseStyle() != null;
  }

  /** Un plan sorpresa viejo pasa su estilo a la columna la proxima vez que se guarda. */
  @PrePersist
  @PreUpdate
  void moveOldSurpriseStyle() {
    this.surpriseStyle = getSurpriseStyle();
    getBudget().dropOldSurpriseNotes();
  }

  private Boolean isPublic = false;

  // Visibilidad en los listados publicos: con active=false el plan no aparece en /for-you,
  // /explore ni en los feeds, pero los participantes conservan el acceso al detalle.
  // Default true para que las filas existentes sigan visibles sin migracion.
  private Boolean active = true;

  /** Lo que escribió el admin al desactivarlo. Solo lo lee el dueño. */
  @Column(name = "deactivation_reason")
  private String deactivationReason;

  @Column(unique = true)
  private String shortCode;

  @ManyToOne
  @JoinColumn(name = "administrator_id")
  private User administrator;

  /**
   * El borrador del que salió, si la página lo identificó: mandarlo otra vez encuentra este
   * plan en vez de crear uno igual.
   */
  @Column(name = "draft_id")
  private UUID draftId;

  @Embedded
  private PlanManager planManager = new PlanManager();

  @Embedded
  private PlanSettings settings = new PlanSettings();

  public PlanSettings getSettings() {
    if (settings == null) {
      settings = new PlanSettings();
    }
    return settings;
  }

  public List<PlanJoinRequest> getJoinRequests() {
    return planManager.getJoinRequests();
  }

  public boolean canInviteInternal(String email) {
    return getSettings().getInviteInternal().allows(this, email);
  }

  public boolean canInviteByEmail(String email) {
    return getSettings().getInviteByEmail().allows(this, email);
  }

  public boolean canHandleRequests(String email) {
    return getSettings().getHandleRequests().allows(this, email);
  }

  public boolean hasPendingJoinRequest(String email) {
    return (
      email != null &&
      getJoinRequests()
        .stream()
        .anyMatch(request -> email.equals(request.getRequester().getEmail()))
    );
  }

  public List<PlanInvitation> getInvitations() {
    return planManager.getInvitations();
  }

  public List<User> getEditors() {
    return planManager.getEditors();
  }

  public List<User> getBannedUsers() {
    return planManager.getBannedUsers();
  }

  public boolean isBanned(String email) {
    return (
      email != null && getBannedUsers().stream().anyMatch(user -> email.equals(user.getEmail()))
    );
  }

  public boolean isEditor(String email) {
    return (
      isParticipant(email) && getEditors().stream().anyMatch(user -> email.equals(user.getEmail()))
    );
  }

  public boolean canEdit(String email) {
    return isAdministrator(email) || isEditor(email);
  }

  public List<User> getParticipants() {
    return planManager.getParticipants();
  }

  public boolean isAdministrator(String email) {
    return email != null && administrator != null && email.equals(administrator.getEmail());
  }

  public boolean isParticipant(String email) {
    return (
      email != null && getParticipants().stream().anyMatch(user -> email.equals(user.getEmail()))
    );
  }

  /**
   * Saca el plan de circulación, con un motivo opcional para el dueño. Ya desactivado
   * no cambia nada: queda el primer motivo.
   *
   * @return si el plan estaba activo
   * @throws IllegalArgumentException si el motivo es más largo de lo que entra
   */
  public boolean deactivate(String reason) {
    return changeActive(false, cleanReason(reason));
  }

  /**
   * Lo devuelve a los listados y olvida el motivo.
   *
   * @return si el plan estaba desactivado
   */
  public boolean activate() {
    return changeActive(true, null);
  }

  private boolean changeActive(boolean wanted, String reason) {
    if (getActive() == wanted) {
      return false;
    }
    this.active = wanted;
    this.deactivationReason = reason;
    return true;
  }

  /** En una sola línea: un salto de línea cuenta como un espacio, igual que en el formulario. */
  private static String cleanReason(String reason) {
    String clean = reason == null ? "" : reason.strip().replaceAll("\\s+", " ");
    if (clean.length() > DEACTIVATION_REASON_MAX) {
      throw new IllegalArgumentException(
        Texts.get("plan.error.deactivation-reason-too-long", DEACTIVATION_REASON_MAX)
      );
    }
    return clean.isEmpty() ? null : clean;
  }

  /**
   * Sale en los listados públicos si es público, está activo y su autor también. Sin
   * autor, lo decide el plan solo.
   */
  public boolean isListed() {
    return getIsPublic() && getActive() && (administrator == null || hasActiveAuthor());
  }

  /** El id del perfil del autor, o {@code null} si ese perfil no abre. */
  public UUID getAuthorProfileId() {
    return hasActiveAuthor() ? administrator.getId() : null;
  }

  private boolean hasActiveAuthor() {
    return administrator != null && Boolean.TRUE.equals(administrator.getActive());
  }

  /** Desactivado, el plan sigue abierto solo para quienes ya son parte. */
  public boolean isOpenTo(String email) {
    return getActive() || isAdministrator(email) || isParticipant(email);
  }

  /**
   * El plan ya pasó cuando terminó su último día en su ciudad: el del plan o el de su última parada,
   * si el recorrido lleva varios. Sin ninguna fecha no pasó.
   */
  public boolean isPast(Clock clock) {
    LocalDate lastDay = getLastDay();
    return lastDay != null && lastDay.isBefore(city.today(clock));
  }

  public City getCity() {
    return city;
  }

  public void setCity(City city) {
    this.city = city;
  }

  /** El día en que termina, o {@code null} si no tiene ninguna fecha. */
  public LocalDate getLastDay() {
    return Stream
      .concat(
        Stream.of(this).map(Plan::getEventDate),
        planPlaces.stream().map(PlanPlace::getVisitDate)
      )
      .filter(Objects::nonNull)
      .max(Comparator.naturalOrder())
      .orElse(null);
  }

  @OneToMany(
    mappedBy = "plan",
    fetch = FetchType.EAGER,
    cascade = CascadeType.ALL,
    orphanRemoval = true
  )
  @OrderBy("sortOrder ASC")
  private List<PlanPlace> planPlaces = new ArrayList<>();

  public List<PlanPlace> getPlanPlaces() {
    return planPlaces;
  }

  public void addPlanPlace(PlanPlace planPlace) {
    planPlaces.add(planPlace);
    planPlace.setPlan(this);
  }

  public void setDraftId(UUID draftId) {
    this.draftId = draftId;
  }

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
  public LocalDate getEventDate() {
    return schedule == null ? null : schedule.getDate();
  }

  public void setEventDate(LocalDate eventDate) {
    ensureSchedule().setDate(eventDate);
  }

  @DateTimeFormat(pattern = "HH:mm")
  public LocalTime getEventTime() {
    return schedule == null ? null : schedule.getTime();
  }

  public void setEventTime(LocalTime eventTime) {
    ensureSchedule().setTime(eventTime);
  }

  @DateTimeFormat(pattern = "HH:mm")
  public LocalTime getDayEndTime() {
    return schedule == null ? null : schedule.getDayEndTime();
  }

  public void setDayEndTime(LocalTime dayEndTime) {
    ensureSchedule().setDayEndTime(dayEndTime);
  }

  public TransportMode getTransportMode() {
    return schedule == null ? null : schedule.getTransportMode();
  }

  public void setTransportMode(TransportMode transportMode) {
    ensureSchedule().setTransportMode(transportMode);
  }

  private PlanSchedule ensureSchedule() {
    if (schedule == null) {
      schedule = new PlanSchedule();
    }
    return schedule;
  }

  public Boolean getIsPublic() {
    return isPublic != null ? isPublic : false;
  }

  public void setIsPublic(Boolean isPublic) {
    this.isPublic = isPublic;
  }

  public Boolean getActive() {
    return active != null ? active : true;
  }

  public void setActive(Boolean active) {
    this.active = active;
  }

  public String getDeactivationReason() {
    return deactivationReason;
  }

  public String getShortCode() {
    return shortCode;
  }

  public void setShortCode(String shortCode) {
    this.shortCode = shortCode;
  }

  public User getAdministrator() {
    return administrator;
  }

  public void setAdministrator(User administrator) {
    this.administrator = administrator;
  }

  /**
   * Copies only the fields the form owns. {@code id}, {@code shortCode} and {@code administrator}
   * are deliberately left alone: a form post never carries them, so copying them would blank the
   * owner and the share code on every update. {@code active} belongs to the admin's form alone.
   *
   * @return las paradas de horario fijo que se corrieron con la fecha del plan
   */
  public PlanDateMove updateFrom(Plan changes) {
    LocalDate previousDate = getEventDate();
    this.name = changes.getName();
    this.description = changes.getDescription();
    setEventDate(changes.getEventDate());
    setEventTime(changes.getEventTime());
    setDayEndTime(changes.getDayEndTime());
    setTransportMode(changes.getTransportMode());
    this.isPublic = changes.getIsPublic();
    return moveStops(previousDate, getEventDate());
  }

  /**
   * Al pasar de una fecha a otra, cada parada conserva su distancia al primer dia. Son dias
   * enteros, asi que la hora no cambia. Sin fecha antes o despues no hay distancia que conservar.
   */
  private PlanDateMove moveStops(LocalDate from, LocalDate to) {
    if (from == null || to == null || from.equals(to)) {
      return PlanDateMove.NONE;
    }
    long days = ChronoUnit.DAYS.between(from, to);
    List<PlanPlace> dated = planPlaces
      .stream()
      .filter(stop -> stop.getVisitDate() != null)
      .toList();
    dated.forEach(stop -> stop.setVisitDate(stop.getVisitDate().plusDays(days)));
    return new PlanDateMove(
      days,
      dated.stream().filter(PlanPlace::isTimePinned).map(PlanPlace::getVisitDate).toList()
    );
  }
}
