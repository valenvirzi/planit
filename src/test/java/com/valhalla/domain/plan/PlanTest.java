package com.valhalla.domain.plan;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.user.User;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Behaviour test of {@link Plan#updateFrom(Plan)} and of the entity's defensive null guards.
 *
 * <p>Lives in {@code domain/plan/} next to the entity, which is the documented exception to the
 * placement rule of docs/testing.md: this is entity behaviour, not a test of a port.
 *
 * <p>This is the regression test for the {@code PUT} defect. The update used to go through
 * {@code merge()} with a detached plan built out of the form fields, which blanked every column the
 * form does not send — the owner and the share code among them. {@code updateFrom} copies the four
 * fields the form owns and nothing else.
 */
public class PlanTest {

  private static final UUID PLAN_ID = UUID.fromString("0192f0a1-0000-7000-8000-00000000002a");
  private static final String SHORT_CODE = "ABCD1234";
  private static final String OLD_SURPRISE_NOTES =
    "Sorprendeme: estilo cultura, presupuesto $20000 por persona";

  private User administrator;
  private Plan plan;

  @BeforeEach
  public void init() {
    this.administrator = new User();
    this.administrator.setId(UUID.fromString("0192f0a1-0000-7000-8000-000000000007"));
    this.administrator.setEmail("dueno@test.com");

    this.plan = new Plan();
    this.plan.setId(PLAN_ID);
    this.plan.setName("Nombre viejo");
    this.plan.setDescription("Descripcion vieja");
    this.plan.setEventDate(LocalDate.of(2026, 1, 1));
    this.plan.setIsPublic(false);
    this.plan.setShortCode(SHORT_CODE);
    this.plan.setAdministrator(this.administrator);
  }

  @Test
  void elEstiloDeUnPlanSorpresaViejoSaleDeSusNotasYSobreviveACambiarlas() {
    this.plan.setBudget(new PlanBudget(null, null, OLD_SURPRISE_NOTES, 4));

    assertThat(this.plan.isSurprise(), is(true));
    assertThat(this.plan.getSurpriseStyle(), is(SurpriseStyle.CULTURA));
    assertThat(this.plan.getBudget().getNotes(), is(nullValue()));

    this.plan.setBudget(new PlanBudget(null, null, "Traer abrigo"));

    assertThat(this.plan.getSurpriseStyle(), is(SurpriseStyle.CULTURA));
    assertThat(this.plan.getBudget().getNotes(), is("Traer abrigo"));
  }

  @Test
  void alGuardarElEstiloViejoPasaASuCampo() {
    this.plan.setBudget(new PlanBudget(null, null, OLD_SURPRISE_NOTES));

    this.plan.moveOldSurpriseStyle();

    assertThat(this.plan.getBudget().oldSurpriseStyle(), is(nullValue()));
    assertThat(this.plan.getSurpriseStyle(), is(SurpriseStyle.CULTURA));
  }

  @Test
  void guardarNoTocaLasNotasDeNadieNiConvierteElPlan() {
    this.plan.setBudget(new PlanBudget(null, null, "Sorprendeme: con algo rico"));

    this.plan.moveOldSurpriseStyle();

    assertThat(this.plan.isSurprise(), is(false));
    assertThat(this.plan.getBudget().getNotes(), is("Sorprendeme: con algo rico"));
  }

  @Test
  public void T_PLN_050_updateFrom_cambiaLosCuatroCamposQueMandaElForm() {
    // given
    Plan changes = new Plan();
    changes.setName("Nombre nuevo");
    changes.setDescription("Descripcion nueva");
    changes.setEventDate(LocalDate.of(2026, 12, 31));
    changes.setIsPublic(true);

    // when
    this.plan.updateFrom(changes);

    // then
    assertThat(this.plan.getName(), is(equalTo("Nombre nuevo")));
    assertThat(this.plan.getDescription(), is(equalTo("Descripcion nueva")));
    assertThat(this.plan.getEventDate(), is(equalTo(LocalDate.of(2026, 12, 31))));
    assertThat(this.plan.getIsPublic(), is(true));
  }

  @Test
  public void T_PLN_051_updateFrom_noCambiaIdShortCodeNiAdministrator() {
    // given: a form post carries none of these, and a hostile one could set them
    Plan changes = new Plan();
    changes.setName("Nombre nuevo");
    changes.setId(UUID.fromString("0192f0a1-0000-7000-8000-0000000003e7"));
    changes.setShortCode("IGNORADO");
    changes.setAdministrator(new User());

    // when
    this.plan.updateFrom(changes);

    // then
    assertThat(this.plan.getId(), is(equalTo(PLAN_ID)));
    assertThat(this.plan.getShortCode(), is(equalTo(SHORT_CODE)));
    assertThat(this.plan.getAdministrator(), is(sameInstance(this.administrator)));
  }

  @Test
  public void T_PLN_052_updateFrom_conFormVacioDejaVisibilidadEnFalse() {
    // given: an unchecked checkbox posts nothing, so the DTO hands over a null Boolean
    Plan changes = new Plan();
    changes.setName("Solo nombre");
    changes.setIsPublic(null);

    // when
    this.plan.updateFrom(changes);

    // then
    assertThat(this.plan.getName(), is(equalTo("Solo nombre")));
    assertThat(this.plan.getDescription(), is(nullValue()));
    assertThat(this.plan.getEventDate(), is(nullValue()));
    assertThat(this.plan.getIsPublic(), is(false));
    assertThat(this.plan.getShortCode(), is(equalTo(SHORT_CODE)));
  }

  @Test
  public void T_PLN_053_gettersDefensivosManejanScheduleNulo() throws Exception {
    // given: schedule is initialised inline, so the public API can never null it — only
    // Hibernate can, when it hydrates a row whose schedule is absent. The defensive
    // getters must answer null instead of throwing, and a setter must rebuild the
    // schedule on demand. Reaching that state needs reflection, hence the test lives
    // here rather than in a port test.
    nullOutSchedule(this.plan);

    // then: both getters fall back to null rather than NPE
    assertThat(this.plan.getEventDate(), is(nullValue()));
    assertThat(this.plan.getEventTime(), is(nullValue()));

    // when: a setter runs, ensureSchedule() rebuilds the object instead of NPE
    this.plan.setEventDate(LocalDate.of(2026, 5, 5));

    // then
    assertThat(this.plan.getEventDate(), is(equalTo(LocalDate.of(2026, 5, 5))));
    assertThat(this.plan.getEventTime(), is(nullValue()));
  }

  @Test
  public void T_PLN_054_predicadosDeAccesoNoLanzanConEntradaNula() {
    // given: the clone access-check asks isAdministrator/isParticipant with whatever the
    // session holds, which can be null. The short-circuit guards must answer false, and
    // branch coverage pins each disjunct so a later refactor cannot silently drop one.
    Plan planWithoutAdministrator = new Plan();

    // then: null email short-circuits before touching the administrator
    assertThat(this.plan.isAdministrator(null), is(false));
    assertThat(this.plan.isParticipant(null), is(false));

    // then: a missing administrator (fresh plan) short-circuits before equals()
    assertThat(planWithoutAdministrator.isAdministrator("dueno@test.com"), is(false));
  }

  private static void nullOutSchedule(Plan plan) throws ReflectiveOperationException {
    Field field = Plan.class.getDeclaredField("schedule");
    field.setAccessible(true);
    field.set(plan, null);
  }

  @Test
  public void PET_U01_permissionsDefaultAndRecoverLegacyNulls() throws Exception {
    Field embedded = Plan.class.getDeclaredField("settings");
    embedded.setAccessible(true);
    embedded.set(plan, null);
    PlanSettings settings = plan.getSettings();
    assertThat(settings.getHandleRequests(), is(PlanPermission.OWNER));
    assertThat(settings.getInviteInternal(), is(PlanPermission.EDITORS));
    assertThat(settings.getInviteByEmail(), is(PlanPermission.OWNER));
    for (String name : new String[] { "handleRequests", "inviteInternal", "inviteByEmail" }) {
      Field field = PlanSettings.class.getDeclaredField(name);
      field.setAccessible(true);
      field.set(settings, null);
    }
    assertThat(settings.getHandleRequests(), is(PlanPermission.OWNER));
    assertThat(settings.getInviteInternal(), is(PlanPermission.EDITORS));
    assertThat(settings.getInviteByEmail(), is(PlanPermission.OWNER));
  }

  @Test
  public void PET_U02_requestPermissionRejectsParticipantsAndNulls() {
    PlanSettings settings = plan.getSettings();
    org.junit.jupiter.api.Assertions.assertThrows(
      IllegalArgumentException.class,
      () -> settings.setHandleRequests(PlanPermission.PARTICIPANTS)
    );
    org.junit.jupiter.api.Assertions.assertThrows(
      NullPointerException.class,
      () -> settings.setInviteInternal(null)
    );
    org.junit.jupiter.api.Assertions.assertThrows(
      NullPointerException.class,
      () -> settings.setInviteByEmail(null)
    );
    org.junit.jupiter.api.Assertions.assertThrows(
      NullPointerException.class,
      () -> settings.setHandleRequests(null)
    );
    assertThat(settings.getHandleRequests(), is(PlanPermission.OWNER));
  }

  @Test
  public void PET_U03_capabilitiesFollowEachPermissionAndMembership() {
    User editor = new User();
    editor.setEmail("editor@test.com");
    User participant = new User();
    participant.setEmail("participant@test.com");
    plan.getParticipants().add(editor);
    plan.getParticipants().add(participant);
    plan.getEditors().add(editor);
    for (PlanPermission permission : PlanPermission.values()) {
      plan.getSettings().setInviteInternal(permission);
      plan.getSettings().setInviteByEmail(permission);
      assertThat(plan.canInviteInternal(editor.getEmail()), is(permission != PlanPermission.OWNER));
      assertThat(
        plan.canInviteByEmail(participant.getEmail()),
        is(permission == PlanPermission.PARTICIPANTS)
      );
      assertThat(plan.canInviteInternal(null), is(false));
    }
    plan.getSettings().setHandleRequests(PlanPermission.EDITORS);
    assertThat(plan.canHandleRequests(editor.getEmail()), is(true));
    assertThat(plan.canHandleRequests(participant.getEmail()), is(false));
    plan.getParticipants().remove(editor);
    assertThat(plan.canHandleRequests(editor.getEmail()), is(false));
  }

  @Test
  public void PET_U04_ordinaryEditPreservesPermissions() {
    plan.getSettings().setInviteInternal(PlanPermission.OWNER);
    plan.getSettings().setInviteByEmail(PlanPermission.EDITORS);
    plan.getSettings().setHandleRequests(PlanPermission.EDITORS);
    plan.updateFrom(new Plan());
    assertThat(plan.getSettings().getInviteInternal(), is(PlanPermission.OWNER));
    assertThat(plan.getSettings().getInviteByEmail(), is(PlanPermission.EDITORS));
    assertThat(plan.getSettings().getHandleRequests(), is(PlanPermission.EDITORS));
    assertThat(plan.hasPendingJoinRequest(null), is(false));
    assertThat(plan.hasPendingJoinRequest("visitor@test.com"), is(false));
  }

  @Test
  public void T_PLN_055_dayEndYTransportModeDeleganEnElSchedule() {
    this.plan.setDayEndTime(LocalTime.of(21, 0));
    this.plan.setTransportMode(TransportMode.CAR);

    assertThat(this.plan.getDayEndTime(), is(equalTo(LocalTime.of(21, 0))));
    assertThat(this.plan.getTransportMode(), is(TransportMode.CAR));
  }

  @Test
  public void T_PLN_056_updateFromCopiaDayEndYTransportMode() {
    // given: el form del slice 3 va a mandar los dos campos nuevos
    Plan changes = new Plan();
    changes.setDayEndTime(LocalTime.of(20, 0));
    changes.setTransportMode(TransportMode.BIKE);

    // when
    this.plan.updateFrom(changes);

    // then
    assertThat(this.plan.getDayEndTime(), is(equalTo(LocalTime.of(20, 0))));
    assertThat(this.plan.getTransportMode(), is(TransportMode.BIKE));
  }

  @Test
  void otraFechaCorreLasParadasFijadasLosMismosDiasYConservaLaHora() {
    // given: la hora sola se fijo sin dia, y la ultima cae antes de la fecha del plan
    PlanPlace sameDay = pinnedStop(LocalDate.of(2026, 1, 1), LocalTime.of(15, 0));
    PlanPlace onlyTime = pinnedStop(null, LocalTime.of(18, 0));
    PlanPlace before = pinnedStop(LocalDate.of(2025, 12, 30), LocalTime.of(9, 0));
    PlanPlace derived = pinnedStop(LocalDate.of(2026, 1, 2), LocalTime.of(10, 0));
    derived.setTimePinned(false);

    PlanDateMove move = this.plan.updateFrom(dated(LocalDate.of(2026, 3, 1)));

    // then: 59 dias, sin contar la calculada en lo que se avisa
    assertThat(
      move,
      is(new PlanDateMove(59, List.of(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 27))))
    );
    assertThat(sameDay.getVisitDate(), is(LocalDate.of(2026, 3, 1)));
    assertThat(sameDay.getVisitTime(), is(LocalTime.of(15, 0)));
    assertThat(onlyTime.getVisitDate(), is(nullValue()));
    assertThat(before.getVisitDate(), is(LocalDate.of(2026, 2, 27)));
    assertThat(derived.getVisitDate(), is(LocalDate.of(2026, 3, 2)));
  }

  @Test
  void sinFechaAntesODespuesNoSeInventaUnaMudanza() {
    PlanPlace stop = pinnedStop(LocalDate.of(2026, 1, 3), LocalTime.of(15, 0));

    assertThat(this.plan.updateFrom(dated(null)), is(PlanDateMove.NONE));
    assertThat(this.plan.updateFrom(dated(LocalDate.of(2026, 5, 1))), is(PlanDateMove.NONE));
    assertThat(this.plan.updateFrom(dated(LocalDate.of(2026, 5, 1))), is(PlanDateMove.NONE));
    assertThat(stop.getVisitDate(), is(LocalDate.of(2026, 1, 3)));
  }

  private static Plan dated(LocalDate date) {
    Plan changes = new Plan();
    changes.setEventDate(date);
    return changes;
  }

  private PlanPlace pinnedStop(LocalDate date, LocalTime time) {
    PlanPlace stop = new PlanPlace();
    stop.setVisitDate(date);
    stop.setVisitTime(time);
    stop.setTimePinned(true);
    this.plan.addPlanPlace(stop);
    return stop;
  }

  @Test
  public void T_PLN_057_scheduleNuloRespondeNuloYPermiteReconstruirlo() throws Exception {
    // given: una fila hidratada sin el embeddable, el mismo caso que T_PLN_053
    nullOutSchedule(this.plan);

    // then
    assertThat(this.plan.getDayEndTime(), is(nullValue()));
    assertThat(this.plan.getTransportMode(), is(nullValue()));

    // when: los setters reconstruyen el schedule en vez de NPE
    this.plan.setDayEndTime(LocalTime.of(22, 0));
    this.plan.setTransportMode(TransportMode.BUS);

    // then
    assertThat(this.plan.getDayEndTime(), is(equalTo(LocalTime.of(22, 0))));
    assertThat(this.plan.getTransportMode(), is(TransportMode.BUS));
  }

  @Test
  public void T_PLN_058_planScheduleRecuperaLosDefaultsDeFilasViejas() {
    // given: columnas agregadas despues, una fila vieja las hidrata en null
    PlanSchedule schedule = new PlanSchedule();

    // then: el default es dia completo caminando
    assertThat(schedule.getDayEndTime(), is(equalTo(LocalTime.of(23, 0))));
    assertThat(schedule.getTransportMode(), is(TransportMode.WALK));

    // when
    schedule.setDayEndTime(null);
    schedule.setTransportMode(null);

    // then: los getters siguen tolerando null
    assertThat(schedule.getDayEndTime(), is(equalTo(LocalTime.of(23, 0))));
    assertThat(schedule.getTransportMode(), is(TransportMode.WALK));
  }

  @Test
  public void PET_U05_autoScheduleArrancaEnTrueYAceptaValoresExplicitos() {
    PlanSettings settings = this.plan.getSettings();
    assertThat(settings.getAutoSchedule(), is(true));

    settings.setAutoSchedule(false);
    assertThat(settings.getAutoSchedule(), is(false));

    // given: una fila vieja sin la columna
    settings.setAutoSchedule(null);

    // then: sin dato, reordenar recalcula
    assertThat(settings.getAutoSchedule(), is(true));
  }

  /** Una fila anterior a la columna active la hidrata en null: el plan sigue activo. */
  @Test
  public void activeDefaultsToTrueWhenTheColumnIsNull() {
    Plan plan = new Plan();

    plan.setActive(null);

    assertThat(plan.getActive(), is(true));
  }

  @Test
  public void isPastRespetaHoyLosPlanesSinFechaYLosDeVariosDias() {
    LocalDate today = LocalDate.of(2026, 12, 25);
    Clock noon = Clock.fixed(today.atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    Plan undated = new Plan();
    assertThat(undated.isPast(noon), is(false));

    Plan todayPlan = new Plan();
    todayPlan.setEventDate(today);
    assertThat(todayPlan.isPast(noon), is(false));

    Plan yesterdayPlan = new Plan();
    yesterdayPlan.setEventDate(today.minusDays(1));
    assertThat(yesterdayPlan.isPast(noon), is(true));

    Plan multiDayRunning = new Plan();
    multiDayRunning.setEventDate(today.minusDays(2));
    PlanPlace lastStop = new PlanPlace();
    lastStop.setVisitDate(today);
    multiDayRunning.addPlanPlace(lastStop);
    assertThat(multiDayRunning.isPast(noon), is(false));
  }

  @Test
  public void elUltimoDiaEsElMasTardioEntreElDelPlanYElDeSusParadas() {
    LocalDate day = LocalDate.of(2026, 12, 25);

    Plan plan = new Plan();
    assertThat(plan.getLastDay(), is(nullValue()));

    plan.addPlanPlace(new PlanPlace());
    assertThat("una parada sin fecha no cuenta", plan.getLastDay(), is(nullValue()));

    plan.setEventDate(day);
    assertThat(plan.getLastDay(), is(day));

    PlanPlace nextDay = new PlanPlace();
    nextDay.setVisitDate(day.plusDays(1));
    plan.addPlanPlace(nextDay);
    PlanPlace sameDay = new PlanPlace();
    sameDay.setVisitDate(day);
    plan.addPlanPlace(sameDay);
    assertThat(plan.getLastDay(), is(day.plusDays(1)));
  }

  // --- Desactivar con motivo ---

  @Test
  public void desactivarGuardaElMotivoYReactivarLoOlvida() {
    Plan plan = new Plan();

    assertThat(plan.deactivate("  Usa fotos\r\nque no son tuyas  "), is(true));
    assertThat(plan.getActive(), is(false));
    assertThat(plan.getDeactivationReason(), is("Usa fotos que no son tuyas"));

    assertThat("ya estaba desactivado", plan.deactivate("Otro"), is(false));
    assertThat(plan.getDeactivationReason(), is("Usa fotos que no son tuyas"));

    assertThat(plan.activate(), is(true));
    assertThat(plan.getActive(), is(true));
    assertThat(plan.getDeactivationReason(), is(nullValue()));
    assertThat("ya estaba activo", plan.activate(), is(false));
  }

  @Test
  public void elMotivoEsOpcional() {
    for (String reason : new String[] { null, "", " \n " }) {
      Plan plan = new Plan();

      plan.deactivate(reason);

      assertThat(plan.getActive(), is(false));
      assertThat(plan.getDeactivationReason(), is(nullValue()));
    }
  }

  /** Los saltos de línea del formulario llegan de a dos caracteres y cuentan como uno. */
  @Test
  public void elMotivoTieneHasta255Caracteres() {
    Plan plan = new Plan();

    assertThrows(IllegalArgumentException.class, () -> plan.deactivate("x".repeat(256)));
    assertThat(plan.getActive(), is(true));

    plan.deactivate("x".repeat(127) + "\r\n" + "x".repeat(127));
    assertThat(plan.getDeactivationReason().length(), is(255));
  }

  // --- Que un plan salga en los listados ---

  @Test
  public void saleEnLosListadosSiEsPublicoYEstanActivosElPlanYSuAutor() {
    User author = new User();
    author.setId(UUID.randomUUID());
    author.setActive(true);
    Plan plan = new Plan();
    plan.setIsPublic(true);
    assertThat("sin autor decide el plan", plan.isListed(), is(true));
    assertThat(plan.getAuthorProfileId(), is(nullValue()));

    plan.setAdministrator(author);
    assertThat(plan.isListed(), is(true));
    assertThat(plan.getAuthorProfileId(), is(author.getId()));

    author.setActive(false);
    assertThat(plan.isListed(), is(false));
    assertThat("su perfil no abre", plan.getAuthorProfileId(), is(nullValue()));

    author.setActive(true);
    plan.deactivate(null);
    assertThat(plan.isListed(), is(false));

    plan.activate();
    plan.setIsPublic(false);
    assertThat(plan.isListed(), is(false));
  }
}
