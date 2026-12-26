package com.valhalla.presentation.place;

import com.valhalla.domain.exception.UserNotFoundException;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.domain.plan.PlanDiscovery;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.user.UserService;
import com.valhalla.presentation.shared.LoginRedirects;
import java.security.Principal;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * Las dos vistas de lugares: la lista de /explore y la ficha publica de /places/{id} [PSHARE].
 *
 * <p>El listado lo arma el JS contra /api/places, asi que aca solo se sirve el template; la ficha
 * si se renderiza del modelo (nombre, categoria, direccion, mapa, planes publicos que incluyen el
 * lugar) y es abierta sin sesion: es el destino del link compartido.
 */
@Controller
public class PlaceController {

  private static final String VIEW_LIST = "pages/places/list";
  private static final String VIEW_DETAIL = "pages/places/detail";
  private static final String LOGIN_PATH = "/auth/login";
  private static final String CREATE_PLAN_PATH = "/explore?create";
  private static final Pattern UUID_FORMAT = Pattern.compile(
    "\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}"
  );
  private static final String VIEW_ERROR = "pages/error";
  private static final String NOT_FOUND_TITLE = "No encontramos este lugar";
  private static final String NOT_FOUND = "El lugar ya no existe o el link está incompleto.";
  private static final String ATTR_IS_LOGGED = "isLogged";

  private final PlaceService placeService;
  private final PlanService planService;
  private final UserService userService;
  private final Clock clock;

  @Autowired
  public PlaceController(
    PlaceService placeService,
    PlanService planService,
    UserService userService,
    Clock clock
  ) {
    this.placeService = placeService;
    this.planService = planService;
    this.userService = userService;
    this.clock = clock;
  }

  @GetMapping("/explore")
  public ModelAndView listPlaces(Principal principal) {
    Map<String, Object> model = new ModelMap();
    model.put("defaultPlanSettings", new com.valhalla.domain.plan.PlanSettings());
    // [WEA] El selector de fecha del plan no acepta días ya pasados.
    model.put("today", PlanDiscovery.today(clock).toString());
    model.put("ogTitle", "Explorar lugares en Buenos Aires");
    model.put("ogDescription", "Descubrí lugares y armá tu plan perfecto con PlanIt.");
    model.put("ogUrl", "/explore");
    // [APL] Sesión para el picker del panel de detalle: /api/plans devuelve [] tanto en
    // anónimo como en un usuario sin planes, así que por el fetch solo el frontend no sabe
    // si debe ocultar el bloque o ofrecer crear un primer plan.
    model.put(ATTR_IS_LOGGED, isLogged(principal));
    model.put("accountId", accountId(principal));
    return new ModelAndView(VIEW_LIST, model);
  }

  /**
   * "Crear plan" desde cualquier pagina: /explore con la creacion ya abierta (la abre
   * places-list.js). Crear pide sesion, asi que sin ella pasa antes por el login, que vuelve aca.
   *
   * @param place el lugar que la URL trae elegido; uno que no es un id se descarta
   */
  @GetMapping(value = "/explore", params = "create")
  public ModelAndView createPlan(
    @RequestParam(required = false) String place,
    Principal principal
  ) {
    if (isLogged(principal)) {
      return listPlaces(principal);
    }
    String destination = CREATE_PLAN_PATH + (isUuid(place) ? "&place=" + place : "");
    return new ModelAndView(
      LoginRedirects.viewOf(LoginRedirects.withDestination(LOGIN_PATH, destination))
    );
  }

  /**
   * [PSHARE-001/006] Ficha publica del lugar: la pagina que se comparte por URL. Un id que no
   * existe responde 404 con la vista de error, sin caer en el redirect del ABM de /admin/places
   * (el handler de PlaceNotFoundException vive en PlaceAdminController y sigue siendo 500 alla).
   */
  @GetMapping("/places/{id}")
  public ModelAndView showPlace(@PathVariable UUID id, Principal principal) {
    Optional<Place> found = placeService.getPlaceById(id);
    if (found.isEmpty()) {
      return notFound();
    }
    Place place = found.get();
    Map<String, Object> model = new ModelMap();
    model.put("place", place);
    // [PSHARE-001] Los planes PUBLICOS que incluyen el lugar, listados en la ficha.
    model.put("publicPlans", planService.getPublicPlansByPlaceId(place.getId()));
    model.put(ATTR_IS_LOGGED, isLogged(principal));
    addShareMeta(model, place);
    return new ModelAndView(VIEW_DETAIL, model);
  }

  /**
   * [PSHARE-002] Metas de la vista previa al compartir. La descripcion entra truncada a 200
   * caracteres como en la vista publica de un plan: los scrapers cortan igual, y lo que se
   * recorta aca es el texto que se envia. Sin imagen propia, la ficha no declara og:image y el
   * preview de base.html cae en la imagen de marca.
   */
  private static void addShareMeta(Map<String, Object> model, Place place) {
    model.put("pageTitle", place.getName());
    model.put("ogType", "website");
    model.put("ogTitle", place.getName());
    model.put("ogUrl", "/places/" + place.getId());
    String description = Optional.ofNullable(place.getDescription()).orElse("").trim();
    if (description.isBlank()) {
      description = place.getName() + " es un lugar para descubrir en PlanIt.";
    }
    String ogDescription = description.length() <= 200
      ? description
      : description.substring(0, 199).stripTrailing() + "…";
    model.put("pageDescription", ogDescription);
    model.put("ogDescription", ogDescription);
    model.put("ogImage", imageOrNull(place.getImageUrl()));
  }

  /** La foto del lugar como og:image; vacia o en blanco no pinta un meta roto. */
  private static String imageOrNull(String imageUrl) {
    return Optional
      .ofNullable(imageUrl)
      .map(String::trim)
      .filter(image -> !image.isEmpty())
      .orElse(null);
  }

  private static boolean isUuid(String value) {
    return value != null && UUID_FORMAT.matcher(value).matches();
  }

  /** Defensivo como el CurrentUserControllerAdvice: el token anónimo cuenta como sin sesión. */
  private static boolean isLogged(Principal principal) {
    return principal != null && !(principal instanceof AnonymousAuthenticationToken);
  }

  /** [APL] De quién es el borrador que guarda la pestaña; null si no hay una cuenta a la que atarlo. */
  private UUID accountId(Principal principal) {
    if (!isLogged(principal)) {
      return null;
    }
    try {
      return this.userService.getByEmail(principal.getName()).getId();
    } catch (UserNotFoundException syntheticPrincipal) {
      return null;
    }
  }

  /** El 404 de la ficha: un id inexistente no es un error del servidor. */
  private static ModelAndView notFound() {
    return new ModelAndView(
      VIEW_ERROR,
      Map.of("errorTitle", NOT_FOUND_TITLE, "error", NOT_FOUND),
      HttpStatus.NOT_FOUND
    );
  }
}
