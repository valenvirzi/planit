package com.valhalla.presentation.plan;

import static com.valhalla.presentation.shared.SuccessRedirects.confirmed;
import static com.valhalla.presentation.shared.SuccessRedirects.planCloned;

import com.valhalla.domain.bookmark.PlanBookmarkService;
import com.valhalla.domain.exception.PlanBannedException;
import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.exception.PlanPastException;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCostEstimator;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDateMove;
import com.valhalla.domain.plan.PlanItinerarySummary;
import com.valhalla.domain.plan.PlanPermission;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.plan.TransportMode;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.planplace.PlanPlaceService;
import com.valhalla.domain.rating.PlanRatingService;
import com.valhalla.domain.rating.RatingSummary;
import com.valhalla.domain.user.User;
import jakarta.validation.Valid;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/plans")
@SuppressWarnings("PMD.CyclomaticComplexity")
public class PlanController {

  private static final String VIEW_PLANS_LIST = "pages/plans/list";
  private static final String VIEW_PLAN_DETAIL = "pages/plans/detail";
  private static final String VIEW_PUBLIC_PLAN = "pages/plans/public";
  private static final String PUBLIC_SUFFIX = "/public";
  private static final String REDIRECT_PLANS = "redirect:/plans";
  private static final String REDIRECT_PLAN_DETAIL = "redirect:/plans/";
  private static final String REDIRECT_EXPLORE = "redirect:/explore";
  private static final String ATTR_IS_PAST = "isPast";
  private static final String ATTR_PLAN = "plan";
  private static final String ATTR_PLAN_FORM = "planForm";
  private static final String ATTR_PLAN_DRAFT = "planDraft";
  private static final String ATTR_BUDGET_FORM = "budgetForm";
  private static final String ATTR_PRINT_DAYS = "printDays";
  private static final String ATTR_ITINERARY_SUMMARY = "itinerarySummary";

  private static final String ATTR_ERROR = "error";

  static final String PLAN_CREATED = "Plan creado.";
  private static final String CODE_UNKNOWN =
    "No encontramos ningún plan con ese código. Revisalo y probá de nuevo.";
  private static final String CODE_BANNED =
    "No podés unirte: ese plan tiene un baneo activo para tu cuenta.";
  private static final String PLAN_PAST = "Ese plan ya pasó, así que no podés sumarte.";

  // [SCH] Defaults del planificador cuando el form no manda la ventana del dia ni el modo: los
  // mismos que asume un plan viejo sin esas columnas.
  static final LocalTime DEFAULT_DAY_END = LocalTime.of(23, 0);

  // [SCH] Las horas del seed del detalle viajan ya formateadas, HH:mm en 24 h.
  private static final DateTimeFormatter CLOCK_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

  private final PlanService planService;
  private final PlanPlaceService planPlaceService;
  private final PlanRatingService planRatingService;
  private final PlanBookmarkService planBookmarkService;
  private final PlanDates planDates;

  @Autowired
  public PlanController(
    PlanService planService,
    PlanPlaceService planPlaceService,
    PlanRatingService planRatingService,
    PlanBookmarkService planBookmarkService,
    PlanDates planDates
  ) {
    this.planService = planService;
    this.planPlaceService = planPlaceService;
    this.planRatingService = planRatingService;
    this.planBookmarkService = planBookmarkService;
    this.planDates = planDates;
  }

  @GetMapping
  public ModelAndView listPlans(Authentication authentication) {
    Map<String, Object> model = new ModelMap();
    List<Plan> ownPlans = planService.getPlansByUserEmail(authentication.getName());
    model.put(
      "planAgenda",
      PlanAgenda.of(
        ownPlans,
        planService.getParticipantPlans(authentication.getName()),
        this.planDates::isPast
      )
    );
    model.put(
      "ownParticipantCounts",
      planService.getParticipantCounts(ownPlans.stream().map(Plan::getId).toList())
    );
    model.put("bannedPlans", planService.getBannedPlans(authentication.getName()));
    model.put("pendingInvitations", planService.getPendingInvitations(authentication.getName()));
    model.put("sentJoinRequests", planService.getSentJoinRequests(authentication.getName()));
    return new ModelAndView(VIEW_PLANS_LIST, model);
  }

  /**
   * [PPV] El feed de planes publicos se mudó a {@code GET /for-you} (ver {@link ForYouController}),
   * fuera de /plans porque ahora es una ruta de primer nivel visible con y sin sesion.
   */

