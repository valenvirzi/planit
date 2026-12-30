package com.valhalla.presentation.plan;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.exception.VisitDurationOutOfRangeException;
import com.valhalla.domain.paging.ResultPage;
import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDateMove;
import com.valhalla.domain.plan.PlanPermission;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.plan.TransportMode;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.planplace.PlanPlaceService;
import com.valhalla.domain.planplace.PlanPlaceUpdate;
import com.valhalla.domain.user.User;
import com.valhalla.presentation.shared.AdminList;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

/**
 * Unit tests of {@link PlanAdminController} con el servicio
 * mockeado. Se prueba la vista, el redirect, el toast y lo que el controller le entrega al servicio.
 */
public class PlanAdminControllerTest {

  private static final UUID PLAN_ID = UUID.fromString("0192f0a1-0000-7000-8000-00000000004a");
  private static final UUID PLACE_A = UUID.fromString("0192f0a1-0000-7000-8000-00000000004b");
  private static final UUID PLACE_B = UUID.fromString("0192f0a1-0000-7000-8000-00000000004c");
  private static final UUID PLACE_C = UUID.fromString("0192f0a1-0000-7000-8000-00000000004d");
  private static final String APP_EMAIL = "app@planit.com";
  private static final String ADMIN_EMAIL = "admin@test.com";

  /** Las diez y media de la noche del 4 de julio en Buenos Aires; en UTC ya es 5. */
  private static final Clock LATE_NIGHT = Clock.fixed(
    Instant.parse("2026-07-05T01:30:00Z"),
    ZoneOffset.UTC
  );

  private PlanService planServiceMock;
  private PlanPlaceService planPlaceServiceMock;
  private PlanAdminController controller;

  @BeforeEach
  public void setUp() {
    this.planServiceMock = mock(PlanService.class);
    when(planServiceMock.updateAnyPlan(any(), any(), any())).thenReturn(PlanDateMove.NONE);
    this.planPlaceServiceMock = mock(PlanPlaceService.class);
    this.controller = new PlanAdminController(planServiceMock, planPlaceServiceMock, LATE_NIGHT);
    // Sin request activo confirmed() no puede dejar toast: se monta uno con flash de salida.
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setAttribute(DispatcherServlet.OUTPUT_FLASH_MAP_ATTRIBUTE, new FlashMap());
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
  }

  @Test
  public void listPlansPassesTheFiltersAndCountsTheOwnerAsParticipant() {
    Plan withOwner = plan(PLAN_ID, "Sábado de museos");
    withOwner.setAdministrator(owner(APP_EMAIL));
    withOwner.getParticipants().add(owner("mateo@test.com"));
    Plan withoutOwner = plan(PLACE_A, "Sin dueño");
    withoutOwner.setAdministrator(null);
    when(planServiceMock.search("sabado", true, false, 2, AdminList.PAGE_SIZE))
      .thenReturn(new ResultPage<>(List.of(withOwner, withoutOwner), 2, 25, 27, 40));

    ModelAndView view = controller.listPlans("sabado", "public", "inactive", "2");

    assertThat(view.getViewName(), is(equalTo("pages/admin/plans")));
    AdminList<?> list = (AdminList<?>) view.getModel().get("list");
    assertThat(list.items(), is(equalTo(List.of(withOwner, withoutOwner))));
    assertThat(
      view.getModel().get("from"),
      is(equalTo("q=sabado&visibility=public&status=inactive&page=2"))
    );
    assertThat(
      view.getModel().get("participantCounts"),
      is(equalTo(Map.of(PLAN_ID, 2L, PLACE_A, 0L)))
    );
  }

  @Test
  public void aNewPlanCanStartTodayInBuenosAires() {
    ModelAndView view = controller.showNewPlanForm(City.BUENOS_AIRES);

    assertThat(view.getModel().get("today"), is(equalTo(LocalDate.of(2026, 7, 4))));
  }

