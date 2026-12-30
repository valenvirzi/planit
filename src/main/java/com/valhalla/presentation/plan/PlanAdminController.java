package com.valhalla.presentation.plan;

import static com.valhalla.presentation.shared.SuccessRedirects.confirmed;

import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.exception.VisitDurationOutOfRangeException;
import com.valhalla.domain.place.City;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDateMove;
import com.valhalla.domain.plan.PlanPermission;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.plan.PlanSettings;
import com.valhalla.domain.plan.TransportMode;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.planplace.PlanPlaceService;
import com.valhalla.domain.planplace.PlanPlaceUpdate;
import com.valhalla.domain.user.User;
import com.valhalla.language.Texts;
import com.valhalla.presentation.shared.AdminList;
import com.valhalla.presentation.shared.ListReturn;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * ABM de planes bajo /admin/plans, espejo de {@code PlaceAdminController}: listado, alta a
 * nombre del usuario sistema, edicion de cualquier plan, activar/desactivar y baja. El detalle es
 * de solo lectura; participantes, lugares y settings se gestionan en el edit. La desactivacion
 * oculta el plan de los listados publicos pero conserva el acceso
 * de sus participantes.
 */
@Controller
@RequestMapping("/admin/plans")
public class PlanAdminController {

  private static final String VIEW_PLANS = "pages/admin/plans";
  private static final String VIEW_PLAN_FORM = "pages/admin/plan-form";
  private static final String VIEW_PLAN_DETAIL = "pages/admin/plan-detail";
  private static final String PLANS = "/admin/plans";
  private static final String REDIRECT_PLANS = "redirect:" + PLANS;
  private static final String REDIRECT_PLAN_DETAIL = "redirect:/admin/plans/";
  // Las operaciones de edicion vuelven al edit para seguir editando sin navegar.
  private static final String REDIRECT_PLAN_EDIT = "redirect:/admin/plans/";
  private static final String EDIT_SUFFIX = "/edit";
  private static final String ATTR_PLAN_FORM = "planForm";
  private static final String ATTR_PLAN_ID = "planId";
  private static final String ATTR_IS_EDIT = "isEdit";
  private static final String ATTR_PLAN = "plan";
  private static final String ATTR_PLAN_PLACE_IDS = "planPlaceIds";
  private static final String ATTR_TRANSPORT_LABELS = "transportLabels";
  private static final String ATTR_PERMISSION_LABELS = "permissionLabels";
  private static final String ATTR_DEFAULT_SETTINGS = "defaultPlanSettings";
  private static final String ATTR_TODAY = "today";
  private static final String ATTR_ERROR = "error";
  private static final String ATTR_REJECTED_STOP = "rejectedStop";
  private static final String ATTR_STOP_ERROR = "stopError";
  private static final String ATTR_INVITATION_ERROR = "invitationError";

  private final PlanService planService;
  private final PlanPlaceService planPlaceService;
  private final Clock clock;

  @Autowired
  public PlanAdminController(
    PlanService planService,
    PlanPlaceService planPlaceService,
    Clock clock
  ) {
    this.planService = planService;
    this.planPlaceService = planPlaceService;
    this.clock = clock;
  }

  /** De dónde se vino, para que las vistas lo reenvíen; en el listado lo pisa su propia query. */
  @ModelAttribute(ListReturn.PARAM)
  String from(@RequestParam(name = ListReturn.PARAM, required = false) String from) {
    return ListReturn.valid(from);
  }

  /** Los filtros se leen de forma tolerante, uno desconocido no filtra. */
  @GetMapping
  public ModelAndView listPlans(
    @RequestParam(name = "q", required = false) String query,
    @RequestParam(required = false) String visibility,
    @RequestParam(required = false) String status,
    @RequestParam(required = false) String page
  ) {
    Boolean isPublic = AdminList.flag(visibility, "public", "private");
    Boolean active = AdminList.flag(status, "active", "inactive");
    Map<String, String> filters = new LinkedHashMap<>();
    filters.put("q", query);
    filters.put("visibility", isPublic == null ? null : visibility);
    filters.put("status", active == null ? null : status);
    AdminList<Plan> list = new AdminList<>(
      PLANS,
      filters,
      planService.search(query, isPublic, active, AdminList.pageNumber(page), AdminList.PAGE_SIZE)
    );
    Map<String, Object> model = new ModelMap();
    model.put("list", list);
    model.put(ListReturn.PARAM, list.from());
    model.put(
      "participantCounts",
      list
        .items()
        .stream()
        .collect(Collectors.toMap(Plan::getId, PlanAdminController::participantCount))
    );
    return new ModelAndView(VIEW_PLANS, model);
  }

