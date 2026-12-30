package com.valhalla.presentation.plan;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.arrayContaining;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.valhalla.domain.bookmark.PlanBookmarkService;
import com.valhalla.domain.follow.FollowService;
import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDiscovery;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.rating.PlanRatingService;
import com.valhalla.domain.rating.RatingSummary;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.servlet.ModelAndView;

/**
 * Unit tests of {@link ForYouController}. The service is mocked; the feed moved out of
 * {@code PlanController} when the route became the top-level {@code GET /for-you}, visible with and
 * without session.
 */
public class ForYouControllerTest {

  private static final String OWNER_EMAIL = "dueno@test.com";
  private static final String PUBLIC_LIST_VIEW = "pages/plans/public-list";
  private static final UUID PLAN_ID = UUID.fromString("0192f0a1-0000-7000-8000-000000000007");
  private static final UUID OTHER_PLAN_ID = UUID.fromString("0192f0a1-0000-7000-8000-000000000008");
  private static final UUID MUSEUM_PLAN_ID = UUID.fromString(
    "0192f0a1-0000-7000-8000-000000000009"
  );
  private static final UUID VIEWER_ID = UUID.fromString("0192f0a1-0000-7000-8000-00000000000e");
  private static final UUID FOLLOWED_ID_A = UUID.fromString("0192f0a1-0000-7000-8000-000000000002");
  private static final UUID FOLLOWED_ID_B = UUID.fromString("0192f0a1-0000-7000-8000-000000000003");

  private ForYouController controller;
  private PlanService planServiceMock;
  private PlanRatingService planRatingServiceMock;
  private PlanBookmarkService planBookmarkServiceMock;
  private FollowService followServiceMock;
  private UserService userServiceMock;
  private Authentication authentication;

  @BeforeEach
  public void init() {
    this.planServiceMock = mock(PlanService.class);
    this.planRatingServiceMock = mock(PlanRatingService.class);
    this.planBookmarkServiceMock = mock(PlanBookmarkService.class);
    this.followServiceMock = mock(FollowService.class);
    this.userServiceMock = mock(UserService.class);
    this.controller =
      new ForYouController(
        this.planServiceMock,
        this.planRatingServiceMock,
        this.planBookmarkServiceMock,
        this.followServiceMock,
        this.userServiceMock,
        Clock.systemUTC()
      );
    this.authentication = new UsernamePasswordAuthenticationToken(OWNER_EMAIL, null);
    when(this.planRatingServiceMock.getSummariesByPlanId()).thenReturn(java.util.Map.of());
    when(this.planRatingServiceMock.getSummariesByPlanId(any())).thenReturn(java.util.Map.of());
  }

  // --- GET /for-you ---

  @Test
  public void U01_forYou_retornaLaVistaPublicListConUnaTarjetaPorPlanPublico() {
    // given
    List<Plan> planes = List.of(
      plan(PLAN_ID, "Buenos Aires para todos"),
      plan(OTHER_PLAN_ID, "Noche")
    );
    when(this.planServiceMock.getPublicPlans()).thenReturn(planes);

    // when
    ModelAndView view = forYou(this.authentication, null, null, null, null, null);

    // then
    assertThat(view.getViewName(), is(PUBLIC_LIST_VIEW));
    assertThat(cardsOf(view), hasSize(2));
    verify(this.planServiceMock, times(1)).getPublicPlans();
  }

  @Test
  public void U02_forYou_armaCadaTarjetaConLosCamposPublicosDelPlan() {
    // given
    Plan plan = plan(PLAN_ID, "Feria de San Telmo");
    plan.setDescription("Recorrido entre puestos");
    plan.setEventDate(LocalDate.of(2026, 12, 31));
    User administrator = new User();
    administrator.setFirstName("Ana");
    administrator.setLastName("Perez");
    administrator.setEmail("otra@persona.com");
    plan.setAdministrator(administrator);
    PlanPlace entry = new PlanPlace();
    Place place = new Place();
    place.setCategory(PlaceCategory.PARK);
    entry.setPlace(place);
    plan.addPlanPlace(entry);
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(plan));

    // when
    ModelAndView view = forYou(this.authentication, null, null, null, null, null);