  @ParameterizedTest
  @CsvSource({ "ROME, ROME", ", LONDON" })
  public void aNewPlanIsOfTheChosenCityOrTheOneOfTheAdmin(City chosen, City expected) {
    when(planServiceMock.createAdminPlan(any())).thenReturn(plan(PLAN_ID, "Nuevo"));
    EditPlanRequest form = validForm("Nuevo");
    form.setCity(chosen);

    controller.createPlan(form, bindingOf(form), false, City.LONDON);

    assertThat(capturedCreate().getCity(), is(expected));
  }

  @Test
  public void listPlansIgnoresUnknownFilters() {
    when(planServiceMock.search(null, null, null, 1, AdminList.PAGE_SIZE))
      .thenReturn(new ResultPage<>(List.of(), 1, 25, 0, 0));

    ModelAndView view = controller.listPlans(null, "todos", "todos", "x");

    assertThat(((AdminList<?>) view.getModel().get("list")).filtered(), is(false));
    assertThat(view.getModel().get("from"), is(nullValue()));
  }

  /** Todas las paradas menos la última tienen un tramo: el fijado a mano o el estimado. */
  @Test
  public void showPlanDetailGivesTheMinutesOfEachLeg() {
    Plan plan = plan(PLAN_ID, "Recorrido");
    plan.setTransportMode(TransportMode.BUS);
    PlanPlace first = stop(PLACE_A, 1);
    first.setTravelMinutesToNext(45);
    PlanPlace second = stop(PLACE_B, 2);
    PlanPlace third = stop(PLACE_C, 3);
    List.of(first, second, third).forEach(plan::addPlanPlace);
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan);

    ModelAndView view = controller.showPlanDetail(PLAN_ID);

