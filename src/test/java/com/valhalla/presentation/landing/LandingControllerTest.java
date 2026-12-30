package com.valhalla.presentation.landing;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDiscovery;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.user.User;
import com.valhalla.presentation.city.CityLabels;
import com.valhalla.presentation.plan.PlanDates;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.servlet.ModelAndView;

public class LandingControllerTest {

  private static final Instant NOW = Instant.parse("2026-07-05T15:00:00Z");

  private PlaceService placeService;
  private PlanService planService;
  private LandingController controller;

  @BeforeEach
  public void setUp() {
    placeService = mock(PlaceService.class);
    planService = mock(PlanService.class);
    when(placeService.getAllPlaces()).thenReturn(List.of(new Place(), new Place()));
    when(planService.getPublicPlans()).thenReturn(List.of());
    controller =
      new LandingController(
        placeService,
        planService,
        new PlanDates(Clock.fixed(NOW, ZoneOffset.UTC)),
        new CityLabels()
      );
  }

  @Test
  @SuppressWarnings("unchecked")
  public void shouldReturnTheExampleOfTheCityWhenNoPublicPlanExists() {
    ModelAndView view = controller.landing(null, City.BUENOS_AIRES);

    assertThat(view.getViewName(), is("pages/landing"));
    assertThat(view.getModel().get("authenticated"), is(false));
    assertThat(view.getModel().get("isAdmin"), is(false));
    assertThat(view.getModel().get("heroPlanTitle"), is("Un sábado en Buenos Aires"));
    assertThat(view.getModel().get("heroPlanUrl"), is(nullValue()));
    assertThat(view.getModel().get("placeCount"), is(2L));
    assertThat(view.getModel().get("categoryCount"), is(PlaceCategory.values().length));

    List<LandingController.HeroStop> stops = (List<LandingController.HeroStop>) view
      .getModel()
      .get("heroItinerary");
    assertThat(stops, hasSize(3));
    assertThat(stops.get(0).place(), is("Café de la esquina"));
  }

  @Test
  public void shouldExposeRoleFlagsForAuthenticatedUsers() {
    UserDetails user = org.springframework.security.core.userdetails.User
      .withUsername("user@planit.demo")
      .password("x")
      .roles("USER")
      .build();
    ModelAndView userView = controller.landing(user, City.BUENOS_AIRES);
    assertThat(userView.getModel().get("authenticated"), is(true));
    assertThat(userView.getModel().get("isAdmin"), is(false));

    UserDetails admin = org.springframework.security.core.userdetails.User
      .withUsername("admin@planit.demo")
      .password("x")
      .roles("ADMIN")
      .build();
    ModelAndView adminView = controller.landing(admin, City.BUENOS_AIRES);
    assertThat(adminView.getModel().get("authenticated"), is(true));
    assertThat(adminView.getModel().get("isAdmin"), is(true));
  }

  @Test
  @SuppressWarnings("unchecked")
  public void shouldPreferPlatformShowcasePlanAndCapAtThreeStops() {
    Plan regular = planWithStops("regular@planit.demo", "Salida común", 2);
    Plan showcase = planWithStops(
      PlanDiscovery.PLANIT_EMAIL,
      "Agenda PlanIt: clásicos porteños",
      4
    );
    showcase.getPlanPlaces().get(1).setVisitTime(null);
    showcase.getPlanPlaces().get(1).getPlace().setAddress(null);
    when(planService.getPublicPlans()).thenReturn(List.of(regular, showcase));

    ModelAndView view = controller.landing(null, City.BUENOS_AIRES);

    assertThat(view.getModel().get("heroPlanTitle"), is("Agenda PlanIt: clásicos porteños"));
    assertThat(view.getModel().get("heroPlanUrl"), is("/plans/" + showcase.getId() + "/public"));

    List<LandingController.HeroStop> stops = (List<LandingController.HeroStop>) view
      .getModel()
      .get("heroItinerary");
    assertThat(stops, hasSize(3));
    assertThat(stops.get(0).time(), is("10:00"));
    assertThat(stops.get(0).category(), is("Café"));
    assertThat(stops.get(1).time(), is("—"));
    assertThat(stops.get(1).address(), is(""));
  }

