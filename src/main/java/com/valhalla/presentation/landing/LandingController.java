package com.valhalla.presentation.landing;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDiscovery;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.language.Texts;
import com.valhalla.presentation.city.CityLabels;
import com.valhalla.presentation.place.CategoryLabels;
import com.valhalla.presentation.plan.PlanDates;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

/**
 * Home pública de PlanIt. Expone el estado de sesión, metadatos de SEO, el itinerario del hero
 * (de un plan público de PlanIt cuando hay uno, o de un ejemplo como respaldo) y los
 * conteos reales del catálogo, todo de la ciudad de quien visita.
 */
@Controller
public class LandingController {

  private static final String VIEW_LANDING = "pages/landing";
  private static final int HERO_STOP_LIMIT = 3;
  private static final DateTimeFormatter HERO_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

  /** Fila del itinerario ilustrativo: hora, nombre del lugar, categoría y dirección. */
  record HeroStop(String time, String place, String category, String address) {}

  private final PlaceService placeService;
  private final PlanService planService;
  private final PlanDates planDates;
  private final CityLabels cityLabels;

  @Autowired
  public LandingController(
    PlaceService placeService,
    PlanService planService,
    PlanDates planDates,
    CityLabels cityLabels
  ) {
    this.placeService = placeService;
    this.planService = planService;
    this.planDates = planDates;
    this.cityLabels = cityLabels;
  }

  @GetMapping("/")
  public ModelAndView landing(@AuthenticationPrincipal UserDetails userDetails, City visitorCity) {
    Map<String, Object> model = new ModelMap();
    boolean authenticated = userDetails != null;
    model.put("authenticated", authenticated);
    model.put(
      "isAdmin",
      authenticated &&
      userDetails.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))
    );

    model.put("pageTitle", Texts.get("landing.page-title"));
    model.put("pageDescription", Texts.get("landing.page-description"));

    String cityName = cityLabels.of(visitorCity);
    model.put("cityName", cityName);
    model.put(
      "cityNames",
      cityLabels.sorted().stream().map(cityLabels::of).collect(Collectors.joining(", "))
    );

    Optional<Plan> featured = findFeaturedPlan(userDetails, visitorCity);
    if (featured.isPresent()) {
      Plan plan = featured.get();
      model.put("heroPlanTitle", plan.getName());
      model.put("heroPlanUrl", "/plans/" + plan.getId() + "/public");
      model.put("heroItinerary", toHeroStops(plan));
    } else {
      model.put("heroPlanTitle", Texts.get("landing.hero.default-title", cityName));
      model.put("heroPlanUrl", null);
      model.put("heroItinerary", defaultHeroItinerary());
    }

    model.put(
      "placeCount",
      placeService.getAllPlaces().stream().filter(place -> place.getCity() == visitorCity).count()
    );
    model.put("categoryCount", PlaceCategory.values().length);

    return new ModelAndView(VIEW_LANDING, model);
  }

  /** Respaldo editorial cuando todavía no hay un plan público de PlanIt para mostrar. */
  private List<HeroStop> defaultHeroItinerary() {
    return List.of(
      new HeroStop(
        "10:00",
        Texts.get("landing.hero.example.1.place"),
        CategoryLabels.labelOf(PlaceCategory.CAFE),
        ""
      ),
      new HeroStop(
        "13:30",
        Texts.get("landing.hero.example.2.place"),
        CategoryLabels.labelOf(PlaceCategory.MUSEUM),
        ""
      ),
      new HeroStop(
        "17:30",
        Texts.get("landing.hero.example.3.place"),
        CategoryLabels.labelOf(PlaceCategory.CULTURE),
        ""
      )
    );
  }

  /** Solo planes de PlanIt: la home no muestra el plan de una persona que no lo pidió. */
  private Optional<Plan> findFeaturedPlan(UserDetails userDetails, City city) {
    String viewerEmail = userDetails != null ? userDetails.getUsername() : null;
    return planService
      .getPublicPlans()
      .stream()
      .filter(PlanDiscovery::isPlanIt)
      .filter(plan -> plan.getCity() == city)
      .filter(plan -> !planDates.isPast(plan))
      .filter(plan -> !plan.isBanned(viewerEmail))
      .filter(this::hasRenderableStops)
      .findFirst();
  }

  private boolean hasRenderableStops(Plan plan) {
    return plan.getPlanPlaces().stream().anyMatch(stop -> stop.getPlace() != null);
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