    // then: nombre, descripcion, fecha, cantidad de lugares y administrador
    Map<?, ?> card = cardAt(view, 0);
    assertThat(card.get("id"), is(equalTo(PLAN_ID)));
    assertThat(card.get("name"), is(equalTo("Feria de San Telmo")));
    assertThat(card.get("description"), is(equalTo("Recorrido entre puestos")));
    assertThat(card.get("eventDate"), is(equalTo("2026-12-31")));
    assertThat(card.get("placeCount"), is(equalTo(1)));
    assertThat(card.get("administratorName"), is(equalTo("Ana Perez")));
    // la portada sale de la categoria de sus paradas (PlanCoversTest)
    assertThat(card.get("cover"), is(equalTo("/images/plans/cover-2.svg")));
    assertThat(card.get("byPlanIt"), is(false));
    // Sin calificaciones el agregado es count 0 y promedio null
    assertThat(card.get("ratingAverage"), is(nullValue()));
    assertThat(card.get("ratingCount"), is(equalTo(0L)));
  }

  @Test
  public void U02e_forYou_laTarjetaExponeElAgregadoDeCalificaciones() {
    // given: dos calificaciones, promedio 4.25 → la tarjeta muestra 4.3 (un decimal)
    Plan plan = plan(PLAN_ID, "Plan calificado");
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(plan));
    when(this.planRatingServiceMock.getSummariesByPlanId(List.of(PLAN_ID)))
      .thenReturn(Map.of(PLAN_ID, new RatingSummary(PLAN_ID, 4.25, 12L)));

    // when
    Map<?, ?> card = cardAt(forYou(this.authentication, null, null, null, null, null), 0);

    // then: el agregado sale al feed, jamas la autoria de los votantes
    assertThat(card.get("ratingAverage"), is(equalTo(4.3)));
    assertThat(card.get("ratingCount"), is(equalTo(12L)));
  }

  @Test
  public void U02b_forYou_unPlanPropioNoApareceEnElListado() {
    // given: el plan es del usuario logueado (dueno@test.com)
    Plan plan = plan(PLAN_ID, "Mi plan propio");
    User administrator = new User();
    administrator.setEmail(OWNER_EMAIL);
    plan.setAdministrator(administrator);
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(plan));

    // when
    ModelAndView view = forYou(this.authentication, null, null, null, null, null);

    // then: el feed es para descubrir planes de otros: el propio queda fuera
    assertThat(cardsOf(view), is(empty()));
  }

  @Test
  public void U02c_forYou_unVisitanteVeTodosLosPlanesPublicosSinFiltroDePropios() {
    // given: sin sesion el principal es un AnonymousAuthenticationToken ("anonymousUser")
    Plan plan = plan(PLAN_ID, "Plan de otro");
    User administrator = new User();
    administrator.setEmail("otro@test.com");
    plan.setAdministrator(administrator);
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(plan));
    Authentication anon = new AnonymousAuthenticationToken(
      "key",
      "anonymousUser",
      AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")
    );

    // when
    ModelAndView view = forYou(anon, null, null, null, null, null);

    // then: el visitante no tiene planes propios, el filtro no le saca nada
    assertThat(cardsOf(view), hasSize(1));
  }

  @Test
  public void U02d_forYou_sinPrincipalElFiltroDePropiosNoTiraNada() {
    // given: cadena de seguridad sin anonymous habilitado deja el principal en null
    Plan plan = plan(PLAN_ID, "Plan visible");
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(plan));

    // when
    ModelAndView view = forYou(null, null, null, null, null, null);

    // then
    assertThat(cardsOf(view), hasSize(1));
  }

  @Test
  public void U03_forYou_conLaBaseVaciaDevuelveLaListaVaciaSinError() {
    // given
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of());

    // when
    ModelAndView view = forYou(this.authentication, null, null, null, null, null);

    // then: el estado vacio lo decide la vista, el controller no lanza nada
    assertThat(view.getViewName(), is(PUBLIC_LIST_VIEW));
    assertThat(cardsOf(view), is(empty()));
    verify(this.planServiceMock, times(1)).getPublicPlans();
  }

  @Test
  public void U04_forYou_noExponeShortCodeNiEmailsNiParticipantes() {
    // given: un plan publico con todo lo que el feed no puede mostrar
    Plan plan = plan(PLAN_ID, "Plan con secretos");
    plan.setShortCode("SECRET01");
    User administrator = new User();
    administrator.setFirstName("Ana");
    administrator.setLastName("Perez");
    administrator.setEmail("ana@privado.com");
    plan.setAdministrator(administrator);
    User participant = new User();
    participant.setEmail("invitado@privado.com");
    plan.getParticipants().add(participant);
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(plan));

    // when
    ModelAndView view = forYou(this.authentication, null, null, null, null, null);
    Map<?, ?> card = cardAt(view, 0);

    // then: ni la clave del codigo, ni rastro de los emails en los valores
    List<String> keys = card.keySet().stream().map(String::valueOf).toList();
    assertThat(
      keys,
      is(
        equalTo(
          List.of(
            "id",
            "name",
            "description",
            "eventDate",
            "placeCount",
            "administratorName",
            "administratorId",
            "cover",
            "ratingAverage",
            "ratingCount",
            "bookmarked",
            "bookmarkCount",
            "byPlanIt",
            "city",
            "lastDay"
          )
        )
      )
    );
    String values = card.values().stream().map(String::valueOf).collect(Collectors.joining(" "));
    assertThat(values, not(containsString("SECRET01")));
    assertThat(values, not(containsString("ana@privado.com")));
    assertThat(values, not(containsString("invitado@privado.com")));
  }

  @Test
  public void U04b_forYou_unAdministradorSinNombreNoFiltraSuEmail() {
    // given: el seed de E2E reinserta usuarios sin nombre, y el listado no puede filtrar el email
    Plan plan = plan(PLAN_ID, "Plan con administrador sin nombre");
    User administrator = new User();
    administrator.setEmail("anonimo@privado.com");
    plan.setAdministrator(administrator);
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(plan));

    // when
    Map<?, ?> card = cardAt(forYou(this.authentication, null, null, null, null, null), 0);

    // then: el nombre de administrador queda vacio, nunca el email
    assertThat(card.get("administratorName"), is(equalTo("")));
  }

  // --- Estado de Guardados en las cards del feed ---

  @Test
  public void T_MARK_003a_forYou_marcaConBookmarkedLosPlanesQueElUsuarioGuardo() {
    // given
    Plan saved = plan(PLAN_ID, "Guardado");
    Plan other = plan(OTHER_PLAN_ID, "No guardado");
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(saved, other));
    when(this.planBookmarkServiceMock.getBookmarkedPlanIds(OWNER_EMAIL))
      .thenReturn(Set.of(PLAN_ID));

    // when
    ModelAndView view = forYou(signedInAuthentication(), null, null, null, null, null);

    // then
    assertThat(view.getModel().get("canBookmark"), is(true));
    assertThat(cardAt(view, 0).get("bookmarked"), is(true));
    assertThat(cardAt(view, 1).get("bookmarked"), is(false));
  }

  @Test
  public void T_MARK_003b_forYou_anonimoNoOfreceGuardarNiConsultaGuardados() {
    // given
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(plan(PLAN_ID, "Publico")));
    Authentication anonymous = new AnonymousAuthenticationToken(
      "key",
      "anonymousUser",
      AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")
    );

    // when
    ModelAndView view = forYou(anonymous, null, null, null, null, null);

    // then: sin sesion no hay control, no un control que rebote al login. La cifra si es
    // publica: se consulta el agregado, nunca el estado personal de Guardados.
    assertThat(view.getModel().get("canBookmark"), is(false));
    assertThat(cardAt(view, 0).get("bookmarked"), is(false));
    verify(this.planBookmarkServiceMock).getBookmarkCounts(List.of(PLAN_ID));
    verify(this.planBookmarkServiceMock, never()).getBookmarkedPlanIds(any());
  }

  private static Authentication signedInAuthentication() {
    return new UsernamePasswordAuthenticationToken(
      new org.springframework.security.core.userdetails.User(
        OWNER_EMAIL,
        "n/a",
        AuthorityUtils.createAuthorityList("ROLE_USER")
      ),
      "n/a"
    );
  }

  // --- GET /for-you con busqueda, filtros y orden ---

  @Test
  public void U19_forYou_pasaLosParametrosAlDescubrimientoYDevuelveElListadoFiltrado() {
    // given: solo el primero matchea texto, categoria y fecha a la vez
    LocalDate today = City.ORIGINAL.today(Clock.systemUTC());
    Plan match = plan(MUSEUM_PLAN_ID, "Noche de museo", "Museo y bar", today.plusDays(3));
    addPlace(match, PlaceCategory.BAR);
    Plan wrongCategory = plan(OTHER_PLAN_ID, "Museo sin bar", "Museo", today.plusDays(3));
    addPlace(wrongCategory, PlaceCategory.MUSEUM);
    Plan wrongDate = plan(PLAN_ID, "Museo viejo", "Museo y bar", today.minusDays(1));
    addPlace(wrongDate, PlaceCategory.BAR);
    when(this.planServiceMock.getPublicPlans())
      .thenReturn(List.of(match, wrongCategory, wrongDate));

    // when
    ModelAndView view = forYou(this.authentication, "museo", "BAR", "upcoming", "date", null);

    // then: un solo plan. Para ordenar por fecha los participantes
    // no hacen falta; los summaries se piden solo para la ventana visible.
    assertThat(cardsOf(view), hasSize(1));
    assertThat(cardAt(view, 0).get("id"), is(equalTo(MUSEUM_PLAN_ID)));
    verify(this.planRatingServiceMock, times(1)).getSummariesByPlanId(List.of(MUSEUM_PLAN_ID));
    verify(this.planServiceMock, never()).getParticipantCounts(any());
  }

  @Test
  public void U20_forYou_elModeloExponeLosValoresAplicadosYFiltersApplied() {
    // when: texto con espacios, categoria en minusculas y order/fecha explicitos
    ModelAndView view = forYou(this.authentication, "  museo  ", "bar", "past", "name", null);

    // then: el formulario refleja lo aplicado, normalizado
    assertThat(view.getModel().get("q"), is(equalTo("museo")));
    assertThat(view.getModel().get("selectedCategory"), is(equalTo("BAR")));
    assertThat(view.getModel().get("selectedWhen"), is(equalTo("past")));
    assertThat(view.getModel().get("selectedSort"), is(equalTo("name")));
    assertThat(view.getModel().get("filtersApplied"), is(equalTo(true)));
    assertThat(
      (PlaceCategory[]) view.getModel().get("categories"),
      is(arrayContaining(PlaceCategory.values()))
    );
  }

  @Test
  public void U21_forYou_parametrosNulosOInvalidosNoLanzanYNoFiltran() {
    // given
    when(this.planServiceMock.getPublicPlans())
      .thenReturn(List.of(plan(PLAN_ID, "Plan visible"), plan(OTHER_PLAN_ID, "Otro plan")));

    // when: todos nulos, y despues basura en categoria, fecha y orden
    ModelAndView nulls = forYou(this.authentication, null, null, null, null, null);
    ModelAndView invalid = forYou(this.authentication, "  ", "NOPE", "ever", "random", null);

    // then: la pagina no rompe y el listado queda sin filtros
    assertThat(cardsOf(nulls), hasSize(2));
    assertThat(cardsOf(invalid), hasSize(2));
    assertThat(invalid.getModel().get("selectedCategory"), is(equalTo("")));
    assertThat(invalid.getModel().get("selectedWhen"), is(equalTo("all")));
    assertThat(invalid.getModel().get("selectedSort"), is(equalTo("popular")));
    assertThat(invalid.getModel().get("filtersApplied"), is(equalTo(false)));
  }

  @Test
  public void U22_forYou_conFiltrosYSinResultadosMarcaFiltersAppliedYListaVacia() {
    // given
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(plan(PLAN_ID, "Museo de Arte")));

    // when
    ModelAndView view = forYou(this.authentication, "zzz", null, null, null, null);

    // then: la vista elige el estado vacio propio de los filtros
    assertThat(cardsOf(view), is(empty()));
    assertThat(view.getModel().get("filtersApplied"), is(equalTo(true)));
  }

  /** El destacado sale de lo que la persona puede abrir, y su tarjeta lo identifica. */
  @Test
  public void forYou_enPopularesDestacaUnSoloPlanDePlanItQueLaPersonaPuedeAbrir() {
    Plan byUser = plan(OTHER_PLAN_ID, "De un usuario");
    Plan banned = plan(PLAN_ID, "De PlanIt, vedado");
    banned.setAdministrator(user(VIEWER_ID, PlanDiscovery.PLANIT_EMAIL));
    banned.getBannedUsers().add(user(FOLLOWED_ID_A, OWNER_EMAIL));
    Plan highlighted = plan(MUSEUM_PLAN_ID, "De PlanIt");
    highlighted.setAdministrator(user(VIEWER_ID, PlanDiscovery.PLANIT_EMAIL));
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(byUser, banned, highlighted));
    when(this.planServiceMock.orderPublicPlanIdsByPopularity(any()))
      .thenReturn(List.of(OTHER_PLAN_ID, PLAN_ID, MUSEUM_PLAN_ID));

    ModelAndView view = forYou(this.authentication, null, null, null, null, null);

    assertThat(cardsOf(view), hasSize(2));
    assertThat(cardAt(view, 0).get("id"), is(equalTo(MUSEUM_PLAN_ID)));
    assertThat(cardAt(view, 0).get("byPlanIt"), is(true));
    assertThat(cardAt(view, 1).get("id"), is(equalTo(OTHER_PLAN_ID)));
    assertThat(cardAt(view, 1).get("byPlanIt"), is(false));
  }

  // --- GET /for-you?scope=following ---

  @Test
  public void U11_forYou_scopeFollowingPideLosPlanesDeLosSeguidosYMantieneFiltrosYOrden() {
    // given: el usuario de la sesion sigue a dos autores
    LocalDate today = City.ORIGINAL.today(Clock.systemUTC());
    UUID viewerId = VIEWER_ID;
    Plan match = plan(MUSEUM_PLAN_ID, "Noche de museo", "Museo y bar", today.plusDays(3));
    addPlace(match, PlaceCategory.BAR);
    Plan wrongCategory = plan(OTHER_PLAN_ID, "Museo sin bar", "Museo", today.plusDays(3));
    addPlace(wrongCategory, PlaceCategory.MUSEUM);
    Plan wrongDate = plan(PLAN_ID, "Museo viejo", "Museo y bar", today.minusDays(1));
    addPlace(wrongDate, PlaceCategory.BAR);
    Authentication session = authenticated(OWNER_EMAIL);
    when(this.userServiceMock.getByEmail(OWNER_EMAIL)).thenReturn(user(viewerId, OWNER_EMAIL));
    when(this.followServiceMock.followedIds(viewerId))
      .thenReturn(List.of(FOLLOWED_ID_A, FOLLOWED_ID_B));
    when(this.planServiceMock.getPublicPlansByAdministrators(List.of(FOLLOWED_ID_A, FOLLOWED_ID_B)))
      .thenReturn(List.of(match, wrongCategory, wrongDate));

    // when: scope con mayusculas y espacios; los filtros y el orden siguen mandando
    ModelAndView view = forYou(session, "museo", "BAR", "upcoming", "date", " Following ");

    // then: solo el plan que matchea, del conjunto de autores seguidos
    assertThat(cardsOf(view), hasSize(1));
    assertThat(cardAt(view, 0).get("id"), is(equalTo(MUSEUM_PLAN_ID)));
    assertThat(view.getModel().get("followingScope"), is(true));
    assertThat(view.getModel().get("followsNobody"), is(false));
    assertThat(view.getModel().get("selectedSort"), is(equalTo("date")));
    assertThat(view.getModel().get("filtersApplied"), is(equalTo(true)));
    verify(this.planServiceMock, times(1))
      .getPublicPlansByAdministrators(List.of(FOLLOWED_ID_A, FOLLOWED_ID_B));
    verify(this.planServiceMock, never()).getPublicPlans();
    verify(this.planServiceMock, never()).getParticipantCounts(any());
    verify(this.planRatingServiceMock, times(1)).getSummariesByPlanId(List.of(MUSEUM_PLAN_ID));
  }

  @Test
  public void U12_forYou_scopeFollowingSinSeguidosMarcaElEstadoVacioPropio() {
    // given: el usuario de la sesion no sigue a nadie
    UUID viewerId = VIEWER_ID;
    Authentication session = authenticated(OWNER_EMAIL);
    when(this.userServiceMock.getByEmail(OWNER_EMAIL)).thenReturn(user(viewerId, OWNER_EMAIL));
    when(this.followServiceMock.followedIds(viewerId)).thenReturn(List.of());
    when(this.planServiceMock.getPublicPlansByAdministrators(List.of())).thenReturn(List.of());

    // when
    ModelAndView view = forYou(session, null, null, null, null, "following");

    // then: la vista elige "Todavia no seguis a nadie", no el vacio general ni el de filtros
    assertThat(view.getViewName(), is(PUBLIC_LIST_VIEW));
    assertThat(cardsOf(view), is(empty()));
    assertThat(view.getModel().get("followingScope"), is(true));
    assertThat(view.getModel().get("followsNobody"), is(true));
    verify(this.planServiceMock, never()).getPublicPlans();
  }

  @Test
  public void U12b_forYou_scopeFollowingSinSesionRedirigeAlLoginConVueltaAlScope() {
    // given: anonimo con la pestana Siguiendo en la URL
    Authentication anon = new AnonymousAuthenticationToken(
      "key",
      "anonymousUser",
      AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")
    );

    // when
    ModelAndView view = forYou(anon, null, null, null, null, "following");

    // then: soft gate, no 403
    assertThat(
      view.getViewName(),
      is(equalTo("redirect:/auth/login?redirect=/for-you%3Fscope%3Dfollowing"))
    );

    // given: cadena de seguridad sin anonymous habilitado, el principal llega en null
    // when
    ModelAndView noPrincipal = forYou(null, null, null, null, null, "following");

    // then: mismo soft gate, sin resolver un usuario que no existe
    assertThat(
      noPrincipal.getViewName(),
      is(equalTo("redirect:/auth/login?redirect=/for-you%3Fscope%3Dfollowing"))
    );
    verify(this.userServiceMock, never()).getByEmail(anyString());
  }

  @Test
  public void U12c_forYou_unScopeDesconocidoCaeAlFeedCompleto() {
    // given
    when(this.planServiceMock.getPublicPlans()).thenReturn(List.of(plan(PLAN_ID, "Plan visible")));

    // when
    ModelAndView view = forYou(this.authentication, null, null, null, null, "otro");

    // then: el unico valor con efecto es "following"
    assertThat(cardsOf(view), hasSize(1));
    assertThat(view.getModel().get("followingScope"), is(false));
    assertThat(view.getModel().get("followsNobody"), is(false));
    verify(this.followServiceMock, never()).followedIds(any(UUID.class));
    verify(this.userServiceMock, never()).getByEmail(anyString());
  }

  /** 01:30 UTC del 5 de julio son las 22:30 del 4 en Buenos Aires: el plan de esa noche sigue. */
  @Test
  public void tonightsPlanIsStillUpcomingWhenTheServerIsAlreadyInTomorrow() {
    Clock lateNight = Clock.fixed(Instant.parse("2026-07-05T01:30:00Z"), ZoneOffset.UTC);
    ForYouController tonight = new ForYouController(
      this.planServiceMock,
      this.planRatingServiceMock,
      this.planBookmarkServiceMock,
      this.followServiceMock,
      this.userServiceMock,
      lateNight
    );
    when(this.planServiceMock.getPublicPlans())
      .thenReturn(List.of(plan(PLAN_ID, "Esta noche", "", LocalDate.of(2026, 7, 4))));

    assertThat(
      cardsOf(tonight.forYou(this.authentication, Map.of("when", "upcoming"), City.BUENOS_AIRES)),
      hasSize(1)
    );
    assertThat(
      cardsOf(tonight.forYou(this.authentication, Map.of("when", "past"), City.BUENOS_AIRES)),
      hasSize(0)
    );
  }

  private Plan plan(UUID id, String name) {
    Plan plan = new Plan();
    plan.setId(id);
    plan.setName(name);
    return plan;
  }

  private Plan plan(UUID id, String name, String description, LocalDate eventDate) {
    Plan plan = plan(id, name);
    plan.setDescription(description);
    plan.setEventDate(eventDate);
    return plan;
  }

  private static void addPlace(Plan plan, PlaceCategory category) {
    Place place = new Place();
    place.setCategory(category);
    PlanPlace entry = new PlanPlace();
    entry.setPlace(place);
    plan.addPlanPlace(entry);
  }

  private static List<?> cardsOf(ModelAndView view) {
    return (List<?>) view.getModel().get("publicPlans");
  }

  private static Map<?, ?> cardAt(ModelAndView view, int index) {
    return (Map<?, ?>) cardsOf(view).get(index);
  }

  /** Sesion real: el principal es un {@code UserDetails} cuyo nombre es el email. */
  private static Authentication authenticated(String email) {
    return new UsernamePasswordAuthenticationToken(
      new org.springframework.security.core.userdetails.User(email, "n/a", List.of()),
      null,
      AuthorityUtils.createAuthorityList("ROLE_USER")
    );
  }

  private static User user(UUID id, String email) {
    User user = new User();
    user.setId(id);
    user.setEmail(email);
    return user;
  }

  /** Los planes de prueba son de Buenos Aires: se los mira desde ahí. */
  private ModelAndView forYou(
    Authentication authentication,
    String queryText,
    String category,
    String when,
    String sort,
    String scope
  ) {
    Map<String, String> params = new HashMap<>();
    params.put("q", queryText);
    params.put("category", category);
    params.put("when", when);
    params.put("sort", sort);
    params.put("scope", scope);
    return this.controller.forYou(authentication, params, City.BUENOS_AIRES);
  }
}