  /** El alta usa los mismos tres pasos que el usuario, a nombre del usuario sistema. */
  @GetMapping("/new")
  public ModelAndView showNewPlanForm(City visitorCity) {
    EditPlanRequest form = new EditPlanRequest();
    form.setCity(visitorCity);
    return new ModelAndView(VIEW_PLAN_FORM, newFormModel(form, null));
  }

  /**
   * El alta pasa por el mismo camino que el usuario ({@link PlanController#toPlan})
   * para que los lugares y el horario se deriven igual. El dueño lo decide el servicio.
   */
  @PostMapping
  public ModelAndView createPlan(
    @Valid @ModelAttribute(ATTR_PLAN_FORM) EditPlanRequest planForm,
    BindingResult bindingResult,
    @RequestParam(defaultValue = "false") boolean autoSchedule,
    City visitorCity
  ) {
    if (planForm.getCity() == null) {
      planForm.setCity(visitorCity);
    }
    if (bindingResult.hasErrors()) {
      return renderFormWithError(planForm, false, firstError(bindingResult), null);
    }
    Plan draft = toPlan(planForm);
    draft.setCity(planForm.getCity());
    PlanSettings settings = planForm.getSettings();
    draft.getSettings().setHandleRequests(settings.getHandleRequests());
    draft.getSettings().setInviteInternal(settings.getInviteInternal());
    draft.getSettings().setInviteByEmail(settings.getInviteByEmail());
    draft.getSettings().setAutoSchedule(autoSchedule);
    Plan created = planService.createAdminPlan(draft);
    return confirmed(REDIRECT_PLAN_DETAIL + created.getId(), Texts.get("plan-form.admin.created"));
  }

  @GetMapping("/{id}/edit")
  public ModelAndView showEditPlanForm(@PathVariable UUID id) {
    Plan plan = planService.getAnyPlan(id);
    EditPlanRequest form = new EditPlanRequest();
    form.setName(plan.getName());
    form.setDescription(plan.getDescription());
    form.setEventDate(plan.getEventDate());
    form.setEventTime(plan.getEventTime());
    form.setTransportMode(plan.getTransportMode());
    form.setIsPublic(plan.getIsPublic());
    form.setActive(plan.getActive());
    return new ModelAndView(VIEW_PLAN_FORM, editFormModel(form, plan));
  }

  @PostMapping("/{id}")
  public ModelAndView updatePlan(
    @PathVariable UUID id,
    @Valid @ModelAttribute(ATTR_PLAN_FORM) EditPlanRequest planForm,
    BindingResult bindingResult,
    Authentication authentication
  ) {
    if (bindingResult.hasErrors()) {
      return renderFormWithError(planForm, true, firstError(bindingResult), id);
    }
    Plan changes;
    try {
      changes = toPlan(planForm);
    } catch (IllegalArgumentException exception) {
      return renderFormWithError(planForm, true, exception.getMessage(), id);
    }
    PlanDateMove move = planService.updateAnyPlan(id, changes, authentication.getName());
    return confirmed(
      editOf(id),
      PlanDateMoveNotice.after(Texts.get("plan-form.admin.updated"), move)
    );
  }

  /** Alterna el estado y vuelve al listado con el resultado como toast. */
  @PostMapping("/{id}/toggle-active")
  public ModelAndView toggleActive(
    @PathVariable UUID id,
    @RequestParam boolean active,
    @RequestParam(required = false) String reason,
    Authentication authentication
  ) {
    try {
      planService.togglePlanActive(id, active, reason, authentication.getName());
    } catch (IllegalArgumentException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
    }
    return confirmed(
      ListReturn.to(REDIRECT_PLANS),
      Texts.get(active ? "plan-form.admin.activated" : "plan-form.admin.deactivated")
    );
  }

  @RequestMapping(value = "/{id}/delete", method = { RequestMethod.POST, RequestMethod.DELETE })
  public ModelAndView deletePlan(@PathVariable UUID id) {
    planService.deleteAnyPlan(id);
    return confirmed(ListReturn.to(REDIRECT_PLANS), Texts.get("plan-form.admin.deleted"));
  }