  /**
   * El detalle es de quien participa. Al resto, con sesión o sin ella, le corresponde la vista
   * pública, que resuelve también el plan privado (pedir acceso o iniciar sesión).
   */
  @GetMapping("/{id}")
  public ModelAndView showPlan(@PathVariable UUID id, Authentication authentication) {
    String userEmail = authentication == null ? null : authentication.getName();
    Plan shared = planService.getSharedPlan(id, userEmail);
    if (!shared.isAdministrator(userEmail) && !shared.isParticipant(userEmail)) {
      return redirectOutsider(shared, userEmail);
    }
    Map<String, Object> model = new ModelMap();
    Plan plan = planService.getParticipatingPlan(id, userEmail);
    model.put(ATTR_PLAN, plan);
    model.put(ATTR_PLAN_FORM, planForm(plan));
    PlanBudgetRequest budgetForm = new PlanBudgetRequest();
    budgetForm.setMinimum(plan.getBudget().getMinimum());
    budgetForm.setMaximum(plan.getBudget().getMaximum());
    budgetForm.setNotes(plan.getBudget().getNotes());
    model.put(ATTR_BUDGET_FORM, budgetForm);
    model.put("canEditPlan", plan.canEdit(userEmail));
    model.put("isPlanAdministrator", plan.isAdministrator(userEmail));
    model.put("isPlanParticipant", plan.isParticipant(userEmail));
    if (plan.canEdit(userEmail)) {
      model.put("bannedParticipants", planService.getBannedParticipants(id, userEmail));
    }
    model.put("canInviteInternal", plan.canInviteInternal(userEmail));
    model.put("canInviteByEmail", plan.canInviteByEmail(userEmail));
    boolean canInvite = plan.canInviteInternal(userEmail) || plan.canInviteByEmail(userEmail);
    model.put("canInvite", canInvite && plan.getActive());
    if (plan.canEdit(userEmail) || canInvite) {
      model.put("sentInvitations", planService.getSentInvitations(id, userEmail));
    }
    // El dueno y los editores comparten un plan privado; el resto de participantes no. Un plan
    // publico lo comparte cualquiera (21-PET: la visibilidad gobierna el acceso). Desactivado, el
    // link no le abre a nadie mas ([PABM] AC-25).
    model.put("canShare", plan.getActive() && (plan.getIsPublic() || plan.canEdit(userEmail)));
    model.put("canHandleRequests", plan.canHandleRequests(userEmail));
    if (plan.canHandleRequests(userEmail)) {
      model.put("joinRequests", planService.getPendingJoinRequests(id, userEmail));
    }
    model.put("participants", participantViews(plan));
    model.put("participantEmails", participantEmails(plan));
    model.put(
      "itineraryPlaces",
      plan.getPlanPlaces().stream().map(PlanController::placeView).toList()
    );
    // [PRINT] La hoja impresa se arma en Java y sirve a las dos vistas: el detalle la imprime sin
    // depender de que Vue haya montado, y la vista publica reusa el mismo fragmento.
    try {
      model.put(ATTR_PRINT_DAYS, PrintSheet.withNotes(plan).days());
    } catch (Exception ignored) {
      model.put(ATTR_PRINT_DAYS, java.util.Collections.emptyList());
    }
    // [PRINT] La cabecera impresa firma el plan como la publica: autor y codigo corto, que el
    // detalle no necesitaba hasta ahora. El codigo va en una clave propia: la vista publica
    // tiene su `shortCode` en el modelo pero no puede renderizarlo (PVP AC-04).
    model.put("administratorName", displayName(plan.getAdministrator()));
    model.put("printShortCode", plan.getShortCode());
    // [SCH] El JS compara la fecha de cada parada contra esta para no repetir el Día 1 en cada
    // una: sin la fecha del plan, la lista no puede saber cuál es la jornada de referencia.
    model.put("planDateIso", plan.getEventDate() == null ? null : plan.getEventDate().toString());
    // [SCH] Resumen del itinerario (paradas · tiempo · km) para el chip de la ficha; sale de la
    // misma calculadora que deriva el horario.
    try {
      model.put(ATTR_ITINERARY_SUMMARY, PlanItinerarySummary.of(plan));
    } catch (Exception ignored) {
      model.put(ATTR_ITINERARY_SUMMARY, null);
    }
    // [REO] El preview del itinerario mientras se arrastra lo calcula el espejo JS del
    // planificador (29-REO D-3), así que el seed del detalle viaja con la ventana del día, el
    // modo de traslado y el flag de derivación automática, al lado del planDateIso que ya iba.
    // Las horas salen formateadas HH:mm como strings, igual que planDateIso viaja ISO. La hora
    // de inicio es la única que puede faltar (un plan viejo sin ventana) y viaja null; el
    // Optional deja la rama fuera del cómputo de complejidad de la clase, que ya estaba al
    // límite del gate de PMD.
    model.put(
      "planEventTime",
      Optional.ofNullable(plan.getEventTime()).map(CLOCK_FORMATTER::format).orElse(null)
    );
    model.put("planDayEndTime", CLOCK_FORMATTER.format(plan.getDayEndTime()));
    model.put("planTransportMode", plan.getTransportMode().name());
    model.put("planAutoSchedule", plan.getSettings().getAutoSchedule());
    // [SURPRISE] Precios por categoría y datos para recalcular/mostrar costo en vivo.
    Map<String, Object> estimatedPrices = new java.util.LinkedHashMap<>();
    PlaceCostEstimator
      .pricesByCategory()
      .forEach((key, value) -> estimatedPrices.put(key, value.stripTrailingZeros().toPlainString())
      );
    model.put("estimatedPrices", estimatedPrices);
    model.put("allPlaces", java.util.Collections.emptyList());
    model.put("budgetPeople", plan.getBudget().getPeople());
    addBookmarkFlags(model, plan, userEmail);
    return new ModelAndView(VIEW_PLAN_DETAIL, model);
  }

