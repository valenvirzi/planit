package com.valhalla.presentation.landing;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.presentation.place.CategoryLabels;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

/**
 * Home pública de PlanIt. Expone el estado de sesión, metadatos de SEO, el itinerario del hero
 * (tomado de un plan público real cuando existe, o de un ejemplo editorial de Buenos Aires como
 * respaldo) y los conteos reales del catálogo.
 */
@Controller
public class LandingController {

  private static final String VIEW_LANDING = "pages/landing";
  private static final String DEFAULT_HERO_TITLE = "Un sábado por Buenos Aires";
  private static final String PLATFORM_USER_EMAIL = "app@planit.com";
  private static final int HERO_STOP_LIMIT = 3;
  private static final DateTimeFormatter HERO_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

  private static final String PAGE_TITLE =
    "PlanIt | Armá tu plan de un día y compartilo con un link";
  private static final String PAGE_DESCRIPTION =
    "PlanIt junta lugares de Buenos Aires en un itinerario con horarios y lo convierte en un link " +
    "público. Creá tu plan gratis y compartilo sin pedir cuentas.";

  /** Fila del itinerario ilustrativo: hora, nombre del lugar, categoría y dirección. */
  record HeroStop(String time, String place, String category, String address) {}

  private static final List<HeroStop> HERO_ITINERARY = List.of(
    new HeroStop("10:00", "Cafe Tortoni", "Café", "Av. de Mayo 825"),
    new HeroStop("13:30", "MALBA", "Museo", "Figueroa Alcorta 3415"),
    new HeroStop("17:30", "El Ateneo Grand Splendid", "Cultura", "Av. Santa Fe 1860")
  );

  private final PlaceService placeService;
  private final PlanService planService;

  @Autowired
  public LandingController(PlaceService placeService, PlanService planService) {
    this.placeService = placeService;
    this.planService = planService;
  }

  @GetMapping("/")
  public ModelAndView landing(@AuthenticationPrincipal UserDetails userDetails) {
    Map<String, Object> model = new ModelMap();
    boolean authenticated = userDetails != null;
    model.put("authenticated", authenticated);
    model.put(
      "isAdmin",
      authenticated &&
      userDetails.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))
    );

    model.put("pageTitle", PAGE_TITLE);
    model.put("pageDescription", PAGE_DESCRIPTION);

    Optional<Plan> featured = findFeaturedPublicPlan(userDetails);
    if (featured.isPresent()) {
      Plan plan = featured.get();
      model.put("heroPlanTitle", plan.getName());
      model.put("heroPlanUrl", "/plans/" + plan.getId() + "/public");
      model.put("heroItinerary", toHeroStops(plan));
    } else {
      model.put("heroPlanTitle", DEFAULT_HERO_TITLE);
      model.put("heroPlanUrl", null);
      model.put("heroItinerary", HERO_ITINERARY);
    }

    model.put("placeCount", placeService.getAllPlaces().size());
    model.put("categoryCount", PlaceCategory.values().length);

    return new ModelAndView(VIEW_LANDING, model);
  }

  private Optional<Plan> findFeaturedPublicPlan(UserDetails userDetails) {
    String viewerEmail = userDetails != null ? userDetails.getUsername() : null;
    List<Plan> candidates = planService
      .getPublicPlans()
      .stream()
      .filter(plan -> !isViewerBanned(plan, viewerEmail))
      .filter(plan -> hasRenderableStops(plan))
      .toList();
    return candidates
      .stream()
      .filter(this::isPlatformPlan)
      .findFirst()
      .or(() -> candidates.stream().findFirst());
  }

  private boolean isViewerBanned(Plan plan, String viewerEmail) {
    if (viewerEmail == null || plan.getBannedUsers() == null) {
      return false;
    }
    return plan
      .getBannedUsers()
      .stream()
      .anyMatch(user -> viewerEmail.equalsIgnoreCase(user.getEmail()));
  }

  private boolean hasRenderableStops(Plan plan) {
    return (
      plan.getPlanPlaces() != null &&
      plan.getPlanPlaces().stream().anyMatch(stop -> stop.getPlace() != null)
    );
  }

  private boolean isPlatformPlan(Plan plan) {
    return (
      plan.getAdministrator() != null &&
      PLATFORM_USER_EMAIL.equalsIgnoreCase(plan.getAdministrator().getEmail())
    );
  }

  private List<HeroStop> toHeroStops(Plan plan) {
    return plan
      .getPlanPlaces()
      .stream()
      .filter(stop -> stop.getPlace() != null)
      .limit(HERO_STOP_LIMIT)
      .map(this::toHeroStop)
      .toList();
  }

  private HeroStop toHeroStop(PlanPlace stop) {
    Place place = stop.getPlace();
    String time = stop.getVisitTime() != null ? stop.getVisitTime().format(HERO_TIME_FORMAT) : "—";
    String address = place.getAddress() != null ? place.getAddress() : "";
    return new HeroStop(
      time,
      place.getName(),
      CategoryLabels.labelOf(place.getCategory()),
      address
    );
  }
}