  /** Solo lectura: el detalle no tiene formularios, la edicion vive en el edit. */
  @GetMapping("/{id}")
  public ModelAndView showPlanDetail(@PathVariable UUID id) {
    Plan plan = planService.getAnyPlan(id);
    Map<String, Object> model = new ModelMap();
    // getAnyPlan calienta participantes, editores y lugares dentro de su transaccion.
    model.put(ATTR_PLAN, plan);
    model.put("legMinutes", legMinutes(plan));
    model.put(ATTR_TRANSPORT_LABELS, transportLabels());
    model.put(ATTR_PERMISSION_LABELS, permissionLabels());
    return new ModelAndView(VIEW_PLAN_DETAIL, model);
  }

  @PostMapping("/{id}/participants/role")
  public ModelAndView changeParticipantRole(
    @PathVariable UUID id,
    @RequestParam String participantEmail,
    @RequestParam String role
  ) {
    planService.changeParticipantRoleAny(id, participantEmail, role);
    return confirmed(editOf(id), Texts.get("plan-form.admin.role-updated"));
  }

  @PostMapping("/{id}/participants/remove")
  public ModelAndView removeParticipant(
    @PathVariable UUID id,
    @RequestParam String participantEmail,
    Authentication authentication
  ) {
    planService.removeParticipantAny(id, participantEmail, authentication.getName());
    return confirmed(editOf(id), Texts.get("plan-form.admin.participant-removed"));
  }

  /**
   * Invitacion desde el edit. Actua con la autoridad del dueño del plan; los rechazos de
   * negocio (ya es participante, baneado, correo inexistente) vuelven como aviso en el edit.
   */
  @PostMapping("/{id}/participants/invite")
  public ModelAndView inviteParticipant(
    @PathVariable UUID id,
    @RequestParam String participantEmail,
    @RequestParam(defaultValue = "guest") String role,
    RedirectAttributes redirectAttributes
  ) {
    try {
      planService.inviteParticipantAny(id, participantEmail, role);
      return confirmed(editOf(id), Texts.get("plan-form.admin.invitation-sent"));
    } catch (IllegalArgumentException exception) {
      redirectAttributes.addFlashAttribute(ATTR_INVITATION_ERROR, exception.getMessage());
      redirectAttributes.addFlashAttribute("invitedEmail", participantEmail);
      redirectAttributes.addFlashAttribute("invitedRole", role);
      return new ModelAndView(editOf(id));
    }
  }

  /** Los cuatro settings del plan, con autoSchedule incluido. */
  @PostMapping("/{id}/settings")
  public ModelAndView updateSettings(
    @PathVariable UUID id,
    @RequestParam PlanPermission handleRequests,
    @RequestParam PlanPermission inviteInternal,
    @RequestParam PlanPermission inviteByEmail,
    @RequestParam(defaultValue = "false") boolean autoSchedule
  ) {
    planService.updateAnySettings(id, handleRequests, inviteInternal, inviteByEmail, autoSchedule);
    return confirmed(editOf(id), Texts.get("plan-form.admin.settings-saved"));
  }

  @RequestMapping(
    value = "/{id}/places/{placeId}/delete",
    method = { RequestMethod.POST, RequestMethod.DELETE }
  )
  public ModelAndView removePlace(@PathVariable UUID id, @PathVariable UUID placeId) {
    Plan plan = planService.getAnyPlan(id);
    planPlaceService.removePlaceFromPlan(id, placeId, ownerEmail(plan));
    return confirmed(editOf(id), Texts.get("plan-form.admin.place-removed"));
  }

  /** Alta de lugar desde el mapa del edit (el picker postea el id del catalogo). */
  @PostMapping("/{id}/places/add")
  public ModelAndView addPlace(@PathVariable UUID id, @RequestParam UUID placeId) {
    Plan plan = planService.getAnyPlan(id);
    planPlaceService.addPlaceToPlan(id, placeId, ownerEmail(plan));
    return confirmed(editOf(id), Texts.get("plan-form.admin.place-added"));
  }

  @PostMapping("/{id}/places/{placeId}/move-up")
  public ModelAndView movePlaceUp(@PathVariable UUID id, @PathVariable UUID placeId) {
    return movePlace(id, placeId, -1);
  }

