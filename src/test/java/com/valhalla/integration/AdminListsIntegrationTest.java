package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.paging.ResultPage;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.domain.user.UserService;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Los tres listados del panel: la búsqueda y los filtros corren en la consulta, y cada acción
 * vuelve a la página de resultados de la que salió.
 */
@WebIntegrationTest
@Transactional
public class AdminListsIntegrationTest {

  private static final String ADMIN_EMAIL = "admin@unlam.edu.ar";
  private static final int SIZE = 25;

  @Autowired
  private WebApplicationContext wac;

  @Autowired
  private UserService userService;

  @Autowired
  private UserRepository userRepository;

  @Autowired
  private PlaceService placeService;

  @Autowired
  private PlaceRepository placeRepository;

  @Autowired
  private PlanService planService;

  @Autowired
  private PlanRepository planRepository;

  private MockMvc mockMvc;

  @BeforeEach
  public void setUp() {
    this.mockMvc = MockMvcBuilders.webAppContextSetup(this.wac).apply(springSecurity()).build();
  }

  // --- Usuarios ---

  @Test
  public void usersAreFoundByFullNameOrEmailWithoutAccents() {
    User jose = givenUser("José", "Ñandúbay", "correo.uno@lista.test", "USER");
    User ana = givenUser("Ana", "Ñandúbay", "Correo.Dos@lista.test", "ADMIN");

    assertThat(users("  JOSE   nandubay ", null, null).items(), contains(jose));
    assertThat(users("josé ñandú", null, null).items(), contains(jose));
    assertThat(users("correo.dos@LISTA", null, null).items(), contains(ana));
    assertThat(users("nandubay", null, null).items(), contains(ana, jose));
    assertThat(users("nandubay", "ADMIN", null).items(), contains(ana));
    // Un comodín de la consulta es un carácter más, no "cualquier cosa".
    assertThat(users("jos_ nandubay", null, null).items(), is(empty()));
    assertThat(users("%nandubay", null, null).items(), is(empty()));
  }

  @Test
  public void deactivatedAndNamelessUsersStayInTheList() {
    User inactive = givenUser(null, null, "sin.nombre@lista.test", "USER");
    inactive.setActive(false);
    userRepository.save(inactive);
    User active = givenUser("Bruno", null, "bruno@lista.test", "USER");

    assertThat(users("@lista.test", null, null).items(), contains(inactive, active));
    assertThat(users("@lista.test", null, false).items(), contains(inactive));
    assertThat(users("@lista.test", null, true).items(), contains(active));
  }