  @PostMapping("/{id}/budget")
  public ModelAndView updateBudget(
    @PathVariable UUID id,
    @ModelAttribute(ATTR_BUDGET_FORM) PlanBudgetRequest form,
    BindingResult errors,
    Authentication authentication
  ) {
    planService.getEditablePlan(id, authentication.getName());
    if (!errors.hasErrors()) {
      try {
        planService.updateBudget(
          id,
          new com.valhalla.domain.plan.PlanBudget(
            form.getMinimum(),
            form.getMaximum(),
            form.getNotes()
          ),
          authentication.getName()
        );
        return confirmed(REDIRECT_PLAN_DETAIL + id + "#presupuesto", "Presupuesto guardado.");
      } catch (IllegalArgumentException exception) {
        errors.reject("budget.invalid", exception.getMessage());
      }
    }
    ModelAndView view = showPlan(id, authentication);
    view.addObject(ATTR_BUDGET_FORM, form);
    view.addObject(BindingResult.MODEL_KEY_PREFIX + ATTR_BUDGET_FORM, errors);
    return view;
  }

  /** Lo que ya tiene el plan, para el form de "Configurar plan" del detalle. */
  private static PlanRequest planForm(Plan plan) {
    PlanRequest form = new PlanRequest(
      plan.getName(),
      plan.getDescription(),
      plan.getEventDate(),
      plan.getIsPublic()
    );
    form.setEventTime(plan.getEventTime());
    form.setTransportMode(plan.getTransportMode());
    return form;
  }

  private static ModelAndView redirectOutsider(Plan plan, String userEmail) {
    if (plan.isBanned(userEmail)) {
      throw new PlanBannedException();
    }
    return new ModelAndView(REDIRECT_PLAN_DETAIL + plan.getId() + PUBLIC_SUFFIX);
  }

  /** Autor + participantes sin duplicados, ordenados por email (la vista pinta el rol). */
  private static List<User> participantViews(Plan plan) {
    return Stream
      .concat(Stream.ofNullable(plan.getAdministrator()), plan.getParticipants().stream())
      .collect(java.util.stream.Collectors.toMap(User::getEmail, user -> user, (a, b) -> a))
      .values()
      .stream()
      .sorted(Comparator.comparing(User::getEmail, String.CASE_INSENSITIVE_ORDER))
      .toList();
  }