  @PostMapping("/{id}/places/{placeId}/move-down")
  public ModelAndView movePlaceDown(@PathVariable UUID id, @PathVariable UUID placeId) {
    return movePlace(id, placeId, 1);
  }

  /**
   * Guardado por fila del itinerario: duracion, horario fijado, modo y minutos del tramo hacia la
   * siguiente. Los campos son opcionales (el input vacio llega como cadena vacia y se convierte en
   * null): null significa "dejalo como esta / que lo derive el planificador".
   */
  @PostMapping("/{id}/places/{placeId}/update")
  public ModelAndView updatePlaceEntry(
    @PathVariable UUID id,
    @PathVariable UUID placeId,
    @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate visitDate,
    @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime visitTime,
    @RequestParam(required = false) Integer durationMinutes,
    @RequestParam(required = false) TransportMode transportModeToNext,
    @RequestParam(required = false) Integer travelMinutesToNext,
    RedirectAttributes redirectAttributes
  ) {
    Plan plan = planService.getAnyPlan(id);
    PlanPlaceUpdate changes = new PlanPlaceUpdate(
      durationMinutes,
      visitDate,
      visitTime,
      transportModeToNext,
      travelMinutesToNext
    );
    try {
      planPlaceService.updatePlanPlace(id, placeId, changes, ownerEmail(plan));
    } catch (VisitDurationOutOfRangeException exception) {
      // No va en "error": ese es el de "Datos del plan", y lo marcaria como sin guardar.
      redirectAttributes.addFlashAttribute(ATTR_REJECTED_STOP, placeId);
      redirectAttributes.addFlashAttribute(ATTR_STOP_ERROR, exception.getMessage());
      return new ModelAndView(editOf(id));
    }
    return confirmed(editOf(id), Texts.get("plan-form.admin.stop-updated"));
  }

  /**
   * Intercambia la parada con su vecina y reordena. El servicio exige la lista completa de ids en
   * el nuevo orden, asi que se arma desde las filas del plan (que ya vienen ordenadas por
   * sortOrder) y se swapea la pareja.
   */
  private ModelAndView movePlace(UUID id, UUID placeId, int offset) {
    Plan plan = planService.getAnyPlan(id);
    // toList() es inmutable y Collections.swap la modifica: hay que copiarla a una lista mutable.
    List<UUID> entryIds = new ArrayList<>(
      plan.getPlanPlaces().stream().map(PlanPlace::getId).toList()
    );
    int index = entryIds.indexOf(placeId);
    int target = index + offset;
    if (index >= 0 && target >= 0 && target < entryIds.size()) {
      Collections.swap(entryIds, index, target);
      planPlaceService.reorderPlaces(id, entryIds, ownerEmail(plan));
      return confirmed(editOf(id), Texts.get("plan-form.admin.order-updated"));
    }
    return confirmed(editOf(id), Texts.get("plan-form.admin.stop-at-edge"));
  }

  /** La edición del plan, que sigue sabiendo a qué parte del listado volver. */
  private static String editOf(UUID id) {
    return ListReturn.through(REDIRECT_PLAN_EDIT + id + EDIT_SUFFIX);
  }

  /** Ids de los lugares ya en el plan: el picker los excluye del catalogo que ofrece. */
  private static List<UUID> planPlaceIds(Plan plan) {
    return plan.getPlanPlaces().stream().map(entry -> entry.getPlace().getId()).toList();
  }

  /**
   * El admin actua con la autoridad del dueño: el servicio de lugares solo acepta al dueno del
   * plan, y todo plan de la plataforma tiene dueno (el alta admin le asigna el usuario sistema).
   */
  private static String ownerEmail(Plan plan) {
    if (plan.getAdministrator() == null) {
      throw new PlanNotFoundException();
    }
    return plan.getAdministrator().getEmail();
  }

  /**
   * El form no manda id, shortCode ni administrator: son datos del backend. La ventana del dia
   * no es del admin: siempre el default del planificador, y en el update el servicio conserva la
   * guardada. {@code active} se normaliza porque el checkbox sin tildar no manda el param.
   */
  private static Plan toPlan(EditPlanRequest planForm) {
    Plan plan = PlanController.toPlan(planForm);
    plan.setDayEndTime(PlanController.DEFAULT_DAY_END);
    if (!Boolean.TRUE.equals(planForm.getActive())) {
      plan.deactivate(planForm.getDeactivationReason());
    }
    return plan;
  }