  @Test
  public void aPagePastTheEndIsTheLastOne() {
    for (int index = 0; index < 5; index++) {
      givenUser("Página", "Persona " + index, "pagina" + index + "@lista.test", "USER");
    }

    ResultPage<User> last = userService.search("pagina persona", null, null, 9, 2);

    assertThat(last.number(), is(3));
    assertThat(last.matches(), is(5L));
    assertThat(last.items().stream().map(User::getLastName).toList(), contains("Persona 4"));
    assertThat(last.total(), is((long) userRepository.findAll().size()));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void theUsersListShowsWhatIsAppliedAndOffersToClearIt() throws Exception {
    givenUser("José", "Ñandúbay", "correo.uno@lista.test", "USER");

    list("/admin/users?q=jose%20nandubay&role=USER&status=active")
      .andExpect(content().string(containsString("value=\"jose nandubay\"")))
      .andExpect(content().string(containsString("<option value=\"USER\" selected=\"selected\">")))
      .andExpect(content().string(containsString("1 usuario · ")))
      .andExpect(content().string(containsString("Limpiar")))
      .andExpect(content().string(containsString("correo.uno@lista.test")));

    list("/admin/users?q=nadie")
      .andExpect(content().string(containsString("No encontramos usuarios con esos filtros.")))
      .andExpect(content().string(not(containsString("<table"))));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void aUserActionReturnsToTheSameResults() throws Exception {
    User user = givenUser("José", "Ñandúbay", "correo.uno@lista.test", "USER");
    String from = "q=nandubay&role=USER&page=2";

    list("/admin/users?q=nandubay&role=USER")
      .andExpect(
        content()
          .string(
            containsString("/admin/users/" + user.getId() + "/edit?from=q%3Dnandubay%26role%3DUSER")
          )
      )
      .andExpect(
        content().string(containsString("name=\"from\" value=\"q=nandubay&amp;role=USER\""))
      );
    this.mockMvc.perform(get("/admin/users/" + user.getId() + "/edit").param("from", from))
      .andExpect(content().string(containsString("href=\"/admin/users?q=nandubay&amp;")));

    String path = "/admin/users/" + user.getId();
    returnsTo(path + "/deactivate", from, "/admin/users?" + from);
    returnsTo(path + "/activate", from, "/admin/users?" + from);
    returnsTo(path + "/rotate-password", from, "/admin/users?" + from);
    returnsTo(path + "/delete", "//example.com", "/admin/users");
  }

  // --- Lugares ---

  @Test
  public void placesAreFoundByNameOrAddressAndCategory() {
    Place cafe = givenPlace("Café Ñandúbay", PlaceCategory.CAFE, "Av. Corrientes 1234");
    Place bar = givenPlace("Bar Ñandúbay", PlaceCategory.BAR, null);

    assertThat(places("nandubay", null), contains(bar, cafe));
    assertThat(places("cafe nandubay", null), contains(cafe));
    assertThat(places("nandubay", PlaceCategory.BAR), contains(bar));
    assertThat(places("corrientes 1234", PlaceCategory.BAR), is(empty()));
    assertThat(places("corrientes 1234", PlaceCategory.CAFE).contains(cafe), is(true));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void deletingAPlaceReturnsToTheSameResults() throws Exception {
    Place place = givenPlace("Café Ñandúbay", PlaceCategory.CAFE, "Av. Corrientes 1234");
    String from = "q=nandubay&category=CAFE";

    list("/admin/places?" + from)
      .andExpect(content().string(containsString("Café Ñandúbay")))
      .andExpect(content().string(containsString("1 lugar · ")))
      .andExpect(content().string(containsString("/edit?from=q%3Dnandubay%26category%3DCAFE")));
    returnsTo("/admin/places/" + place.getId() + "/delete", from, "/admin/places?" + from);
  }

  // --- Planes ---

  @Test
  public void plansAreFoundByNameOrOwner() {
    User lucia = givenUser("Lucía", "Ñandúbay", "lucia@lista.test", "USER");
    Plan museums = givenPlan("Sábado de ñandúes", lucia, true, true);
    Plan barbecue = givenPlan("Asado", lucia, false, false);
    Plan ownerless = givenPlan("Huérfano de ñandúes", null, false, true);

    assertThat(plans("nandues", null, null), contains(ownerless, museums));
    assertThat(plans("lucia nandubay", null, null), contains(barbecue, museums));
    assertThat(plans("LUCIA@lista", null, null), contains(barbecue, museums));
    assertThat(plans("lucia nandubay", true, null), contains(museums));
    assertThat(plans("lucia nandubay", null, false), contains(barbecue));
    assertThat(plans("lucia nandubay", true, false), is(empty()));
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void aPlanKeepsItsWayBackThroughTheDetailAndTheEdit() throws Exception {
    User owner = givenUser("Lucía", "Ñandúbay", "lucia@lista.test", "USER");
    Plan plan = givenPlan("Sábado de ñandúes", owner, true, true);
    givenUser("Admin", "Test", ADMIN_EMAIL, "ADMIN");
    String path = "/admin/plans/" + plan.getId();
    String from = "q=nandues&status=active";
    String encoded = "?from=q%3Dnandues%26status%3Dactive";

    list("/admin/plans?" + from)
      .andExpect(content().string(containsString("href=\"" + path + encoded)))
      .andExpect(content().string(containsString("1 plan · ")));
    this.mockMvc.perform(get(path).param("from", from))
      .andExpect(content().string(containsString("href=\"/admin/plans?q=nandues&amp;")))
      .andExpect(content().string(containsString(path + "/edit" + encoded)));
    this.mockMvc.perform(get(path + "/edit").param("from", from))
      .andExpect(content().string(containsString("href=\"/admin/plans?q=nandues&amp;")))
      .andExpect(
        content().string(containsString("name=\"from\" value=\"q=nandues&amp;status=active\""))
      );

    this.mockMvc.perform(
        post(path + "/settings")
          .with(csrf())
          .param("from", from)
          .param("handleRequests", "OWNER")
          .param("inviteInternal", "OWNER")
          .param("inviteByEmail", "OWNER")
      )
      .andExpect(redirectedUrl(path + "/edit" + encoded));
    this.mockMvc.perform(
        post(path + "/toggle-active").with(csrf()).param("from", from).param("active", "false")
      )
      .andExpect(redirectedUrl("/admin/plans?" + from));
    returnsTo(path + "/delete", from, "/admin/plans?" + from);
  }

  @Test
  @WithMockUser(username = ADMIN_EMAIL, roles = { "ADMIN" })
  public void thePagesKeepTheFilters() throws Exception {
    User owner = givenUser("Lucía", "Ñandúbay", "lucia@lista.test", "USER");
    for (int index = 0; index <= SIZE; index++) {
      givenPlan("Paseo " + index, owner, true, true);
    }

    list("/admin/plans?q=nandubay")
      .andExpect(content().string(containsString("1–25 de 26 planes")))
      .andExpect(content().string(containsString("Página 1 de 2")))
      .andExpect(content().string(containsString("/admin/plans?q=nandubay&amp;page=2")));
    list("/admin/plans?q=nandubay&page=2")
      .andExpect(content().string(containsString("26–26 de 26 planes")))
      .andExpect(content().string(containsString("href=\"/admin/plans?q=nandubay\"")));
  }

  // --- helpers ---

  private ResultActions list(String url) throws Exception {
    return this.mockMvc.perform(get(URI.create(url))).andExpect(status().isOk());
  }

  private void returnsTo(String action, String from, String list) throws Exception {
    this.mockMvc.perform(post(action).with(csrf()).param("from", from))
      .andExpect(redirectedUrl(list));
  }

  private ResultPage<User> users(String query, String role, Boolean active) {
    return userService.search(query, role, active, 1, SIZE);
  }

  private List<Place> places(String query, PlaceCategory category) {
    return placeService.search(query, category, 1, SIZE).items();
  }

  private List<Plan> plans(String query, Boolean isPublic, Boolean active) {
    return planService.search(query, isPublic, active, 1, SIZE).items();
  }

  private User givenUser(String firstName, String lastName, String email, String role) {
    User user = new User();
    user.setFirstName(firstName);
    user.setLastName(lastName);
    user.setEmail(email);
    user.setPassword("x");
    user.setRole(role);
    user.setActive(true);
    userRepository.save(user);
    return user;
  }

  private Place givenPlace(String name, PlaceCategory category, String address) {
    Place place = new Place();
    place.setName(name);
    place.setCategory(category);
    place.setAddress(address);
    placeRepository.save(place);
    return place;
  }

  private Plan givenPlan(String name, User owner, boolean isPublic, boolean active) {
    Plan plan = new Plan();
    plan.setName(name);
    plan.setAdministrator(owner);
    plan.setEventDate(LocalDate.of(2026, 12, 1));
    plan.setIsPublic(isPublic);
    plan.setActive(active);
    planRepository.save(plan);
    return plan;
  }
}