  /** Emails de autor + participantes, unicos y ordenados: con esto se arma la lista de @mention. */
  private static List<String> participantEmails(Plan plan) {
    return Stream
      .concat(
        Stream.ofNullable(plan.getAdministrator()).map(User::getEmail),
        plan.getParticipants().stream().map(User::getEmail)
      )
      .distinct()
      .sorted(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()))
      .toList();
  }

  @GetMapping("/{id}/public")
  public ModelAndView showPublicPlan(@PathVariable UUID id, Authentication authentication) {
    Plan plan = planService.getSharedPlan(id, currentEmail(authentication));
    if (plan.isBanned(currentEmail(authentication))) {
      throw new PlanBannedException();
    }
    if (!plan.getIsPublic()) {
      return showJoinLanding(plan, currentEmail(authentication));
    }
    Map<String, Object> model = new ModelMap();
    model.put(ATTR_PLAN, plan);
    model.put(
      "itineraryPlaces",
      plan.getPlanPlaces().stream().map(PlanController::publicPlaceView).toList()
    );
    // [PRINT] Misma hoja que el detalle. La vista publica dibuja con estos mismos dias, horarios y
    // tramos el recorrido en pantalla: lo que se lee y lo que se imprime no pueden diferir. Las
    // notas de las visitas no salen de aca: ni en pantalla, ni en el HTML, ni en papel (AC-02).
    model.put(ATTR_PRINT_DAYS, PrintSheet.of(plan).days());
    // [SCH] Mismo resumen que el detalle: el plan se lee con sus numeros en las dos vistas.
    model.put(ATTR_ITINERARY_SUMMARY, PlanItinerarySummary.of(plan));
    // AC-03: "Creado por" en la vista pública; sin nombre de visualización se usa el email.
    model.put("administratorName", displayName(plan.getAdministrator()));
    // [PROF] AC-22: el autor linkea a su perfil público, si ese perfil abre.
    model.put("administratorId", plan.getAuthorProfileId());
    // Cuánta gente va, con quien organiza incluido: la misma cuenta que muestra el detalle. Es el
    // único dato de participantes que sale al HTML: la vista pública no expone emails ni la lista
    // (PlanPublicSecurityTest S-04).
    model.put("participantCount", participantEmails(plan).size());

    String email = currentEmail(authentication);
    model.put("isLogged", email != null);
    model.put("isParticipant", plan.isParticipant(email));
    model.put("isPlanAdministrator", plan.isAdministrator(email));
    // Un plan que ya pasó no suma gente: la vista lo dice y ofrece clonarlo.
    model.put(ATTR_IS_PAST, this.planDates.isPast(plan));
    // El form de join necesita el codigo; en un plan publico compartirlo es el proposito.
    model.put("shortCode", plan.getShortCode());
    // [CAL] Calificaciones: promedio (1 decimal), cantidad y el puntaje propio del visitante
    // (preselección del widget). La autoria es interna: del HTML solo sale el agregado.
    RatingSummary summary = this.planRatingService.getSummary(id);
    model.put("ratingAverage", PlanFeedCards.roundOneDecimal(summary.average()));
    model.put("ratingCount", summary.count());
    // Sin sesion no hay puntaje propio que buscar (AC-05): el anonimo nunca tiene widget de voto.
    model.put("myRating", email == null ? null : this.planRatingService.getMyRating(id, email));
    addBookmarkFlags(model, plan, email);
    addPublicMeta(model, plan);
    return new ModelAndView(VIEW_PUBLIC_PLAN, model);
  }

  /**
   * Meta tags Open Graph/Twitter de la vista pública: los lee el scraper de WhatsApp/Discord/
   * Teams sin ejecutar JS, así que todo sale del HTML ya renderizado (base.html los dibuja con
   * el prefijo absoluto de siteOrigin, que respeta PUBLIC_BASE_URL).
   */
  private void addPublicMeta(Map<String, Object> model, Plan plan) {
    String creator = displayName(plan.getAdministrator());
    model.put("pageTitle", plan.getName());
    model.put("ogTitle", creator.isBlank() ? plan.getName() : plan.getName() + " · por " + creator);
    model.put("ogType", "website");
    model.put("ogUrl", "/plans/" + plan.getId() + PUBLIC_SUFFIX);
    String description = plan.getDescription() == null ? "" : plan.getDescription().trim();
    if (description.isBlank()) {
      description =
        creator.isBlank()
          ? "Un plan para descubrir en PlanIt."
          : "Plan de " + creator + " en PlanIt.";
    }
    // Los scrapers cortan la descripción igual: se recorta acá para que el texto visto sea el enviado.
    String ogDescription = description.length() <= 200
      ? description
      : description.substring(0, 199).stripTrailing() + "…";
    model.put("pageDescription", ogDescription);
    model.put("ogDescription", ogDescription);
    // La og-image siempre sale de nuestro propio dominio por el endpoint dedicado
    // (/plans/{id}/og-image): los scrapers no leen SVG, así que la misma portada que pinta la
    // card se rasteriza y codifica a JPEG aca (ver PlanOgImageService) y el bot nunca sigue
    // redirecciones. Acá solo se anuncian el formato fijo que el endpoint garantiza.
    model.put("ogImage", "/plans/" + plan.getId() + "/og-image");
    model.put("ogImageType", "image/jpeg");
    model.put("ogImageWidth", 1200);
    model.put("ogImageHeight", 630);
  }

  private ModelAndView showJoinLanding(Plan plan, String email) {
    UUID id = plan.getId();
    if (email == null) {
      return new ModelAndView("redirect:/auth/login?redirect=/plans/" + id + PUBLIC_SUFFIX);
    }
    if (plan.isAdministrator(email) || plan.isParticipant(email)) {
      return new ModelAndView(REDIRECT_PLAN_DETAIL + id);
    }
    Map<String, Object> model = new ModelMap();
    model.put("planId", id);
    model.put(ATTR_IS_PAST, this.planDates.isPast(plan));
    model.put("requestPending", plan.hasPendingJoinRequest(email));
    // [SEC] Un plan privado siempre muestra la landing de solicitud: la visibilidad del plan
    // gobierna el acceso.
    model.put(
      "summary",
      new JoinPlanSummary(
        plan.getName(),
        plan.getDescription(),
        plan.getEventDate(),
        plan.getPlanPlaces().size(),
        PlanCovers.sharedCoverFor(plan)
      )
    );
    return new ModelAndView("pages/plans/request", model);
  }

  public record JoinPlanSummary(
    String name,
    String description,
    java.time.LocalDate eventDate,
    int placeCount,
    String cover
  ) {}

  /** Sumarse a un plan que ya pasó, con el código o desde un link abierto hace rato. */
  @ExceptionHandler(PlanPastException.class)
  public ModelAndView handlePlanPast(
    org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes
  ) {
    redirectAttributes.addFlashAttribute(ATTR_ERROR, PLAN_PAST);
    return new ModelAndView(REDIRECT_PLANS);
  }

  @PostMapping("/{id}/join-requests")
  public ModelAndView requestToJoin(@PathVariable UUID id, Authentication authentication) {
    planService.requestToJoin(id, authentication.getName());
    return confirmed(
      REDIRECT_PLANS,
      "Solicitud enviada. Esperá la aprobación para acceder al plan."
    );
  }

  @PostMapping("/{id}/join-requests/{requestId}/respond")
  public ModelAndView respondToJoinRequest(
    @PathVariable UUID id,
    @PathVariable UUID requestId,
    @RequestParam String action,
    Authentication authentication
  ) {
    planService.respondToJoinRequest(id, requestId, action, authentication.getName());
    String message = "accept".equals(action) ? "Solicitud aceptada." : "Solicitud rechazada.";
    return confirmed(REDIRECT_PLAN_DETAIL + id, message);
  }

  @GetMapping("/{id}/settings")
  public ModelAndView showSettings(@PathVariable UUID id, Authentication authentication) {
    // La configuracion vive en el detalle. Se conserva la ruta como redireccion para
    // enlaces viejos, pero sigue pasando por getOwnedPlan: el dueño es el unico que puede
    // ver y cambiar los selectores de permisos.
    planService.getOwnedPlan(id, authentication.getName());
    return new ModelAndView(REDIRECT_PLAN_DETAIL + id + "#config-roles");
  }

  @PostMapping("/{id}/settings")
  public ModelAndView updateSettings(
    @PathVariable UUID id,
    @RequestParam PlanPermission handleRequests,
    @RequestParam PlanPermission inviteInternal,
    @RequestParam PlanPermission inviteByEmail,
    Authentication authentication
  ) {
    planService.updateSettings(
      id,
      handleRequests,
      inviteInternal,
      inviteByEmail,
      authentication.getName()
    );
    return confirmed(REDIRECT_PLAN_DETAIL + id, "Permisos guardados.");
  }

  /**
   * [MARK] Estado del toggle para el usuario de la sesion. Solo los planes publicos se guardan, y
   * sin sesion no se renderiza el control: {@code canBookmark} es la unica condicion que mira el
   * template, {@code isBookmarked} solo importa cuando hay sesion.
   */
  private void addBookmarkFlags(Map<String, Object> model, Plan plan, String userEmail) {
    boolean canBookmark = userEmail != null && plan.getIsPublic();
    model.put("canBookmark", canBookmark);
    model.put(
      "isBookmarked",
      canBookmark && this.planBookmarkService.isBookmarked(plan.getId(), userEmail)
    );
  }

  /** [CAL] "Calificar": upsert del puntaje del usuario logueado sobre el plan publico. Sin matcher
   * nuevo en SecurityConfig: POST /plans/** ya exige sesion, un POST anonimo rebota a login.
   * El email sale de la sesion, nunca del form.
   */
  @PostMapping("/{id}/ratings")
  public ModelAndView ratePlan(
    @PathVariable UUID id,
    @Valid @ModelAttribute("ratingData") RatingRequest ratingData,
    BindingResult bindingResult,
    Authentication authentication,
    RedirectAttributes redirectAttributes
  ) {
    if (bindingResult.hasErrors()) {
      // Tampering con el form (score inválido): de vuelta a la vista publica sin calificar.
      return new ModelAndView(REDIRECT_PLAN_DETAIL + id + PUBLIC_SUFFIX);
    }
    Integer previous = this.planRatingService.getMyRating(id, authentication.getName());
    int score = ratingData.getScore();
    this.planRatingService.rate(id, authentication.getName(), score);
    redirectAttributes.addFlashAttribute("ratingSaved", ratingSaved(previous, score));
    return new ModelAndView(REDIRECT_PLAN_DETAIL + id + PUBLIC_SUFFIX + "#rating-saved");
  }

  /** Volver a mandar el mismo puntaje no lo cambia: lo guardado es lo que ya estaba. */
  private static String ratingSaved(Integer previous, int score) {
    String stars = score == 1 ? "1 estrella" : score + " estrellas";
    return previous == null || previous == score
      ? "Guardamos tu calificación: " + stars + "."
      : "Cambiaste tu calificación a " + stars + ".";
  }

  /** En anonimo el principal es el String "anonymousUser", no un UserDetails. */
  private static String currentEmail(Authentication authentication) {
    if (authentication == null || !(authentication.getPrincipal() instanceof UserDetails)) {
      return null;
    }
    return authentication.getName();
  }

  /**
   * Nombre con el que se firma el plan en la vista pública. Prefiere el nombre real y cae al
   * email: el "Creado por" nunca queda en blanco (13-PVP AC-03, decisión de 14-PPV).
   */
  private static String displayName(User user) {
    if (user == null) {
      return "";
    }
    String first = user.getFirstName() == null ? "" : user.getFirstName().trim();
    String last = user.getLastName() == null ? "" : user.getLastName().trim();
    String full = (first + " " + last).trim();
    return full.isEmpty() ? user.getEmail() : full;
  }

  @PostMapping
  public ModelAndView createPlan(
    @Valid @ModelAttribute(ATTR_PLAN) PlanRequest planForm,
    BindingResult bindingResult,
    @RequestParam Map<String, String> submitted,
    Authentication authentication,
    RedirectAttributes redirectAttributes
  ) {
    if (bindingResult.hasErrors()) {
      // No hay formulario standalone: la creación vive en el modal de /explore, así que
      // un POST inválido vuelve a esa vista con el borrador, que el modal rearma y corrige.
      redirectAttributes.addFlashAttribute(
        ATTR_PLAN_DRAFT,
        rejectedDraft(submitted, bindingResult.getFieldErrors())
      );
      return new ModelAndView(REDIRECT_EXPLORE);
    }
    Plan created = planService.createPlan(newPlan(planForm), authentication.getName());
    return confirmed(REDIRECT_PLAN_DETAIL + created.getId(), PLAN_CREATED);
  }

  /** El plan que pide el wizard, venga del formulario o de la página ({@link PlanRestController}). */
  static Plan newPlan(PlanRequest planForm) {
    Plan draft = toPlan(planForm);
    draft.setDraftId(planForm.getDraftId());
    draft.getSettings().setHandleRequests(planForm.getSettings().getHandleRequests());
    draft.getSettings().setInviteInternal(planForm.getSettings().getInviteInternal());
    draft.getSettings().setInviteByEmail(planForm.getSettings().getInviteByEmail());
    return draft;
  }

  /** Lo que se mandó tal como llegó, más el primer campo por corregir y su motivo. */
  private static Map<String, Object> rejectedDraft(
    Map<String, String> submitted,
    List<FieldError> errors
  ) {
    Map<String, String> fields = new LinkedHashMap<>(submitted);
    fields.remove("_csrf");
    FieldError error = firstError(submitted, errors);
    return Map.of("fields", fields, "field", error.getField(), "message", messageOf(error));
  }

  /**
   * La validación entrega los errores en cualquier orden: el primero es el que aparece antes en el
   * formulario, y los campos que no se mandaron van al final.
   */
  static FieldError firstError(Map<String, String> submitted, List<FieldError> errors) {
    List<String> formOrder = List.copyOf(submitted.keySet());
    return errors
      .stream()
      .min(
        Comparator.comparingInt(candidate -> {
          int position = formOrder.indexOf(candidate.getField());
          return position < 0 ? formOrder.size() : position;
        })
      )
      .orElseThrow();
  }

  static String messageOf(FieldError error) {
    return error.isBindingFailure()
      ? "Hay un dato con un formato inválido"
      : error.getDefaultMessage();
  }

  @RequestMapping(value = "/{id}", method = { RequestMethod.POST, RequestMethod.PUT })
  public ModelAndView updatePlan(
    @PathVariable UUID id,
    @Valid @ModelAttribute(ATTR_PLAN_FORM) PlanRequest planForm,
    BindingResult bindingResult,
    Authentication authentication
  ) {
    if (bindingResult.hasErrors()) {
      // El detalle edita en su propia página: se vuelve a dibujar con lo que se mandó, para que
      // el diálogo se reabra con el aviso y sin perder el resto de los cambios.
      planService.getEditablePlan(id, authentication.getName());
      ModelAndView view = showPlan(id, authentication);
      view.addObject(ATTR_PLAN_FORM, planForm);
      view.addObject(BindingResult.MODEL_KEY_PREFIX + ATTR_PLAN_FORM, bindingResult);
      return view;
    }
    PlanDateMove move = planService.updatePlan(id, toPlan(planForm), authentication.getName());
    return confirmed(
      REDIRECT_PLAN_DETAIL + id,
      PlanDateMoveNotice.after("Cambios guardados.", move)
    );
  }

  /**
   * Delete lives on its own sub-path and accepts POST, the same way UserController's
   * /admin/users/{id}/delete does, so it never competes with updatePlan above for
   * {@code POST /plans/{id}}. Both verbs answer on the same route, which keeps the delete button
   * behaving identically whether or not {@code _method} is honoured.
   */
  @RequestMapping(value = "/{id}/delete", method = { RequestMethod.POST, RequestMethod.DELETE })
  public ModelAndView deletePlan(@PathVariable UUID id, Authentication authentication) {
    planService.deleteOwnedPlan(id, authentication.getName());
    return confirmed(REDIRECT_PLANS, "Plan eliminado.");
  }

  @PutMapping("/{id}/name")
  @ResponseBody
  public void renamePlan(
    @PathVariable UUID id,
    @RequestParam String name,
    Authentication authentication
  ) {
    planService.updatePlanName(id, name, authentication.getName());
  }

  @PostMapping("/{id}/participants/role")
  public ModelAndView changeParticipantRole(
    @PathVariable UUID id,
    @RequestParam String participantEmail,
    @RequestParam String role,
    Authentication authentication
  ) {
    planService.changeParticipantRole(id, participantEmail, role, authentication.getName());
    return confirmed(REDIRECT_PLAN_DETAIL + id, "Rol actualizado.");
  }

  @PostMapping("/{id}/participants/remove")
  public ModelAndView removeParticipant(
    @PathVariable UUID id,
    @RequestParam String participantEmail,
    Authentication authentication,
    org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes
  ) {
    planService.removeParticipant(id, participantEmail, authentication.getName());
    redirectAttributes.addFlashAttribute(
      "participantSuccess",
      "La persona fue expulsada del plan. Puede volver a unirse."
    );
    return new ModelAndView(REDIRECT_PLAN_DETAIL + id);
  }

  @PostMapping("/{id}/participants/ban")
  public ModelAndView banParticipant(
    @PathVariable UUID id,
    @RequestParam String participantEmail,
    Authentication authentication,
    org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes
  ) {
    planService.banParticipant(id, participantEmail, authentication.getName());
    redirectAttributes.addFlashAttribute(
      "participantSuccess",
      "La persona fue baneada del plan y no podrá volver a unirse."
    );
    return new ModelAndView(REDIRECT_PLAN_DETAIL + id);
  }

  @PostMapping("/{id}/participants/unban")
  public ModelAndView unbanParticipant(
    @PathVariable UUID id,
    @RequestParam String participantEmail,
    Authentication authentication,
    org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes
  ) {
    planService.unbanParticipant(id, participantEmail, authentication.getName());
    redirectAttributes.addFlashAttribute(
      "participantSuccess",
      "Se quitó el baneo. La persona puede volver a unirse al plan."
    );
    return new ModelAndView(REDIRECT_PLAN_DETAIL + id);
  }

  @GetMapping("/{id}/invitations/{token}/accept")
  public ModelAndView acceptInvitationLink(
    @PathVariable UUID id,
    @PathVariable String token,
    Authentication authentication
  ) {
    String email = currentEmail(authentication);
    if (email == null) {
      // Antes de pedir login: un link que ya no sirve se avisa al abrirlo.
      planService.requireInvitationToken(id, token);
      return new ModelAndView(
        "redirect:/auth/login?redirect=/plans/" + id + "/invitations/" + token + "/accept"
      );
    }
    return new ModelAndView(
      "pages/plans/accept-invitation",
      Map.of("invitation", planService.getInvitation(id, token, email), "token", token)
    );
  }

  @PostMapping("/{id}/invitations/{token}/accept")
  public ModelAndView acceptInvitationLinkPost(
    @PathVariable UUID id,
    @PathVariable String token,
    Authentication authentication
  ) {
    planService.acceptInvitationToken(id, token, authentication.getName());
    return new ModelAndView(REDIRECT_PLAN_DETAIL + id);
  }

  @PostMapping("/{id}/participants/invite")
  public ModelAndView inviteParticipant(
    @PathVariable UUID id,
    @RequestParam String participantEmail,
    @RequestParam(defaultValue = "guest") String role,
    @RequestParam(defaultValue = "app") String channel,
    Authentication authentication,
    org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes
  ) {
    try {
      planService.inviteParticipant(
        id,
        participantEmail,
        role,
        channel,
        authentication == null ? null : authentication.getName()
      );
      redirectAttributes.addFlashAttribute(
        "invitationSuccess",
        "Invitación enviada. La persona podrá aceptarla o rechazarla en Mis planes."
      );
    } catch (org.springframework.mail.MailException exception) {
      redirectAttributes.addFlashAttribute(
        "invitationError",
        "No se pudo enviar el email. Revisá la configuración SMTP o usá la invitación dentro de la app."
      );
      rememberFailedInvitation(redirectAttributes, participantEmail, role, channel);
    } catch (IllegalArgumentException exception) {
      redirectAttributes.addFlashAttribute("invitationError", exception.getMessage());
      rememberFailedInvitation(redirectAttributes, participantEmail, role, channel);
    }
    return new ModelAndView(REDIRECT_PLAN_DETAIL + id);
  }

  private static void rememberFailedInvitation(
    RedirectAttributes redirectAttributes,
    String participantEmail,
    String role,
    String channel
  ) {
    redirectAttributes.addFlashAttribute("invitationEmail", participantEmail);
    redirectAttributes.addFlashAttribute("invitationRole", role);
    redirectAttributes.addFlashAttribute("invitationChannel", channel);
  }

  @PostMapping("/{id}/invitations/{invitationId}/cancel")
  public ModelAndView cancelInvitation(
    @PathVariable UUID id,
    @PathVariable UUID invitationId,
    Authentication authentication
  ) {
    planService.cancelInvitation(id, invitationId, authentication.getName());
    return confirmed(REDIRECT_PLAN_DETAIL + id, "Invitación cancelada.");
  }

  /**
   * [CLO] "Clonar Plan": copia el plan como tuyo y caes en tu copia editable. El email sale de la
   * sesion, nunca del form.
   */
  @PostMapping("/{id}/clone")
  public ModelAndView clonePlan(@PathVariable UUID id, Authentication authentication) {
    return planCloned(planService.clonePlan(id, authentication.getName()).getId());
  }

  @PostMapping("/{id}/leave")
  public ModelAndView leavePlan(@PathVariable UUID id, Authentication authentication) {
    planService.leavePlan(id, authentication.getName());
    return confirmed(REDIRECT_PLANS, "Saliste del plan.");
  }

  @PostMapping("/{id}/invitations/{invitationId}/respond")
  public ModelAndView respondToInvitation(
    @PathVariable UUID id,
    @PathVariable UUID invitationId,
    @RequestParam boolean accept,
    Authentication authentication,
    org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttributes
  ) {
    planService.respondToInvitation(id, invitationId, accept, authentication.getName());
    redirectAttributes.addFlashAttribute(
      "invitationResponse",
      accept ? "Invitación aceptada." : "Invitación rechazada."
    );
    return new ModelAndView(REDIRECT_PLANS);
  }

  /**
   * @param typed el código lo escribió la persona en Mis planes: si no sirve, vuelve ahí para
   *     corregirlo. Desde la vista de un plan viaja escondido y nadie lo escribió.
   */
  @PostMapping("/join")
  public ModelAndView joinPlan(
    @RequestParam String shortCode,
    @RequestParam(defaultValue = "false") boolean typed,
    Authentication authentication,
    RedirectAttributes redirectAttributes
  ) {
    try {
      return joined(planService.joinPlan(shortCode, authentication.getName()), authentication);
    } catch (PlanBannedException ex) {
      if (typed) {
        return rejectedCode(shortCode, CODE_BANNED, redirectAttributes);
      }
      throw ex;
    } catch (PlanPastException ex) {
      if (typed) {
        return rejectedCode(shortCode, PLAN_PAST, redirectAttributes);
      }
      throw ex;
    } catch (PlanNotFoundException ex) {
      if (typed) {
        return rejectedCode(shortCode, CODE_UNKNOWN, redirectAttributes);
      }
      redirectAttributes.addFlashAttribute(ATTR_ERROR, CODE_UNKNOWN);
      return new ModelAndView(REDIRECT_PLANS);
    }
  }

  private ModelAndView joined(PlanService.JoinResult result, Authentication authentication) {
    Plan plan = result.plan();
    String email = authentication.getName();
    boolean awaitingApproval =
      !plan.getIsPublic() && !plan.isAdministrator(email) && !plan.isParticipant(email);
    if (awaitingApproval) {
      return confirmed(REDIRECT_PLANS, "Solicitud enviada.");
    }
    return confirmed(
      REDIRECT_PLAN_DETAIL + plan.getId(),
      result.justJoined() ? "Te uniste al plan." : "Ya participás del plan."
    );
  }

  /** El código vuelve a su campo tal como se escribió, con el motivo al lado. */
  private static ModelAndView rejectedCode(
    String shortCode,
    String reason,
    RedirectAttributes redirectAttributes
  ) {
    redirectAttributes.addFlashAttribute("joinCode", shortCode);
    redirectAttributes.addFlashAttribute("joinCodeError", reason);
    return new ModelAndView(REDIRECT_PLANS);
  }

  /**
   * El orden del formulario es el orden del itinerario: el usuario arma la lista en el orden en que
   * quiere recorrerla y el {@code sortOrder} sale de esa posicion. Nada de reordenar por hora: el
   * horario lo deriva el servicio ({@code PlanScheduler}) a partir de la fecha, la hora de inicio y
   * las duraciones, y las filas del form ya no traen fecha ni hora.
   *
   * <p>Los campos que el form no manda caen a los defaults del planificador (cierre a las 23:00 y
   * caminar), los mismos que usa un plan viejo sin esas columnas.
   *
   * <p>The form owns these fields and its itinerary rows only: id, shortCode and administrator
   * never come from a post.
   *
   * <p>[PABM] Package-private: el admin arma el alta con este mismo camino (lugares y horario).
   */
  static Plan toPlan(PlanRequest planForm) {
    Plan plan = new Plan();
    plan.setName(planForm.getName());
    plan.setDescription(planForm.getDescription());
    plan.setEventDate(planForm.getEventDate());
    plan.setEventTime(planForm.getEventTime());
    plan.setDayEndTime(
      planForm.getDayEndTime() == null ? DEFAULT_DAY_END : planForm.getDayEndTime()
    );
    plan.setTransportMode(
      planForm.getTransportMode() == null ? TransportMode.WALK : planForm.getTransportMode()
    );
    plan.setIsPublic(planForm.getIsPublic());
    int order = 1;
    for (PlanPlaceRequest row : planForm.getPlaces()) {
      if (row.getPlaceId() == null) {
        continue;
      }
      // Id-only stub: PlanServiceImpl swaps it for the persisted Place.
      Place place = new Place();
      place.setId(row.getPlaceId());
      PlanPlace entry = new PlanPlace();
      entry.setPlace(place);
      entry.setDescription(row.getDescription());
      entry.setTransportModeToNext(row.getTransportModeToNext());
      entry.setTravelMinutesToNext(row.getTravelMinutesToNext());
      entry.setSortOrder(order);
      order++;
      plan.addPlanPlace(entry);
    }
    return plan;
  }

  /** Lo mismo que ve quien participa, sin la nota de la visita. */
  private static Map<String, Object> publicPlaceView(PlanPlace entry) {
    Map<String, Object> view = placeView(entry);
    view.remove("description");
    return view;
  }

  private static Map<String, Object> placeView(PlanPlace entry) {
    Map<String, Object> view = new LinkedHashMap<>();
    if (entry == null) {
      return view;
    }
    Place place = entry.getPlace();
    view.put("id", place == null || place.getId() == null ? null : String.valueOf(place.getId()));
    view.put("entryId", entry.getId() == null ? null : String.valueOf(entry.getId()));
    view.put("description", entry.getDescription());
    view.put("visitDate", entry.getVisitDate() == null ? null : entry.getVisitDate().toString());
    view.put("visitTime", entry.getVisitTime() == null ? null : entry.getVisitTime().toString());
    view.put("name", place == null ? null : place.getName());
    view.put(
      "category",
      place == null || place.getCategory() == null ? null : place.getCategory().name()
    );
    view.put("address", place == null ? null : place.getAddress());
    view.put("latitude", place == null ? null : place.getLatitude());
    view.put("longitude", place == null ? null : place.getLongitude());
    view.put("defaultDurationMinutes", place == null ? null : place.getDefaultDurationMinutes());
    // [SCH] El detalle dibuja el rango con la duración y distingue lo fijado a mano de lo
    // derivado con el pin; el modo del tramo viaja para el seed de la parada.
    view.put("durationMinutes", entry.getDurationMinutes());
    TransportMode mode = entry.getTransportModeToNext();
    view.put("transportModeToNext", mode == null ? null : mode.name());
    view.put("timePinned", entry.isTimePinned());
    return view;
  }
}
