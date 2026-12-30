package com.valhalla.presentation.plan;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.valhalla.config.ValidationConfig;
import com.valhalla.domain.bookmark.PlanBookmarkService;
import com.valhalla.domain.exception.PlanBannedException;
import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.exception.PlanPastException;
import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDateMove;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.plan.TransportMode;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.planplace.PlanPlaceService;
import com.valhalla.domain.rating.PlanRatingService;
import com.valhalla.domain.rating.RatingSummary;
import com.valhalla.domain.user.User;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.Validator;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

/**
 * Unit tests of {@link PlanController}. The service is mocked; validation runs through a real
 * {@link LocalValidatorFactoryBean} so the {@code @Valid} constraints on {@link PlanRequest} are the
 * ones under test, not a hand-made {@code BindingResult}.
 */
public class PlanControllerTest {

  private static final String OWNER_EMAIL = "dueno@test.com";
  private static final String LIST_VIEW = "pages/plans/list";
  private static final String DETAIL_VIEW = "pages/plans/detail";
  private static final UUID PLAN_ID = UUID.fromString("0192f0a1-0000-7000-8000-000000000007");
  private static final UUID OTHER_PLAN_ID = UUID.fromString("0192f0a1-0000-7000-8000-000000000008");
  private static final UUID MISSING_PLAN_ID = UUID.fromString(
    "00000000-0000-0000-0000-000000000999"
  );
  private static final UUID UNKNOWN_PLAN_ID = UUID.fromString(
    "00000000-0000-0000-0000-000000000404"
  );
  private static final UUID PLACE_ID = UUID.fromString("0192f0a1-0000-7000-8000-000000000001");
  private static final UUID OTHER_PLACE_ID = UUID.fromString(
    "0192f0a1-0000-7000-8000-000000000004"
  );
  private static final UUID ENTRY_ID = UUID.fromString("0192f0a1-0000-7000-8000-000000000005");
  private static final UUID JOIN_REQUEST_ID = UUID.fromString(
    "0192f0a1-0000-7000-8000-000000000010"
  );

  private static final Validator VALIDATOR = localValidator();