  /** Quien mira Roma ve los planes y los lugares de Roma, no los de otra ciudad. */
  @Test
  public void shouldShowTheCityOfTheVisitor() {
    Plan inRome = planWithStops(PlanDiscovery.PLANIT_EMAIL, "Roma a pie", 1);
    inRome.setCity(City.ROME);
    Place roman = new Place();
    roman.setCity(City.ROME);
    when(placeService.getAllPlaces()).thenReturn(List.of(new Place(), new Place(), roman));
    when(planService.getPublicPlans())
      .thenReturn(List.of(planWithStops(PlanDiscovery.PLANIT_EMAIL, "Porteño", 1), inRome));

    ModelAndView view = controller.landing(null, City.ROME);

    assertThat(view.getModel().get("cityName"), is("Roma"));
    assertThat(view.getModel().get("heroPlanTitle"), is("Roma a pie"));
    assertThat(view.getModel().get("placeCount"), is(1L));
    assertThat(
      controller.landing(null, City.PARIS).getModel().get("heroPlanTitle"),
      is("Un sábado en París")
    );
  }

  @Test
  public void shouldNeverFeatureThePlanOfAnotherPerson() {
    when(planService.getPublicPlans())
      .thenReturn(List.of(planWithStops("other@planit.demo", "Tarde en Palermo", 2)));

    assertEditorialExample(controller.landing(null, City.BUENOS_AIRES));
  }

  @Test
  public void shouldSkipPlatformPlansWithoutStopsOrWhereTheViewerIsBanned() {
    Plan empty = planWithStops(PlanDiscovery.PLANIT_EMAIL, "Sin paradas", 0);
    Plan banned = planWithStops(PlanDiscovery.PLANIT_EMAIL, "Plan con baneo", 1);
    User bannedUser = new User();
    bannedUser.setEmail("viewer@planit.demo");
    banned.getBannedUsers().add(bannedUser);
    when(planService.getPublicPlans()).thenReturn(List.of(empty, banned));

    UserDetails viewer = org.springframework.security.core.userdetails.User
      .withUsername("viewer@planit.demo")
      .password("x")
      .roles("USER")
      .build();

    assertEditorialExample(controller.landing(viewer, City.BUENOS_AIRES));
    assertThat(
      controller.landing(null, City.BUENOS_AIRES).getModel().get("heroPlanTitle"),
      is("Plan con baneo")
    );
  }

  @Test
  public void shouldSkipPlatformPlansThatAlreadyHappened() {
    Plan past = planWithStops(PlanDiscovery.PLANIT_EMAIL, "Ya pasó", 1);
    past.setEventDate(LocalDate.of(2026, 7, 4));
    Plan today = planWithStops(PlanDiscovery.PLANIT_EMAIL, "Es hoy", 1);
    today.setEventDate(LocalDate.of(2026, 7, 5));

    when(planService.getPublicPlans()).thenReturn(List.of(past));
    assertEditorialExample(controller.landing(null, City.BUENOS_AIRES));

    when(planService.getPublicPlans()).thenReturn(List.of(past, today));
    assertThat(
      controller.landing(null, City.BUENOS_AIRES).getModel().get("heroPlanTitle"),
      is("Es hoy")
    );
  }

  private static void assertEditorialExample(ModelAndView view) {
    assertThat(view.getModel().get("heroPlanTitle"), is("Un sábado en Buenos Aires"));
    assertThat(view.getModel().get("heroPlanUrl"), is(nullValue()));
  }

  private static Plan planWithStops(String ownerEmail, String name, int count) {
    Plan plan = new Plan();
    plan.setId(UUID.randomUUID());
    plan.setName(name);
    User owner = new User();
    owner.setEmail(ownerEmail);
    plan.setAdministrator(owner);
    for (int i = 0; i < count; i++) {
      Place place = new Place();
      place.setName("Lugar " + (i + 1));
      place.setAddress("Calle " + (i + 1));
      place.setCategory(PlaceCategory.CAFE);
      PlanPlace stop = new PlanPlace();
      stop.setPlace(place);
      stop.setSortOrder(i + 1);
      stop.setVisitTime(LocalTime.of(10 + i, 0));
      plan.addPlanPlace(stop);
    }
    return plan;
  }
}