  private static String firstError(BindingResult bindingResult) {
    return bindingResult
      .getFieldErrors()
      .stream()
      // Un valor que no convierte (una fecha mal formada) trae el texto tecnico de Spring.
      .filter(fieldError -> !fieldError.isBindingFailure())
      .findFirst()
      .map(FieldError::getDefaultMessage)
      .orElseGet(() -> Texts.get("plan-form.admin.invalid"));
  }

  /** Etiquetas de los modos de traslado en el idioma del pedido. */
  private static Map<TransportMode, String> transportLabels() {
    Map<TransportMode, String> labels = new EnumMap<>(TransportMode.class);
    labels.put(TransportMode.WALK, Texts.get("plan-form.transport.walk"));
    labels.put(TransportMode.BIKE, Texts.get("plan-form.transport.bike"));
    labels.put(TransportMode.BUS, Texts.get("plan-form.transport.bus"));
    labels.put(TransportMode.CAR, Texts.get("plan-form.transport.car"));
    return labels;
  }

  /** Los mismos textos que los selectores de components/plan-permissions.html. */
  private static Map<PlanPermission, String> permissionLabels() {
    Map<PlanPermission, String> labels = new EnumMap<>(PlanPermission.class);
    labels.put(PlanPermission.OWNER, Texts.get("plan-form.permissions.owner"));
    labels.put(PlanPermission.EDITORS, Texts.get("plan-form.permissions.editors"));
    labels.put(PlanPermission.PARTICIPANTS, Texts.get("plan-form.permissions.participants"));
    return labels;
  }

  /** El dueño también participa, igual que en la vista pública. */
  private static long participantCount(Plan plan) {
    return Stream
      .concat(Stream.ofNullable(plan.getAdministrator()), plan.getParticipants().stream())
      .map(User::getEmail)
      .distinct()
      .count();
  }

  /** Los minutos de traslado con los que salió el horario, por parada. La última no tiene. */
  private static Map<UUID, Integer> legMinutes(Plan plan) {
    List<PlanPlace> stops = plan.getPlanPlaces();
    Map<UUID, Integer> minutes = new HashMap<>();
    for (int index = 0; index + 1 < stops.size(); index++) {
      PlanPlace stop = stops.get(index);
      minutes.put(stop.getId(), PrintSheet.legMinutes(plan, stop, stops.get(index + 1)));
    }
    return minutes;
  }

  private Map<String, Object> newFormModel(EditPlanRequest form, String error) {
    Map<String, Object> model = new ModelMap();
    model.put(ATTR_PLAN_FORM, form);
    model.put(ATTR_IS_EDIT, false);
    model.put(ATTR_TRANSPORT_LABELS, transportLabels());
    model.put(ATTR_DEFAULT_SETTINGS, new PlanSettings());
    model.put(ATTR_TODAY, form.getCity().today(this.clock));
    model.put(ATTR_ERROR, error);
    return model;
  }

  private static Map<String, Object> editFormModel(EditPlanRequest form, Plan plan) {
    Map<String, Object> model = new ModelMap();
    model.put(ATTR_PLAN_FORM, form);
    model.put(ATTR_IS_EDIT, true);
    model.put(ATTR_TRANSPORT_LABELS, transportLabels());
    model.put(ATTR_PLAN_ID, plan.getId());
    // Las secciones de participantes, lugares y settings leen el plan directo.
    model.put(ATTR_PLAN, plan);
    model.put(ATTR_PLAN_PLACE_IDS, planPlaceIds(plan));
    return model;
  }

  private ModelAndView renderFormWithError(
    EditPlanRequest form,
    boolean isEdit,
    String error,
    UUID id
  ) {
    if (id == null) {
      return new ModelAndView(VIEW_PLAN_FORM, newFormModel(form, error));
    }
    // En edicion el form re-renderiza las secciones con el plan guardado, no con lo tipeado.
    Map<String, Object> model = editFormModel(form, planService.getAnyPlan(id));
    model.put(ATTR_IS_EDIT, isEdit);
    model.put(ATTR_ERROR, error);
    return new ModelAndView(VIEW_PLAN_FORM, model);
  }
}
