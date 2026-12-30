package com.valhalla.presentation.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.valhalla.domain.exception.UserNotFoundException;
import com.valhalla.domain.place.City;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.plan.PlanSettings;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserService;
import com.valhalla.presentation.city.CityLabels;
import java.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.web.servlet.ModelAndView;

public class PlaceControllerTest {

  /** Las diez de la noche del 11 en Buenos Aires, que en UTC ya es el 12. */
  private static final Clock LATE_AT_NIGHT = Clock.fixed(
    Instant.parse("2026-11-12T01:00:00Z"),
    ZoneOffset.UTC
  );

  private static final String EMAIL = "someone@unlam.edu.ar";
  private static final UUID ACCOUNT_ID = UUID.fromString("0192f0a1-0000-7000-8000-000000000001");

  private PlaceController controller;

  @BeforeEach
  public void init() {
    // El controller gano PlaceService y PlanService para la ficha /places/{id}; el
    // listado de /explore no los toca, asi que mocks alcanzan para esta unit test.
    User account = new User();
    account.setId(ACCOUNT_ID);
    UserService userService = mock(UserService.class);
    when(userService.getByEmail(EMAIL)).thenReturn(account);
    when(userService.getByEmail("sin.cuenta@unlam.edu.ar")).thenThrow(new UserNotFoundException());
    controller =
      new PlaceController(
        mock(PlaceService.class),
        mock(PlanService.class),
        userService,
        new CityLabels(),
        LATE_AT_NIGHT
      );
  }

  @Test
  public void shouldReturnTheExploreView() {
    ModelAndView result = controller.listPlaces(null, City.BUENOS_AIRES, null);

    assertThat(result.getViewName(), is(equalTo("pages/places/list")));
  }

  /**
   * El listado de /explore lo arma el JS pidiendo /api/places: el catalogo en el modelo es una
   * lectura que ningun template consume.
   */
  @Test
  public void shouldNotPutTheCatalogueInTheModel() {
    ModelAndView result = controller.listPlaces(null, City.BUENOS_AIRES, null);

    assertThat(result.getModel().get("places"), is(nullValue()));
    assertThat(result.getModel().get("categories"), is(nullValue()));
  }

  @Test
  public void shouldBuildTheCreatePlanPanelForTheView() {
    ModelAndView result = controller.listPlaces(null, City.BUENOS_AIRES, null);

    assertThat(result.getModel().get("defaultPlanSettings"), is(instanceOf(PlanSettings.class)));
    Map<?, ?> cityToday = (Map<?, ?>) result.getModel().get("cityToday");
    assertThat(cityToday.get(City.BUENOS_AIRES), is(equalTo("2026-11-11")));
    assertThat(cityToday.get(City.ROME), is(equalTo("2026-11-12")));
    assertThat(result.getModel().get("isLogged"), is(equalTo(false)));
  }

  /** La sesion es el gate del picker del panel de detalle: sin ella no se pinta. */
  @Test
  public void shouldMarkTheExploreViewAsLoggedForARealSession() {
    Principal user = new UsernamePasswordAuthenticationToken(
      EMAIL,
      "secret",
      AuthorityUtils.NO_AUTHORITIES
    );

    ModelAndView result = controller.listPlaces(null, City.BUENOS_AIRES, user);

    assertThat(result.getModel().get("isLogged"), is(equalTo(true)));
  }

  /** El borrador que guarda la pestaña es de una cuenta: sin una a la que atarlo no hay id. */
  @Test
  public void shouldSayWhoseDraftThePageKeeps() {
    assertThat(
      controller.listPlaces(null, City.BUENOS_AIRES, null).getModel().get("accountId"),
      is(nullValue())
    );
    assertThat(
      controller.listPlaces(null, City.BUENOS_AIRES, session(EMAIL)).getModel().get("accountId"),
      is(equalTo(ACCOUNT_ID))
    );
    assertThat(
      controller
        .listPlaces(null, City.BUENOS_AIRES, session("sin.cuenta@unlam.edu.ar"))
        .getModel()
        .get("accountId"),
      is(nullValue())
    );
  }

  private static Principal session(String email) {
    return new UsernamePasswordAuthenticationToken(email, "secret", AuthorityUtils.NO_AUTHORITIES);
  }

  /** Con sesion, pedir la creacion sirve la misma pagina; el formulario lo abre el JS. */
  @Test
  public void shouldServeTheExploreViewWhenASignedInUserAsksToCreateAPlan() {
    Principal user = new UsernamePasswordAuthenticationToken(
      EMAIL,
      "secret",
      AuthorityUtils.NO_AUTHORITIES
    );

    ModelAndView result = controller.createPlan(null, City.BUENOS_AIRES, user);

    assertThat(result.getViewName(), is(equalTo("pages/places/list")));
    assertThat(result.getModel().get("isLogged"), is(equalTo(true)));
  }

  /** Sin sesion pasa por el login, que conserva a donde volver. */
  @Test
  public void shouldSendAnonymousVisitorsToLoginAndBackToTheCreation() {
    ModelAndView result = controller.createPlan(null, City.BUENOS_AIRES, null);

    assertThat(
      result.getViewName(),
      is(equalTo("redirect:/auth/login?redirect=%2Fexplore%3Fcreate"))
    );
  }

  /** El lugar elegido viaja en la vuelta solo si es un id. */
  @Test
  public void shouldKeepOnlyAWellFormedPlaceInTheWayBack() {
    String id = "3f2b8c1e-0d4a-4c6b-9a57-1c2d3e4f5a6b";

    assertThat(
      controller.createPlan(id, City.BUENOS_AIRES, null).getViewName(),
      is(equalTo("redirect:/auth/login?redirect=%2Fexplore%3Fcreate%26place%3D" + id))
    );
    assertThat(
      controller.createPlan("no-es-un-id&x=1", City.BUENOS_AIRES, null).getViewName(),
      is(equalTo("redirect:/auth/login?redirect=%2Fexplore%3Fcreate"))
    );
  }

  /** El token anonimo de Spring Security tambien cuenta como sin sesion. */
  @Test
  public void shouldTreatTheAnonymousTokenAsLoggedOut() {
    Authentication anonymous = new AnonymousAuthenticationToken(
      "key",
      "anonymousUser",
      AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")
    );

    ModelAndView result = controller.listPlaces(null, City.BUENOS_AIRES, anonymous);

    assertThat(result.getModel().get("isLogged"), is(equalTo(false)));
  }
}