    // Sin coordenadas el planificador supone 15 minutos.
    assertThat(view.getModel().get("legMinutes"), is(equalTo(Map.of(PLACE_A, 45, PLACE_B, 15))));
  }

  private static PlanPlace stop(UUID id, int sortOrder) {
    PlanPlace stop = new PlanPlace();
    stop.setId(id);
    stop.setPlace(new Place());
    stop.setSortOrder(sortOrder);
    return stop;
  }

  @Test
  public void showNewPlanFormRendersAnEmptyCreateForm() {
    ModelAndView view = controller.showNewPlanForm(City.BUENOS_AIRES);

    assertThat(view.getViewName(), is(equalTo("pages/admin/plan-form")));
    assertThat(view.getModel().get("isEdit"), is(false));
    assertThat(view.getModel().get("planForm"), is(notNullValue()));
    assertThat(view.getModel(), hasKey("defaultPlanSettings"));
  }

  @Test
  public void createPlanRedirectsToTheDetailAndSendsTheDefaultDayEnd() {
    when(planServiceMock.createAdminPlan(any())).thenReturn(plan(PLAN_ID, "Nuevo"));
    EditPlanRequest form = validForm("Nuevo");

    ModelAndView view = controller.createPlan(form, bindingOf(form), false, City.BUENOS_AIRES);

    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID)));
    assertThat(toast(), is(equalTo("Plan creado.")));
    // El alta admin usa el default del planificador, no un valor del form.
    Plan sent = capturedCreate();
    assertThat(sent.getDayEndTime(), is(equalTo(LocalTime.of(23, 0))));
  }

  @Test
  public void createPlanWithABlankNameRendersTheFormWithTheError() {
    EditPlanRequest form = validForm("");
    BindingResult errors = bindingOf(form);
    errors.addError(new FieldError("planForm", "name", "El nombre del plan es obligatorio"));

    ModelAndView view = controller.createPlan(form, errors, false, City.BUENOS_AIRES);

    assertThat(view.getViewName(), is(equalTo("pages/admin/plan-form")));
    assertThat(view.getModel().get("error"), is(equalTo("El nombre del plan es obligatorio")));
    verify(planServiceMock, never()).createAdminPlan(any());
  }

  @Test
  public void showEditPlanFormPreloadsTheStoredPlan() {
    Plan plan = plan(PLAN_ID, "Guardado");
    plan.setEventDate(LocalDate.of(2026, 12, 1));
    plan.setTransportMode(TransportMode.BUS);
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan);

    ModelAndView view = controller.showEditPlanForm(PLAN_ID);

    EditPlanRequest form = (EditPlanRequest) view.getModel().get("planForm");
    assertThat(view.getViewName(), is(equalTo("pages/admin/plan-form")));
    assertThat(view.getModel().get("isEdit"), is(true));
    assertThat(form.getName(), is(equalTo("Guardado")));
    assertThat(form.getTransportMode(), is(equalTo(TransportMode.BUS)));
    assertThat(view.getModel().get("plan"), is(equalTo(plan)));
  }

  @Test
  public void updatePlanRedirectsBackToTheEditAndKeepsTheDayEndDefault() {
    EditPlanRequest form = validForm("Editado");
    form.setActive(true);

    ModelAndView view = controller.updatePlan(PLAN_ID, form, bindingOf(form), admin());

    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID + "/edit")));
    assertThat(toast(), is(equalTo("Plan actualizado.")));
    Plan sent = capturedUpdate();
    assertThat(sent.getName(), is(equalTo("Editado")));
    assertThat(sent.getDayEndTime(), is(equalTo(LocalTime.of(23, 0))));
  }

  @Test
  public void updatePlanWithUncheckedActiveDeactivatesThePlan() {
    EditPlanRequest form = validForm("Editado");
    form.setActive(null);

    controller.updatePlan(PLAN_ID, form, bindingOf(form), admin());

    assertThat(capturedUpdate().getActive(), is(false));
  }

  @Test
  public void deletePlanDeletesAndRedirectsToTheList() {
    ModelAndView view = controller.deletePlan(PLAN_ID);

    verify(planServiceMock).deleteAnyPlan(PLAN_ID);
    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans")));
    assertThat(toast(), is(equalTo("Plan eliminado.")));
  }

  @Test
  public void toggleActiveReactivatesAndRedirectsToTheList() {
    ModelAndView view = controller.toggleActive(PLAN_ID, true, null, admin());

    verify(planServiceMock).togglePlanActive(PLAN_ID, true, null, ADMIN_EMAIL);
    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans")));
    assertThat(toast(), is(equalTo("Plan activado.")));
  }

  @Test
  public void toggleActiveDeactivatesAndRedirectsToTheList() {
    ModelAndView view = controller.toggleActive(PLAN_ID, false, "Un motivo", admin());

    verify(planServiceMock).togglePlanActive(PLAN_ID, false, "Un motivo", ADMIN_EMAIL);
    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans")));
    assertThat(toast(), is(equalTo("Plan desactivado.")));
  }

  @Test
  public void toggleActiveRejectsAReasonThatDoesNotFit() {
    doThrow(new IllegalArgumentException("El motivo puede tener hasta 255 caracteres."))
      .when(planServiceMock)
      .togglePlanActive(any(), anyBoolean(), any(), any());

    ResponseStatusException rejected = assertThrows(
      ResponseStatusException.class,
      () -> controller.toggleActive(PLAN_ID, false, "x".repeat(256), admin())
    );

    assertThat(rejected.getStatusCode(), is(equalTo(HttpStatus.BAD_REQUEST)));
    assertThat(rejected.getReason(), is(equalTo("El motivo puede tener hasta 255 caracteres.")));
  }

  @Test
  public void updatePlanSendsTheReasonAndRejectsOneThatDoesNotFit() {
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan(PLAN_ID, "Guardado"));
    EditPlanRequest form = validForm("Editado");
    form.setDeactivationReason("x".repeat(256));

    ModelAndView view = controller.updatePlan(PLAN_ID, form, bindingOf(form), admin());

    assertThat(
      view.getModel().get("error"),
      is(equalTo("El motivo puede tener hasta 255 caracteres."))
    );
    verify(planServiceMock, never()).updateAnyPlan(any(), any(), any());

    form.setDeactivationReason("Un motivo");
    controller.updatePlan(PLAN_ID, form, bindingOf(form), admin());

    assertThat(capturedUpdate().getDeactivationReason(), is(equalTo("Un motivo")));
  }

  @Test
  public void showPlanDetailRendersTheReadOnlyView() {
    Plan plan = plan(PLAN_ID, "Detalle");
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan);

    ModelAndView view = controller.showPlanDetail(PLAN_ID);

    assertThat(view.getViewName(), is(equalTo("pages/admin/plan-detail")));
    assertThat(view.getModel().get("plan"), is(equalTo(plan)));
  }

  // --- Places: reorden (regresion del 500 al mover) y alta ---

  @Test
  public void movePlaceDownSwapsWithTheNextEntryAndSendsTheFullOrder() {
    Plan plan = planWithPlaces(PLACE_A, PLACE_B, PLACE_C);
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan);

    ModelAndView view = controller.movePlaceDown(PLAN_ID, PLACE_B);

    verify(planPlaceServiceMock)
      .reorderPlaces(eq(PLAN_ID), eq(List.of(PLACE_A, PLACE_C, PLACE_B)), any());
    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID + "/edit")));
  }

  @Test
  public void movePlaceUpSwapsWithThePreviousEntry() {
    Plan plan = planWithPlaces(PLACE_A, PLACE_B, PLACE_C);
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan);

    controller.movePlaceUp(PLAN_ID, PLACE_C);

    verify(planPlaceServiceMock)
      .reorderPlaces(eq(PLAN_ID), eq(List.of(PLACE_A, PLACE_C, PLACE_B)), any());
  }

  @Test
  public void movePlaceUpOnTheFirstEntryDoesNotReorder() {
    Plan plan = planWithPlaces(PLACE_A, PLACE_B);
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan);

    controller.movePlaceUp(PLAN_ID, PLACE_A);

    verify(planPlaceServiceMock, never()).reorderPlaces(any(), anyList(), any());
  }

  @Test
  public void addPlaceUsesTheOwnerAuthorityAndRedirectsToTheEdit() {
    Plan plan = plan(PLAN_ID, "Con dueño");
    plan.setAdministrator(owner(APP_EMAIL));
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan);

    ModelAndView view = controller.addPlace(PLAN_ID, PLACE_A);

    verify(planPlaceServiceMock).addPlaceToPlan(PLAN_ID, PLACE_A, APP_EMAIL);
    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID + "/edit")));
  }

  // --- Invitaciones: rechazo de negocio vuelve como aviso, no como error 500 ---

  @Test
  public void inviteParticipantRejectedByBusinessRulesRedirectsWithTheReason() {
    doThrow(new IllegalArgumentException("Ya es participante"))
      .when(planServiceMock)
      .inviteParticipantAny(PLAN_ID, "x@test.com", "guest");
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

    ModelAndView view = controller.inviteParticipant(PLAN_ID, "x@test.com", "guest", redirect);

    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID + "/edit")));
    assertThat(
      redirect.getFlashAttributes().get("invitationError"),
      is(equalTo("Ya es participante"))
    );
    assertThat(redirect.getFlashAttributes().get("invitedEmail"), is(equalTo("x@test.com")));
    assertThat(redirect.getFlashAttributes().get("invitedRole"), is(equalTo("guest")));
  }

  @Test
  public void inviteParticipantWithTheEditorRoleGoesThroughTheService() {
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

    controller.inviteParticipant(PLAN_ID, "editor@test.com", "editor", redirect);

    verify(planServiceMock).inviteParticipantAny(PLAN_ID, "editor@test.com", "editor");
    assertThat(redirect.getFlashAttributes(), not(hasKey("invitationError")));
  }

  // --- Resto de las acciones del edit ---

  @Test
  public void updatePlanWithABlankNameRerendersTheEditWithTheStoredPlan() {
    Plan stored = plan(PLAN_ID, "Guardado");
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(stored);
    EditPlanRequest form = validForm("");
    BindingResult errors = bindingOf(form);
    errors.addError(new FieldError("planForm", "name", "El nombre del plan es obligatorio"));

    ModelAndView view = controller.updatePlan(PLAN_ID, form, errors, admin());

    assertThat(view.getViewName(), is(equalTo("pages/admin/plan-form")));
    assertThat(view.getModel().get("isEdit"), is(equalTo(true)));
    assertThat(view.getModel().get("plan"), is(equalTo(stored)));
    assertThat(view.getModel().get("error"), is(equalTo("El nombre del plan es obligatorio")));
    verify(planServiceMock, never()).updateAnyPlan(any(), any(), any());
  }

  @Test
  public void createPlanWithAGlobalErrorFallsBackToTheGenericMessage() {
    EditPlanRequest form = validForm("Cualquiera");
    BindingResult errors = bindingOf(form);
    errors.addError(new ObjectError("planForm", "bad"));

    ModelAndView view = controller.createPlan(form, errors, false, City.BUENOS_AIRES);

    assertThat(
      view.getModel().get("error"),
      is(equalTo("Revisá los datos del plan: hay campos vacíos o inválidos."))
    );
    verify(planServiceMock, never()).createAdminPlan(any());
  }

  @Test
  public void changeParticipantRoleGoesThroughTheServiceAndRedirectsToTheEdit() {
    ModelAndView view = controller.changeParticipantRole(PLAN_ID, "editor@test.com", "editor");

    verify(planServiceMock).changeParticipantRoleAny(PLAN_ID, "editor@test.com", "editor");
    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID + "/edit")));
    assertThat(toast(), is(equalTo("Rol actualizado.")));
  }

  @Test
  public void removeParticipantGoesThroughTheServiceAndRedirectsToTheEdit() {
    Authentication admin = mock(Authentication.class);
    when(admin.getName()).thenReturn(APP_EMAIL);

    ModelAndView view = controller.removeParticipant(PLAN_ID, "guest@test.com", admin);

    verify(planServiceMock).removeParticipantAny(PLAN_ID, "guest@test.com", APP_EMAIL);
    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID + "/edit")));
    assertThat(toast(), is(equalTo("Se quitó a la persona del plan.")));
  }

  @Test
  public void updateSettingsSendsAllFourValuesAndRedirectsToTheEdit() {
    ModelAndView view = controller.updateSettings(
      PLAN_ID,
      PlanPermission.EDITORS,
      PlanPermission.PARTICIPANTS,
      PlanPermission.OWNER,
      true
    );

    verify(planServiceMock)
      .updateAnySettings(
        PLAN_ID,
        PlanPermission.EDITORS,
        PlanPermission.PARTICIPANTS,
        PlanPermission.OWNER,
        true
      );
    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID + "/edit")));
    assertThat(toast(), is(equalTo("Configuración guardada.")));
  }

  @Test
  public void removePlaceUsesTheOwnerAuthorityAndRedirectsToTheEdit() {
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan(PLAN_ID, "Con paradas"));

    ModelAndView view = controller.removePlace(PLAN_ID, PLACE_A);

    verify(planPlaceServiceMock).removePlaceFromPlan(PLAN_ID, PLACE_A, APP_EMAIL);
    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID + "/edit")));
  }

  @Test
  public void updatePlaceEntrySendsTheTypedChangesWithTheOwnerAuthority() {
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan(PLAN_ID, "Con paradas"));
    LocalDate day = LocalDate.of(2026, 12, 2);
    LocalTime at = LocalTime.of(18, 30);

    ModelAndView view = controller.updatePlaceEntry(
      PLAN_ID,
      PLACE_A,
      day,
      at,
      90,
      TransportMode.BUS,
      25,
      new RedirectAttributesModelMap()
    );

    verify(planPlaceServiceMock)
      .updatePlanPlace(
        eq(PLAN_ID),
        eq(PLACE_A),
        eq(new PlanPlaceUpdate(90, day, at, TransportMode.BUS, 25)),
        eq(APP_EMAIL)
      );
    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID + "/edit")));
  }

  @Test
  public void updatePlaceEntryWithADurationOutOfRangeGoesBackToTheEditWithTheReason() {
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan(PLAN_ID, "Con paradas"));
    when(planPlaceServiceMock.updatePlanPlace(any(), any(), any(), any()))
      .thenThrow(new VisitDurationOutOfRangeException());
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

    ModelAndView view = controller.updatePlaceEntry(
      PLAN_ID,
      PLACE_A,
      null,
      null,
      3000,
      null,
      null,
      redirect
    );

    assertThat(view.getViewName(), is(equalTo("redirect:/admin/plans/" + PLAN_ID + "/edit")));
    assertThat(redirect.getFlashAttributes().get("rejectedStop"), is(equalTo(PLACE_A)));
    assertThat(
      (String) redirect.getFlashAttributes().get("stopError"),
      containsString("de 5 minutos a 24 horas")
    );
  }

  @Test
  public void aPlaceOperationOnAPlanWithoutOwnerFailsAsNotFound() {
    Plan orphan = plan(PLAN_ID, "Sin dueño");
    orphan.setAdministrator(null);
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(orphan);

    assertThrows(PlanNotFoundException.class, () -> controller.removePlace(PLAN_ID, PLACE_A));
    verify(planPlaceServiceMock, never()).removePlaceFromPlan(any(), any(), any());
  }

  @Test
  public void movePlaceDownOnTheLastEntryDoesNotReorder() {
    Plan plan = planWithPlaces(PLACE_A, PLACE_B);
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan);

    controller.movePlaceDown(PLAN_ID, PLACE_B);

    verify(planPlaceServiceMock, never()).reorderPlaces(any(), anyList(), any());
  }

  @Test
  public void movePlaceDownOnAnUnknownEntryDoesNotReorder() {
    Plan plan = planWithPlaces(PLACE_A, PLACE_B);
    when(planServiceMock.getAnyPlan(PLAN_ID)).thenReturn(plan);

    controller.movePlaceDown(PLAN_ID, PLACE_C);

    verify(planPlaceServiceMock, never()).reorderPlaces(any(), anyList(), any());
  }

  // --- helpers ---

  private static Plan plan(UUID id, String name) {
    Plan plan = new Plan();
    plan.setId(id);
    plan.setName(name);
    plan.setAdministrator(owner(APP_EMAIL));
    return plan;
  }

  private static User owner(String email) {
    User user = new User();
    user.setId(UUID.fromString("0192f0a1-0000-7000-8000-000000000050"));
    user.setEmail(email);
    return user;
  }

  private static Plan planWithPlaces(UUID... placeIds) {
    Plan plan = plan(PLAN_ID, "Con paradas");
    for (UUID placeId : placeIds) {
      Place place = new Place();
      place.setId(placeId);
      place.setName("Lugar " + placeId);
      PlanPlace entry = new PlanPlace();
      entry.setId(placeId);
      entry.setPlace(place);
      plan.addPlanPlace(entry);
    }
    return plan;
  }

  private static EditPlanRequest validForm(String name) {
    EditPlanRequest form = new EditPlanRequest();
    form.setName(name);
    form.setEventDate(LocalDate.of(2026, 12, 1));
    form.setTransportMode(TransportMode.WALK);
    form.setIsPublic(true);
    form.getSettings().setHandleRequests(PlanPermission.OWNER);
    form.getSettings().setInviteInternal(PlanPermission.OWNER);
    form.getSettings().setInviteByEmail(PlanPermission.OWNER);
    return form;
  }

  private static BindingResult bindingOf(Object form) {
    return new BeanPropertyBindingResult(form, "planForm");
  }

  private static String toast() {
    FlashMap flash = (FlashMap) RequestContextHolder
      .currentRequestAttributes()
      .getAttribute(DispatcherServlet.OUTPUT_FLASH_MAP_ATTRIBUTE, 0);
    return flash == null ? null : (String) flash.get("successToast");
  }

  private static Authentication admin() {
    return new TestingAuthenticationToken(ADMIN_EMAIL, null);
  }

  /** Lo que el controller le entrego a createAdminPlan. */
  private Plan capturedCreate() {
    ArgumentCaptor<Plan> captor = ArgumentCaptor.forClass(Plan.class);
    verify(planServiceMock).createAdminPlan(captor.capture());
    return captor.getValue();
  }

  /** Lo que el controller le entrego a updateAnyPlan para el plan de la prueba. */
  private Plan capturedUpdate() {
    ArgumentCaptor<Plan> captor = ArgumentCaptor.forClass(Plan.class);
    verify(planServiceMock).updateAnyPlan(eq(PLAN_ID), captor.capture(), eq(ADMIN_EMAIL));
    return captor.getValue();
  }
}