  @Test
  public void detailMutationsAndJoiningEmitSuccessToasts() {
    var request = new org.springframework.mock.web.MockHttpServletRequest();
    var flash = new org.springframework.web.servlet.FlashMap();
    request.setAttribute(
      org.springframework.web.servlet.DispatcherServlet.OUTPUT_FLASH_MAP_ATTRIBUTE,
      flash
    );
    org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
      new org.springframework.web.context.request.ServletRequestAttributes(request)
    );
    try {
      when(planServiceMock.clonePlan(PLAN_ID, OWNER_EMAIL))
        .thenReturn(plan(OTHER_PLAN_ID, "Copia"));
      Plan shared = plan(PLAN_ID, "Publico");
      shared.setIsPublic(true);
      when(planServiceMock.joinPlan("PUBLIC01", OWNER_EMAIL))
        .thenReturn(new PlanService.JoinResult(shared, true));

      ModelAndView cloned = controller.clonePlan(PLAN_ID, authentication);
      assertThat(cloned.getViewName(), is("redirect:/plans/" + OTHER_PLAN_ID));
      assertThat(
        flash.get("successToast"),
        is("Clonaste el plan. Esta copia es tuya y es privada hasta que la publiques.")
      );

      controller.changeParticipantRole(PLAN_ID, "participant@test.com", "editor", authentication);
      assertThat(flash.get("successToast"), is("Rol actualizado."));

      controller.respondToJoinRequest(PLAN_ID, JOIN_REQUEST_ID, "accept", authentication);
      assertThat(flash.get("successToast"), is("Solicitud aceptada."));

      controller.respondToJoinRequest(PLAN_ID, JOIN_REQUEST_ID, "reject", authentication);
      assertThat(flash.get("successToast"), is("Solicitud rechazada."));

      controller.updateSettings(
        PLAN_ID,
        com.valhalla.domain.plan.PlanPermission.OWNER,
        com.valhalla.domain.plan.PlanPermission.EDITORS,
        com.valhalla.domain.plan.PlanPermission.OWNER,
        authentication
      );
      assertThat(flash.get("successToast"), is("Permisos guardados."));

      UUID invitationId = UUID.fromString("0192f0a1-0000-7000-8000-000000000022");
      ModelAndView cancelled = controller.cancelInvitation(PLAN_ID, invitationId, authentication);
      verify(planServiceMock).cancelInvitation(PLAN_ID, invitationId, OWNER_EMAIL);
      assertThat(cancelled.getViewName(), is("redirect:/plans/" + PLAN_ID));
      assertThat(flash.get("successToast"), is("Invitación cancelada."));

      ModelAndView joined = controller.joinPlan(
        "PUBLIC01",
        false,
        authentication,
        new RedirectAttributesModelMap()
      );

      assertThat(joined.getViewName(), is("redirect:/plans/" + PLAN_ID));
      assertThat(flash.get("successToast"), is("Te uniste al plan."));

      // Quien ya estaba adentro no se sumó recién.
      when(planServiceMock.joinPlan("PUBLIC01", OWNER_EMAIL))
        .thenReturn(new PlanService.JoinResult(shared, false));
      controller.joinPlan("PUBLIC01", true, authentication, new RedirectAttributesModelMap());
      assertThat(flash.get("successToast"), is("Ya participás del plan."));
    } finally {
      org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
    }
  }

  @Test
  public void PET_privateLandingRedirectsAnonymousAndMembers() {
    Plan shared = plan(PLAN_ID, "Privado");
    shared.setIsPublic(false);
    User owner = new User();
    owner.setEmail(OWNER_EMAIL);
    shared.setAdministrator(owner);
    when(planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(shared);
    assertThat(
      controller.showPublicPlan(PLAN_ID, null).getViewName(),
      is("redirect:/auth/login?redirect=/plans/" + PLAN_ID + "/public")
    );
    Authentication ownerSession = petSession(OWNER_EMAIL);
    assertThat(
      controller.showPublicPlan(PLAN_ID, ownerSession).getViewName(),
      is("redirect:/plans/" + PLAN_ID)
    );
  }

  @Test
  public void PET_landingAlwaysShowsSummaryAndPendingState() {
    Plan shared = plan(PLAN_ID, "Privado");
    shared.setIsPublic(false);
    when(planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(shared);
    Authentication visitor = petSession("visitor@test.com");
    ModelAndView landing = controller.showPublicPlan(PLAN_ID, visitor);
    assertThat(landing.getViewName(), is("pages/plans/request"));
    assertThat(landing.getModel().containsKey("summary"), is(true));
    assertThat(landing.getModel().get("requestPending"), is(false));
    User requester = new User();
    requester.setEmail("visitor@test.com");
    shared.getJoinRequests().add(new com.valhalla.domain.plan.PlanJoinRequest(shared, requester));
    ModelAndView pending = controller.showPublicPlan(PLAN_ID, visitor);
    assertThat(pending.getModel().get("requestPending"), is(true));
    assertThat(pending.getModel().containsKey("plan"), is(false));
    PlanController.JoinPlanSummary summary = (PlanController.JoinPlanSummary) pending
      .getModel()
      .get("summary");
    assertThat(summary.name(), is("Privado"));
    assertThat(summary.placeCount(), is(0));
  }

  @Test
  public void PET_requestAndResponseUseAuthenticatedIdentity() {
    ModelAndView request = controller.requestToJoin(PLAN_ID, authentication);
    verify(planServiceMock).requestToJoin(PLAN_ID, OWNER_EMAIL);
    assertThat(request.getViewName(), is("redirect:/plans"));
    ModelAndView response = controller.respondToJoinRequest(
      PLAN_ID,
      JOIN_REQUEST_ID,
      "reject",
      authentication
    );
    verify(planServiceMock).respondToJoinRequest(PLAN_ID, JOIN_REQUEST_ID, "reject", OWNER_EMAIL);
    assertThat(response.getViewName(), is("redirect:/plans/" + PLAN_ID));
  }

  @Test
  public void PET_creationMapsPermissionSelectors() {
    PlanRequest form = new PlanRequest(
      "Permisos",
      "Descripción",
      LocalDate.of(2026, 12, 31),
      false
    );
    form.getSettings().setHandleRequests(com.valhalla.domain.plan.PlanPermission.EDITORS);
    form.getSettings().setInviteInternal(com.valhalla.domain.plan.PlanPermission.OWNER);
    form.getSettings().setInviteByEmail(com.valhalla.domain.plan.PlanPermission.EDITORS);
    ArgumentCaptor<Plan> captor = ArgumentCaptor.forClass(Plan.class);
    when(planServiceMock.createPlan(captor.capture(), eq(OWNER_EMAIL)))
      .thenReturn(plan(PLAN_ID, "Permisos"));
    createPlan(form);
    assertThat(
      captor.getValue().getSettings().getHandleRequests(),
      is(com.valhalla.domain.plan.PlanPermission.EDITORS)
    );
    assertThat(
      captor.getValue().getSettings().getInviteInternal(),
      is(com.valhalla.domain.plan.PlanPermission.OWNER)
    );
    assertThat(
      captor.getValue().getSettings().getInviteByEmail(),
      is(com.valhalla.domain.plan.PlanPermission.EDITORS)
    );
  }

  private Authentication petSession(String email) {
    return new UsernamePasswordAuthenticationToken(
      org.springframework.security.core.userdetails.User
        .withUsername(email)
        .password("unused")
        .roles("USER")
        .build(),
      null
    );
  }

  @Test
  public void PET_failedEmailDisplaysRetryMessage() {
    org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap attributes =
      new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
    org.mockito.Mockito
      .doThrow(new org.springframework.mail.MailSendException("SMTP unavailable"))
      .when(planServiceMock)
      .inviteParticipant(PLAN_ID, "recipient@test.com", "guest", "email", OWNER_EMAIL);
    ModelAndView result = controller.inviteParticipant(
      PLAN_ID,
      "recipient@test.com",
      "guest",
      "email",
      authentication,
      attributes
    );
    assertThat(result.getViewName(), is("redirect:/plans/" + PLAN_ID));
    assertThat(
      attributes.getFlashAttributes().get("invitationError").toString(),
      containsString("SMTP")
    );
    assertThat(attributes.getFlashAttributes().containsKey("invitationSuccess"), is(false));
    assertThat(attributes.getFlashAttributes().get("invitationEmail"), is("recipient@test.com"));
    assertThat(attributes.getFlashAttributes().get("invitationRole"), is("guest"));
    assertThat(attributes.getFlashAttributes().get("invitationChannel"), is("email"));
  }

  private PlanController controller;
  private PlanService planServiceMock;
  private PlanPlaceService planPlaceServiceMock;
  private PlanRatingService planRatingServiceMock;
  private PlanBookmarkService planBookmarkServiceMock;
  private Authentication authentication;

  @BeforeEach
  public void init() {
    this.planServiceMock = mock(PlanService.class);
    this.planPlaceServiceMock = mock(PlanPlaceService.class);
    this.planRatingServiceMock = mock(PlanRatingService.class);
    this.planBookmarkServiceMock = mock(PlanBookmarkService.class);
    this.controller =
      new PlanController(
        this.planServiceMock,
        this.planPlaceServiceMock,
        this.planRatingServiceMock,
        this.planBookmarkServiceMock,
        new PlanDates(java.time.Clock.systemUTC())
      );
    this.authentication = new UsernamePasswordAuthenticationToken(OWNER_EMAIL, null);
    // Sin calificaciones es el default de cualquier plan en los tests de este archivo.
    when(this.planRatingServiceMock.getSummary(any(UUID.class)))
      .thenReturn(new RatingSummary(PLAN_ID, null, 0L));
  }

  @Test
  public void BAN_banParticipantUsesSessionAndConfirmsRedirect() {
    var attributes = new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
    ModelAndView view = controller.banParticipant(
      PLAN_ID,
      "participant@test.com",
      authentication,
      attributes
    );
    verify(planServiceMock).banParticipant(PLAN_ID, "participant@test.com", OWNER_EMAIL);
    assertThat(view.getViewName(), is("redirect:/plans/" + PLAN_ID));
    assertThat(
      attributes.getFlashAttributes().get("participantSuccess").toString(),
      containsString("baneada")
    );
  }

  // --- GET /plans, GET /plans/{id} ---

  @Test
  public void T_PLN_060_listPlans_pideLosPlanesDelEmailAutenticado() {
    // given
    List<Plan> planes = List.of(plan(PLAN_ID, "Viaje a Bariloche"));
    when(this.planServiceMock.getPlansByUserEmail(OWNER_EMAIL)).thenReturn(planes);

    // when
    ModelAndView view = this.controller.listPlans(this.authentication);

    // then
    assertThat(view.getViewName(), is(LIST_VIEW));
    PlanAgenda agenda = (PlanAgenda) view.getModel().get("planAgenda");
    assertThat(agenda.undated(), is(List.of(new PlanAgenda.Card(planes.getFirst(), true))));
    verify(this.planServiceMock, times(1)).getPlansByUserEmail(OWNER_EMAIL);
  }

  @Test
  public void T_PLN_062_showPlan_cargaElPlanDelDueno() {
    // given
    Plan plan = plan(PLAN_ID, "Viaje a Bariloche");
    ownerOpens(plan);

    // when
    ModelAndView view = this.controller.showPlan(PLAN_ID, this.authentication);

    // then
    assertThat(view.getViewName(), is(DETAIL_VIEW));
    assertThat(view.getModel().get("plan"), is(sameInstance(plan)));
    // Sin fecha de plan no hay jornada de referencia para el JS que agrupa por día.
    assertThat(view.getModel().get("planDateIso"), is(nullValue()));
    verify(this.planServiceMock, times(1)).getParticipatingPlan(PLAN_ID, OWNER_EMAIL);

    // La fecha viaja como ISO porque el JS compara strings, no fechas.
    plan.setEventDate(LocalDate.of(2026, 12, 31));
    view = this.controller.showPlan(PLAN_ID, this.authentication);
    assertThat(view.getModel().get("planDateIso"), is(equalTo("2026-12-31")));
  }

  // --- El modelo del detalle expone los valores del seed del preview del horario ---

  @Test
  public void REO_I01_showPlan_exponeLosValoresDelSeedDelPreviewDelHorario() {
    // given: un plan sin la ventana del horario (la forma de un plan viejo) no viaja con hora
    // de inicio, y la ventana y el modo caen a los defaults del planificador
    Plan plan = plan(PLAN_ID, "Preview del reorden");
    ownerOpens(plan);

    // when
    ModelAndView view = this.controller.showPlan(PLAN_ID, this.authentication);

    // then: el espejo JS del planificador necesita los cuatro valores para
    // previsualizar el horario mientras se arrastra; el flag de derivación es el del plan
    assertThat(view.getModel().get("planEventTime"), is(nullValue()));
    assertThat(view.getModel().get("planDayEndTime"), is(equalTo("23:00")));
    assertThat(view.getModel().get("planTransportMode"), is(equalTo("WALK")));
    assertThat(view.getModel().get("planAutoSchedule"), is(true));

    // y con la ventana completa viajan tal cual, las horas formateadas HH:mm igual que el
    // planDateIso viaja ISO, porque el JS no parsea nada más que strings
    plan.setEventDate(LocalDate.of(2026, 12, 31));
    plan.setEventTime(LocalTime.of(9, 30));
    plan.setDayEndTime(LocalTime.of(22, 0));
    plan.setTransportMode(TransportMode.BIKE);
    plan.getSettings().setAutoSchedule(false);
    view = this.controller.showPlan(PLAN_ID, this.authentication);
    assertThat(view.getModel().get("planEventTime"), is(equalTo("09:30")));
    assertThat(view.getModel().get("planDayEndTime"), is(equalTo("22:00")));
    assertThat(view.getModel().get("planTransportMode"), is(equalTo("BIKE")));
    assertThat(view.getModel().get("planAutoSchedule"), is(false));
  }

  // --- Toggle de Guardados en el detalle y en la vista publica ---

  @Test
  public void T_MARK_007a_showPlan_marcaElPlanPublicoYaGuardado() {
    Plan plan = plan(PLAN_ID, "Publico");
    plan.setIsPublic(true);
    ownerOpens(plan);
    when(this.planBookmarkServiceMock.isBookmarked(PLAN_ID, OWNER_EMAIL)).thenReturn(true);

    ModelAndView view = this.controller.showPlan(PLAN_ID, this.authentication);

    assertThat(view.getModel().get("canBookmark"), is(true));
    assertThat(view.getModel().get("isBookmarked"), is(true));
  }

  @Test
  public void T_MARK_007b_showPlan_noOfreceGuardarUnPlanPrivado() {
    Plan plan = plan(PLAN_ID, "Privado");
    ownerOpens(plan);

    ModelAndView view = this.controller.showPlan(PLAN_ID, this.authentication);

    assertThat(view.getModel().get("canBookmark"), is(false));
    assertThat(view.getModel().get("isBookmarked"), is(false));
    verify(this.planBookmarkServiceMock, never()).isBookmarked(any(), any());
  }

  @Test
  public void showPlan_mandaALaVistaPublicaAQuienNoParticipa() {
    Plan plan = plan(PLAN_ID, "Ajeno");
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    for (boolean isPublic : new boolean[] { true, false }) {
      plan.setIsPublic(isPublic);
      assertThat(
        this.controller.showPlan(PLAN_ID, null).getViewName(),
        is("redirect:/plans/" + PLAN_ID + "/public")
      );
      assertThat(
        this.controller.showPlan(PLAN_ID, this.authentication).getViewName(),
        is("redirect:/plans/" + PLAN_ID + "/public")
      );
    }
    verify(this.planServiceMock, never()).getParticipatingPlan(any(), any());
  }

  @Test
  public void showPlan_noMandaALaVistaPublicaAUnBaneado() {
    Plan plan = plan(PLAN_ID, "Ajeno");
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    User banned = new User();
    banned.setEmail(OWNER_EMAIL);
    plan.getBannedUsers().add(banned);
    assertThrows(
      PlanBannedException.class,
      () -> this.controller.showPlan(PLAN_ID, this.authentication)
    );
  }

  @Test
  public void joinPlan_vuelveAlFormularioCuandoElCodigoNoExiste() {
    when(this.planServiceMock.joinPlan("NOEXISTE", OWNER_EMAIL))
      .thenThrow(new PlanNotFoundException());
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

    ModelAndView view = this.controller.joinPlan("NOEXISTE", false, this.authentication, redirect);

    assertThat(view.getViewName(), is("redirect:/plans"));
    assertThat(
      redirect.getFlashAttributes().get("error"),
      is("No encontramos ningún plan con ese código. Revisalo y probá de nuevo.")
    );
    assertThat("nada viaja en la URL", redirect.isEmpty(), is(true));
  }

  @Test
  public void joinPlan_noDisfrazaUnBaneoDeCodigoInexistente() {
    when(this.planServiceMock.joinPlan("BANEADO1", OWNER_EMAIL))
      .thenThrow(new PlanBannedException());

    assertThrows(
      PlanBannedException.class,
      () ->
        this.controller.joinPlan(
            "BANEADO1",
            false,
            this.authentication,
            new RedirectAttributesModelMap()
          )
    );
  }

  /** El código escrito a mano vuelve a su campo con el motivo, sea cual sea. */
  @Test
  public void T_PLN_120_elCodigoEscritoVuelveASuCampoConElMotivo() {
    Map<Class<? extends RuntimeException>, String> reasons = Map.of(
      PlanNotFoundException.class,
      "No encontramos ningún plan con ese código. Revisalo y probá de nuevo.",
      PlanBannedException.class,
      "No podés unirte: ese plan tiene un baneo activo para tu cuenta.",
      PlanPastException.class,
      "Ese plan ya pasó, así que no podés sumarte."
    );
    reasons.forEach((rejection, reason) -> {
      when(this.planServiceMock.joinPlan(" viejo1", OWNER_EMAIL)).thenThrow(rejection);
      RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

      ModelAndView view = this.controller.joinPlan(" viejo1", true, this.authentication, redirect);

      assertThat(view.getViewName(), is("redirect:/plans"));
      assertThat(redirect.getFlashAttributes().get("joinCode"), is(" viejo1"));
      assertThat(redirect.getFlashAttributes().get("joinCodeError"), is(reason));
      assertThat("el motivo va una sola vez", redirect.getFlashAttributes().size(), is(2));
      assertThat("nada viaja en la URL", redirect.isEmpty(), is(true));
      org.mockito.Mockito.reset(this.planServiceMock);
    });
  }

  @Test
  public void T_MARK_007d_showPublicPlan_marcaElGuardadoDelVisitante() {
    Plan plan = plan(PLAN_ID, "Publico");
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);
    when(this.planBookmarkServiceMock.isBookmarked(PLAN_ID, OWNER_EMAIL)).thenReturn(true);
    Authentication visitor = new UsernamePasswordAuthenticationToken(
      new org.springframework.security.core.userdetails.User(
        OWNER_EMAIL,
        "n/a",
        AuthorityUtils.createAuthorityList("ROLE_USER")
      ),
      "n/a"
    );

    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, visitor);

    assertThat(view.getModel().get("canBookmark"), is(true));
    assertThat(view.getModel().get("isBookmarked"), is(true));
  }

  @Test
  public void T_MARK_007e_showPublicPlan_anonimoNoConsultaElEstado() {
    Plan plan = plan(PLAN_ID, "Publico");
    plan.setIsPublic(true);
    Authentication anonymous = new AnonymousAuthenticationToken(
      "key",
      "anonymousUser",
      AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")
    );
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, anonymous);

    assertThat(view.getModel().get("canBookmark"), is(false));
    assertThat(view.getModel().get("isBookmarked"), is(false));
    verify(this.planBookmarkServiceMock, never()).isBookmarked(any(), any());
  }

  @Test
  public void showPlan_ordenaLosParticipantesPorEmailSinModificarElPlan() {
    Plan plan = plan(PLAN_ID, "Participantes");
    User zoe = new User();
    zoe.setEmail("zoe@test.com");
    User ana = new User();
    ana.setEmail("Ana@test.com");
    plan.getParticipants().addAll(List.of(zoe, ana));
    ownerOpens(plan);

    ModelAndView view = this.controller.showPlan(PLAN_ID, this.authentication);

    assertThat(
      view.getModel().get("participantEmails"),
      is(List.of("Ana@test.com", OWNER_EMAIL, "zoe@test.com"))
    );
    assertThat(plan.getParticipants(), is(List.of(zoe, ana)));
  }

  @Test
  public void showPlan_includesOwnerOnceWithoutChangingParticipants() {
    Plan plan = plan(PLAN_ID, "Owner");
    ownerOpens(plan);
    User owner = plan.getAdministrator();
    ModelAndView view = this.controller.showPlan(PLAN_ID, this.authentication);
    assertThat(view.getModel().get("participantEmails"), is(List.of(OWNER_EMAIL)));
    assertThat(plan.getParticipants().isEmpty(), is(true));
    plan.getParticipants().add(owner);
    view = this.controller.showPlan(PLAN_ID, this.authentication);
    assertThat(view.getModel().get("participantEmails"), is(List.of(OWNER_EMAIL)));
  }

  @Test
  public void T_PLN_063_showPlan_propagaPlanNotFoundException() {
    // given
    when(this.planServiceMock.getSharedPlan(eq(MISSING_PLAN_ID), any()))
      .thenThrow(new PlanNotFoundException());

    // when and then
    assertThrows(
      PlanNotFoundException.class,
      () -> this.controller.showPlan(MISSING_PLAN_ID, this.authentication)
    );
  }

  @Test
  public void T_PVP_001_showPublicPlan_retornaLaVistaYElPlanEnElModelo() {
    Plan plan = plan(PLAN_ID, "Viaje publico");
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, this.authentication);

    assertThat(view.getViewName(), is(equalTo("pages/plans/public")));
    assertThat(view.getModel().get("plan"), is(sameInstance(plan)));
    verify(this.planServiceMock, times(1)).getSharedPlan(eq(PLAN_ID), any());
  }

  @Test
  public void T_PVP_002_showPublicPlan_propagaPlanNotFoundException() {
    when(this.planServiceMock.getSharedPlan(eq(MISSING_PLAN_ID), any()))
      .thenThrow(new PlanNotFoundException());

    assertThrows(
      PlanNotFoundException.class,
      () -> this.controller.showPublicPlan(MISSING_PLAN_ID, this.authentication)
    );
  }

  @Test
  public void T_PVP_008_showPublicPlan_conIdInexistentePropagaPlanNotFoundException() {
    // El id que nadie conoce sigue el mismo camino que un plan privado. La
    // distinción real vive en el servicio; acá se prueba que el controller no la filtra.
    when(this.planServiceMock.getSharedPlan(eq(UNKNOWN_PLAN_ID), any()))
      .thenThrow(new PlanNotFoundException());

    assertThrows(
      PlanNotFoundException.class,
      () -> this.controller.showPublicPlan(UNKNOWN_PLAN_ID, this.authentication)
    );
    verify(this.planServiceMock, times(1)).getSharedPlan(eq(UNKNOWN_PLAN_ID), any());
  }

  @Test
  public void T_PVP_009_showPublicPlan_armaElItinerarioEnOrdenSortOrder() {
    // given: la colección viene ordenada por @OrderBy("sortOrder ASC") desde JPA
    Plan plan = plan(PLAN_ID, "Viaje publico");
    plan.addPlanPlace(stop(PLACE_ID, "Aeropuerto", 1));
    plan.addPlanPlace(stop(PLACE_ID, "Centro historico", 2));
    plan.addPlanPlace(stop(PLACE_ID, "Mirador", 3));
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, this.authentication);

    // then
    List<?> stops = (List<?>) view.getModel().get("itineraryPlaces");
    List<String> names = stops
      .stream()
      .map(item -> (String) ((Map<?, ?>) item).get("name"))
      .toList();
    assertThat(names, is(List.of("Aeropuerto", "Centro historico", "Mirador")));
  }

  @Test
  public void T_PVP_010_showPublicPlan_anonimoDejaLosFlagsEnFalsoYSinAtributosDeEdicion() {
    // given: con anonimo el Authentication existe, pero el principal no es un UserDetails
    Plan plan = plan(PLAN_ID, "Viaje publico");
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);
    Authentication anonymous = new AnonymousAuthenticationToken(
      "key",
      "anonymousUser",
      AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")
    );

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, anonymous);

    // then: los CTAs se deciden por estos flags y la vista es read-only
    assertThat(view.getViewName(), is(equalTo("pages/plans/public")));
    assertThat(view.getModel().get("isLogged"), is(false));
    assertThat(view.getModel().get("isParticipant"), is(false));
    assertThat(view.getModel().get("isPlanAdministrator"), is(false));
    assertThat(view.getModel().containsKey("participantEmails"), is(false));
  }

  @Test
  public void T_PVP_011_showPublicPlan_conSesionDeNoParticipanteExponeElShortCode() {
    // given
    Plan plan = plan(PLAN_ID, "Viaje publico");
    plan.setShortCode("ABCD1234");
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);
    // El principal de una sesión real es un UserDetails, no un String (ver currentEmail)
    Authentication visitor = new UsernamePasswordAuthenticationToken(
      new org.springframework.security.core.userdetails.User(
        "visitante@test.com",
        "n/a",
        AuthorityUtils.createAuthorityList("ROLE_USER")
      ),
      null
    );

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, visitor);

    // then: el form de join necesita el código, pero el visitante no es ni admin ni participante
    assertThat(view.getModel().get("isLogged"), is(true));
    assertThat(view.getModel().get("isParticipant"), is(false));
    assertThat(view.getModel().get("isPlanAdministrator"), is(false));
    assertThat(view.getModel().get("shortCode"), is(equalTo("ABCD1234")));
  }

  @Test
  public void T_PVP_012_showPublicPlan_muestraElNombreCompletoDelAdministrador() {
    // given
    Plan plan = plan(PLAN_ID, "Viaje publico");
    User admin = new User();
    admin.setEmail("admin@test.com");
    admin.setFirstName("Ana");
    admin.setLastName("Gomez");
    plan.setAdministrator(admin);
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, this.authentication);

    // then
    assertThat(view.getModel().get("administratorName"), is(equalTo("Ana Gomez")));
  }

  @Test
  public void T_PVP_013_showPublicPlan_administradorSinNombreNoFirmaLaVistaPrevia() {
    // given: el nombre viaja vacío; la vista pública lo escribe "Alguien"
    Plan plan = plan(PLAN_ID, "Viaje publico");
    User admin = new User();
    admin.setEmail("admin@test.com");
    admin.setFirstName("   ");
    admin.setLastName(null);
    plan.setAdministrator(admin);
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, this.authentication);

    // then
    assertThat(view.getModel().get("administratorName"), is(equalTo("")));
    assertThat(view.getModel().get("ogTitle"), is(equalTo("Viaje publico")));
    assertThat(
      view.getModel().get("ogDescription"),
      is(equalTo("Un plan para descubrir en PlanIt."))
    );
  }

  // --- GET /for-you (el feed vive en ForYouControllerTest) ---

  @Test
  public void T_PVP_016_showPublicPlan_exponeElContadorDeParticipantes() {
    // given: dos personas acompanan el plan, mas su administrador (que no es participant)
    Plan plan = plan(PLAN_ID, "Viaje publico");
    User admin = new User();
    admin.setEmail("admin@test.com");
    plan.setAdministrator(admin);
    for (String email : List.of("carla@test.com", "rita@test.com")) {
      User participant = new User();
      participant.setEmail(email);
      plan.getParticipants().add(participant);
    }
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, this.authentication);

    // then: la vista publica cuenta a todos, con quien organiza, y nunca expone la lista ni los
    // emails
    assertThat(view.getModel().get("participantCount"), is(equalTo(3)));
    assertThat(view.getModel().containsKey("participantEmails"), is(false));
  }

  @Test
  public void T_PVP_017_showPublicPlan_exponeLasCoordenadasDeCadaParadaParaElMapa() {
    // given: el unico stop trae lat/lng, que es lo que el mapa del template necesita
    Plan plan = plan(PLAN_ID, "Viaje publico");
    Place place = new Place();
    place.setId(PLACE_ID);
    place.setName("Aeropuerto");
    place.setLatitude(-34.8222);
    place.setLongitude(-58.5358);
    PlanPlace entry = new PlanPlace();
    entry.setId(ENTRY_ID);
    entry.setPlace(place);
    // La parada del slice 4: duración, modo del tramo y el pin del horario viajan al
    // seed para que el detalle dibuje el rango y distinga lo fijado a mano.
    entry.setDurationMinutes(90);
    entry.setTransportModeToNext(TransportMode.BUS);
    entry.setTimePinned(true);
    plan.addPlanPlace(entry);
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, this.authentication);

    // then
    Map<?, ?> stop = (Map<?, ?>) ((List<?>) view.getModel().get("itineraryPlaces")).get(0);
    // The itinerary is inlined into the page's JS: a raw UUID would arrive there as an object
    // with least/mostSignificantBits, so the controller emits the id as a string.
    assertThat(stop.get("entryId"), is(ENTRY_ID.toString()));
    assertThat(stop.get("latitude"), is(equalTo(Double.valueOf(-34.8222))));
    assertThat(stop.get("longitude"), is(equalTo(Double.valueOf(-58.5358))));
    assertThat(stop.get("durationMinutes"), is(equalTo(90)));
    assertThat(stop.get("transportModeToNext"), is(equalTo("BUS")));
    assertThat(stop.get("timePinned"), is(true));
  }

  @Test
  public void T_PVP_018_showPublicPlan_exponeElRecorridoPorDiaConSusTraslados() {
    // given: dos paradas un dia y otra al siguiente
    LocalDate firstDay = LocalDate.of(2026, 12, 31);
    Plan plan = plan(PLAN_ID, "Viaje publico");
    plan.addPlanPlace(visit(firstDay, LocalTime.of(10, 0)));
    plan.addPlanPlace(visit(firstDay, LocalTime.of(11, 45)));
    plan.addPlanPlace(visit(firstDay.plusDays(1), LocalTime.of(10, 0)));
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, this.authentication);

    // then: los mismos dias que imprime la hoja, y cada parada encuentra su ficha por el numero
    assertThat(view.getModel().get("printDays"), is(equalTo(PrintSheet.of(plan).days())));
    assertThat(PrintSheet.of(plan).days().get(1).stops().get(0).number(), is(equalTo(3)));
    assertThat((List<?>) view.getModel().get("itineraryPlaces"), hasSize(3));
  }

  private static PlanPlace visit(LocalDate date, LocalTime time) {
    PlanPlace entry = new PlanPlace();
    entry.setPlace(new Place());
    entry.setVisitDate(date);
    entry.setVisitTime(time);
    entry.setDurationMinutes(90);
    return entry;
  }

  // --- GET /for-you: el feed se mudo a ForYouController (/for-you, con y sin sesion) ---

  // --- POST /plans ---
  @Test
  public void T_PLN_064_createPlan_conErroresVuelveAExploreConElBorradorYSinTocarElServicio() {
    // given
    PlanRequest form = new PlanRequest("   ", null, null, null);
    BeanPropertyBindingResult errors = errorsOf(form);

    // when
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
    ModelAndView view =
      this.controller.createPlan(
          form,
          errors,
          Map.of("name", "   ", "places[0].description", "Una nota", "_csrf", "token"),
          City.BUENOS_AIRES,
          this.authentication,
          redirect
        );

    // then: sin formulario standalone, un POST inválido vuelve a /explore con lo que se mandó
    assertThat(view.getViewName(), is(equalTo("redirect:/explore")));
    Map<?, ?> draft = (Map<?, ?>) redirect.getFlashAttributes().get("planDraft");
    assertThat(
      draft.get("fields"),
      is(equalTo(Map.of("name", "   ", "places[0].description", "Una nota")))
    );
    assertThat(draft.get("message"), is(equalTo("El nombre del plan es obligatorio")));
    assertThat(fieldNames(errors), hasItem("name"));
    verify(this.planServiceMock, never()).createPlan(any(Plan.class), anyString());
  }

  @Test
  public void createPlanConVariosErroresSenalaElPrimeroDelFormulario() {
    // given: la validación no garantiza el orden en que entrega los errores
    PlanRequest form = new PlanRequest("   ", null, null, null);
    BeanPropertyBindingResult errors = new BeanPropertyBindingResult(form, "plan");
    errors.rejectValue("eventDate", "NotNull", "La fecha del plan es obligatoria");
    errors.rejectValue("name", "NotBlank", "El nombre del plan es obligatorio");
    Map<String, String> submitted = new LinkedHashMap<>();
    submitted.put("name", "   ");
    submitted.put("eventDate", "");

    // when
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
    this.controller.createPlan(
        form,
        errors,
        submitted,
        City.BUENOS_AIRES,
        this.authentication,
        redirect
      );

    // then
    Map<?, ?> draft = (Map<?, ?>) redirect.getFlashAttributes().get("planDraft");
    assertThat(draft.get("field"), is(equalTo("name")));
    assertThat(draft.get("message"), is(equalTo("El nombre del plan es obligatorio")));
  }

  @Test
  public void T_PLN_065_createPlan_validoRedirigeAlDetalleDelPlanCreado() {
    // given
    PlanRequest form = new PlanRequest(
      "Viaje a Bariloche",
      "Un viaje largo",
      LocalDate.of(2026, 12, 31),
      true
    );
    ArgumentCaptor<Plan> captor = ArgumentCaptor.forClass(Plan.class);
    when(this.planServiceMock.createPlan(captor.capture(), eq(OWNER_EMAIL)))
      .thenReturn(plan(PLAN_ID, "Viaje a Bariloche"));

    // when
    ModelAndView view = createPlan(form);

    // then
    assertThat(view.getViewName(), is(equalTo("redirect:/plans/" + PLAN_ID)));
    assertThat(captor.getValue().getName(), is(equalTo("Viaje a Bariloche")));
    assertThat(captor.getValue().getDescription(), is(equalTo("Un viaje largo")));
    assertThat(captor.getValue().getEventDate(), is(equalTo(LocalDate.of(2026, 12, 31))));
    assertThat(captor.getValue().getIsPublic(), is(true));
    // El form no manda ventana ni modo: el plan nace con los defaults del planificador.
    assertThat(captor.getValue().getDayEndTime(), is(equalTo(LocalTime.of(23, 0))));
    assertThat(captor.getValue().getTransportMode(), is(TransportMode.WALK));
    // The form is not the owner of id, shortCode or administrator, so the DTO must carry none.
    assertThat(captor.getValue().getId(), is(nullValue()));
    assertThat(captor.getValue().getShortCode(), is(nullValue()));
    assertThat(captor.getValue().getAdministrator(), is(nullValue()));
    verify(this.planServiceMock, times(1)).createPlan(any(Plan.class), eq(OWNER_EMAIL));
  }

  // --- PUT /plans/{id} ---

  @Test
  public void T_PLN_067_createPlan_mapeaLosLugaresEnOrdenYSaltaLasFilasVacias() {
    // given: el orden del form es el del itinerario, y cada fila trae su modo de traslado
    PlanRequest form = new PlanRequest("Viaje", null, LocalDate.of(2026, 12, 1), false);
    form.setDayEndTime(LocalTime.of(21, 0));
    form.setTransportMode(TransportMode.CAR);
    form.setPlaces(
      List.of(
        new PlanPlaceRequest(OTHER_PLACE_ID, "primero", TransportMode.BIKE),
        new PlanPlaceRequest(null, null, null),
        new PlanPlaceRequest(OTHER_PLACE_ID, "otra vez", null)
      )
    );
    ArgumentCaptor<Plan> captor = ArgumentCaptor.forClass(Plan.class);
    when(this.planServiceMock.createPlan(captor.capture(), eq(OWNER_EMAIL)))
      .thenReturn(plan(PLAN_ID, "Viaje"));

    // when
    createPlan(form);

    // then
    List<PlanPlace> entries = captor.getValue().getPlanPlaces();
    assertThat(entries.size(), is(2));
    assertThat(entries.get(0).getPlace().getId(), is(OTHER_PLACE_ID));
    assertThat(entries.get(0).getSortOrder(), is(1));
    assertThat(entries.get(0).getDescription(), is(equalTo("primero")));
    assertThat(entries.get(0).getTransportModeToNext(), is(TransportMode.BIKE));
    // La fila ya no acepta fecha ni hora; el horario lo deriva el servicio.
    assertThat(entries.get(0).getVisitDate(), is(nullValue()));
    assertThat(entries.get(0).getVisitTime(), is(nullValue()));
    assertThat(entries.get(1).getPlace().getId(), is(OTHER_PLACE_ID));
    assertThat(entries.get(1).getSortOrder(), is(2));
    assertThat(entries.get(1).getPlan(), is(sameInstance(captor.getValue())));
    // el form sí manda la ventana y el modo: viajan tal cual al plan
    assertThat(captor.getValue().getDayEndTime(), is(equalTo(LocalTime.of(21, 0))));
    assertThat(captor.getValue().getTransportMode(), is(TransportMode.CAR));
  }

  // --- PUT /plans/{id} ---

  @Test
  public void T_PLN_066_updatePlan_conErroresVuelveAMostrarLoQueSeMando() {
    // given
    Plan saved = plan(PLAN_ID, "Nombre guardado");
    ownerOpens(saved);
    PlanRequest form = new PlanRequest("   ", "Descripción nueva", null, null);
    BeanPropertyBindingResult errors = errorsOf(form);

    // when
    ModelAndView view = this.controller.updatePlan(PLAN_ID, form, errors, this.authentication);

    // then: el detalle se dibuja con el form rechazado y sus errores, no con lo guardado
    assertThat(view.getViewName(), is(equalTo("pages/plans/detail")));
    assertThat(view.getModel().get("planForm"), is(sameInstance(form)));
    assertThat(
      view.getModel().get(BindingResult.MODEL_KEY_PREFIX + "planForm"),
      is(sameInstance(errors))
    );
    assertThat(view.getModel().get("plan"), is(sameInstance(saved)));
    assertThat(fieldNames(errors), hasItem("name"));
    verify(this.planServiceMock, never()).updatePlan(any(), any(Plan.class), anyString());
  }

  @Test
  public void T_PLN_067_updatePlan_validoRedirigeAlDetalle() {
    // given
    PlanRequest form = new PlanRequest("Nombre nuevo", null, null, null);
    ArgumentCaptor<Plan> captor = ArgumentCaptor.forClass(Plan.class);
    when(this.planServiceMock.updatePlan(eq(PLAN_ID), captor.capture(), eq(OWNER_EMAIL)))
      .thenReturn(PlanDateMove.NONE);

    // when
    ModelAndView view =
      this.controller.updatePlan(PLAN_ID, form, noErrors(form), this.authentication);

    // then
    assertThat(view.getViewName(), is(equalTo("redirect:/plans/" + PLAN_ID)));
    assertThat(captor.getValue().getName(), is(equalTo("Nombre nuevo")));
    assertThat(captor.getValue().getId(), is(nullValue()));
    verify(this.planServiceMock, times(1))
      .updatePlan(eq(PLAN_ID), any(Plan.class), eq(OWNER_EMAIL));
  }

  // --- DELETE /plans/{id} ---

  @Test
  public void T_PLN_068_deletePlan_borraElIdDelPathYRedirigeAlListado() {
    // when
    ModelAndView view = this.controller.deletePlan(PLAN_ID, this.authentication);

    // then
    assertThat(view.getViewName(), is(equalTo("redirect:/plans")));
    verify(this.planServiceMock, times(1)).deleteOwnedPlan(PLAN_ID, OWNER_EMAIL);
  }

  // --- POST /plans/{id}/clone ---

  @Test
  public void T_PLN_069_clonePlan_redirigeAlDetalleDeLaCopia() {
    // given
    Plan copy = plan(OTHER_PLAN_ID, "Viaje a Bariloche");
    when(this.planServiceMock.clonePlan(PLAN_ID, OWNER_EMAIL)).thenReturn(copy);

    // when
    ModelAndView view = this.controller.clonePlan(PLAN_ID, this.authentication);

    // then
    assertThat(view.getViewName(), is(equalTo("redirect:/plans/" + copy.getId())));
    verify(this.planServiceMock, times(1)).clonePlan(PLAN_ID, OWNER_EMAIL);
  }

  @Test
  public void T_PLN_069b_clonePlan_tomaElEmailDeLaSesionYNoUnDuenoDelForm() {
    // given: the cloner travels in the session; the endpoint takes no form body at all
    Authentication clonerSession = new UsernamePasswordAuthenticationToken("cloner@test.com", null);
    Plan copy = plan(OTHER_PLAN_ID, "Copia");
    when(this.planServiceMock.clonePlan(PLAN_ID, "cloner@test.com")).thenReturn(copy);

    // when
    ModelAndView view = this.controller.clonePlan(PLAN_ID, clonerSession);

    // then
    assertThat(view.getViewName(), is(equalTo("redirect:/plans/" + copy.getId())));
    verify(this.planServiceMock, times(1)).clonePlan(PLAN_ID, "cloner@test.com");
  }

  // --- POST /plans/{id}/ratings ---

  @Test
  public void T_CAL_010_showPublicPlan_exponeElPromedioLaCantidadYLaCalificacionPropia() {
    // given
    Plan plan = plan(PLAN_ID, "Viaje publico");
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);
    // El principal de una sesion real es un UserDetails, no un String (ver currentEmail)
    Authentication visitor = new UsernamePasswordAuthenticationToken(
      new org.springframework.security.core.userdetails.User(
        "visitante@test.com",
        "n/a",
        AuthorityUtils.createAuthorityList("ROLE_USER")
      ),
      null
    );
    when(this.planRatingServiceMock.getSummary(PLAN_ID))
      .thenReturn(new RatingSummary(PLAN_ID, 4.25, 3L));
    when(this.planRatingServiceMock.getMyRating(PLAN_ID, "visitante@test.com")).thenReturn(4);

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, visitor);

    // then: promedio redondeado a un decimal, count y autoría interna
    assertThat(view.getModel().get("ratingAverage"), is(equalTo(4.3)));
    assertThat(view.getModel().get("ratingCount"), is(equalTo(3L)));
    assertThat(view.getModel().get("myRating"), is(equalTo(4)));
  }

  @Test
  public void T_CAL_010b_showPublicPlan_sinCalificacionesDejaPromedioNullYCountCero() {
    // given
    Plan plan = plan(PLAN_ID, "Viaje publico");
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, this.authentication);

    // then: la vista muestra "Todavía sin calificaciones"
    assertThat(view.getModel().get("ratingAverage"), is(nullValue()));
    assertThat(view.getModel().get("ratingCount"), is(equalTo(0L)));
  }

  @Test
  public void T_CAL_010c_showPublicPlan_anonimoNoTieneCalificacionPropia() {
    // given: el anonimo ve el indicador pero nunca un widget de voto
    Plan plan = plan(PLAN_ID, "Viaje publico");
    plan.setIsPublic(true);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);
    Authentication anonymous = new AnonymousAuthenticationToken(
      "key",
      "anonymousUser",
      AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")
    );

    // when
    ModelAndView view = this.controller.showPublicPlan(PLAN_ID, anonymous);

    // then
    assertThat(view.getModel().get("myRating"), is(nullValue()));
  }

  @Test
  public void T_CAL_011_ratePlan_calificaConElEmailDeLaSesionYVuelveALaVistaPublica() {
    // given
    RatingRequest form = new RatingRequest(4);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any()))
      .thenReturn(plan(PLAN_ID, "Viaje publico"));

    // when
    ModelAndView view =
      this.controller.ratePlan(
          PLAN_ID,
          form,
          noErrors(form),
          this.authentication,
          new RedirectAttributesModelMap()
        );

    // then
    assertThat(
      view.getViewName(),
      is(equalTo("redirect:/plans/" + PLAN_ID + "/public#rating-saved"))
    );
    verify(this.planRatingServiceMock, times(1)).rate(PLAN_ID, OWNER_EMAIL, 4);
  }

  /** La confirmación dice qué quedó guardado y si cambió algo. */
  @Test
  public void T_CAL_024_ratePlan_confirmaLoGuardado() {
    assertThat(savedAfterVoting(null, 4), is("Guardamos tu calificación: 4 estrellas."));
    assertThat(savedAfterVoting(null, 1), is("Guardamos tu calificación: 1 estrella."));
    assertThat(savedAfterVoting(4, 3), is("Cambiaste tu calificación a 3 estrellas."));
    assertThat(savedAfterVoting(4, 1), is("Cambiaste tu calificación a 1 estrella."));
    assertThat(savedAfterVoting(3, 3), is("Guardamos tu calificación: 3 estrellas."));
  }

  private Object savedAfterVoting(Integer previous, int score) {
    when(this.planRatingServiceMock.getMyRating(PLAN_ID, OWNER_EMAIL)).thenReturn(previous);
    RatingRequest form = new RatingRequest(score);
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
    this.controller.ratePlan(PLAN_ID, form, noErrors(form), this.authentication, redirect);
    return redirect.getFlashAttributes().get("ratingSaved");
  }

  @Test
  public void T_CAL_011b_ratePlan_conScoreInvalidoNoTocaElServicioYVuelveALaVistaPublica() {
    // given: tampering con el form (radio no permite score fuera de 1..5)
    RatingRequest form = new RatingRequest(7);
    BeanPropertyBindingResult errors = errorsOf(form);

    // when
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
    ModelAndView view =
      this.controller.ratePlan(PLAN_ID, form, errors, this.authentication, redirect);

    // then
    assertThat(view.getViewName(), is(equalTo("redirect:/plans/" + PLAN_ID + "/public")));
    assertThat(fieldNames(errors), hasItem("score"));
    assertThat("sin voto no hay nada que confirmar", redirect.getFlashAttributes().size(), is(0));
    verify(this.planRatingServiceMock, never()).rate(any(UUID.class), anyString(), anyInt());
  }

  @Test
  public void showPlan_esRobustoAnteParadasNulas() {
    Plan plan = plan(PLAN_ID, "Sorpresa");
    plan.setIsPublic(true);
    // Un elemento nulo fuerza placeView(null) y hace fallar PrintSheet/ItinerarySummary,
    // cubriendo los caminos defensivos (la vista debe renderizar igual).
    plan.getPlanPlaces().add(null);

    ownerOpens(plan);
    ModelAndView detail = this.controller.showPlan(PLAN_ID, this.authentication);
    assertThat(detail.getViewName(), is(DETAIL_VIEW));
    assertThat(detail.getModel().get("printDays"), is(equalTo(java.util.Collections.emptyList())));
    assertThat(detail.getModel().get("itinerarySummary"), is(nullValue()));
  }

  @Test
  public void renamePlan_actualizaNombreConElUsuarioDeLaSesion() {
    controller.renamePlan(PLAN_ID, "Nuevo nombre", authentication);

    verify(planServiceMock).updatePlanName(PLAN_ID, "Nuevo nombre", OWNER_EMAIL);
  }

  // --- helpers ---

  private static LocalValidatorFactoryBean localValidator() {
    LocalValidatorFactoryBean factoryBean = new ValidationConfig().validator();
    factoryBean.afterPropertiesSet();
    return factoryBean;
  }

  private ModelAndView createPlan(PlanRequest form) {
    return this.controller.createPlan(
        form,
        noErrors(form),
        Map.of(),
        City.BUENOS_AIRES,
        this.authentication,
        new RedirectAttributesModelMap()
      );
  }

  private static BeanPropertyBindingResult noErrors(Object target) {
    return new BeanPropertyBindingResult(target, "target");
  }

  private static BeanPropertyBindingResult errorsOf(Object target) {
    BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(target, "target");
    VALIDATOR.validate(target, bindingResult);
    return bindingResult;
  }

  private static Set<String> fieldNames(BeanPropertyBindingResult bindingResult) {
    return bindingResult
      .getFieldErrors()
      .stream()
      .map(FieldError::getField)
      .collect(Collectors.toSet());
  }

  /** El plan es de {@link #OWNER_EMAIL}: el detalle solo se le muestra a quien participa. */
  private void ownerOpens(Plan plan) {
    User owner = new User();
    owner.setEmail(OWNER_EMAIL);
    plan.setAdministrator(owner);
    when(this.planServiceMock.getSharedPlan(eq(PLAN_ID), any())).thenReturn(plan);
    when(this.planServiceMock.getParticipatingPlan(PLAN_ID, OWNER_EMAIL)).thenReturn(plan);
  }

  private Plan plan(UUID id, String name) {
    Plan plan = new Plan();
    plan.setId(id);
    plan.setName(name);
    return plan;
  }

  private static PlanPlace stop(UUID placeId, String placeName, int sortOrder) {
    Place place = new Place();
    place.setId(placeId);
    place.setName(placeName);
    PlanPlace entry = new PlanPlace();
    entry.setPlace(place);
    entry.setSortOrder(sortOrder);
    return entry;
  }
}
