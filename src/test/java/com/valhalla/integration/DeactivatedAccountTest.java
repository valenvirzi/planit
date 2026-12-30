package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.bookmark.BookmarkEntry;
import com.valhalla.domain.bookmark.PlanBookmarkService;
import com.valhalla.domain.follow.FollowService;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import com.valhalla.domain.user.UserService;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Desactivar una cuenta cierra sus sesiones y saca sus planes públicos de
 * los listados, sin quitárselos a quien ya los tiene.
 */
@WebIntegrationTest
@Transactional
public class DeactivatedAccountTest {

  private static final String AUTHOR = "autora.baja@test.com";
  private static final String MEMBER = "member.baja@test.com";
  private static final String VISITOR = "visita.baja@test.com";
  private static final String ADMIN = "admin.baja@test.com";
  private static final String PASSWORD = "password123";
  private static final String NAME = "Vermut de una cuenta en pausa";
  private static final String CODE = "ENPAUSA1";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private PlanRepository plans;

  @Autowired
  private UserRepository users;

  @Autowired
  private UserService userService;

  @Autowired
  private FollowService follows;

  @Autowired
  private PlaceService places;

  @Autowired
  private PlanBookmarkService bookmarks;

  private MockMvc mvc;
  private User author;
  private Plan plan;
  private UUID placeId;

  @BeforeEach
  public void setUp() {
    mvc =
      MockMvcBuilders
        .webAppContextSetup(context)
        .apply(springSecurity())
        .defaultRequest(Visiting.buenosAires())
        .build();
    author = createUser(AUTHOR, "USER", "Olga");
    createUser(ADMIN, "ADMIN", "Admin");
    createUser(VISITOR, "USER", "Vera");
    placeId = places.getAllPlaces().get(0).getId();
    plan = new Plan();
    plan.setName(NAME);
    plan.setShortCode(CODE);
    plan.setAdministrator(author);
    plan.getParticipants().add(createUser(MEMBER, "USER", "Mara"));
    plan.setIsPublic(true);
    PlanPlace stop = new PlanPlace();
    stop.setPlace(places.getPlaceById(placeId).orElseThrow());
    stop.setSortOrder(1);
    plan.addPlanPlace(stop);
    plans.save(plan);
  }

  @Test
  public void itsOpenSessionsStopWorkingAtOnce() throws Exception {
    MockHttpSession session = new MockHttpSession();
    logIn(AUTHOR, session);
    MockHttpSession somebodyElse = new MockHttpSession();
    logIn(MEMBER, somebodyElse);
    assertThat(isSignedIn(session), is(true));

    setActive(false);

    // Un form que ya estaba abierto tampoco pasa.
    mvc
      .perform(post("/plans/{id}/clone", plan.getId()).session(session).with(csrf()))
      .andExpect(status().is3xxRedirection());
    assertThat(plans.findByAdministratorId(author.getId()).size(), is(1));
    assertThat(isSignedIn(session), is(false));
    assertThat(isSignedIn(somebodyElse), is(true));

    logIn(AUTHOR, session);
    assertThat("la cuenta no vuelve a entrar", isSignedIn(session), is(false));
  }

  @Test
  public void itsPublicPlansLeaveEveryListAndComeBack() throws Exception {
    follows.follow(idOf(VISITOR), author.getId());
    String[] lists = {
      "/for-you",
      "/for-you?q=vermut",
      "/for-you?scope=following",
      "/api/plans/public",
      "/places/" + placeId,
    };
    for (String path : lists) {
      assertThat(path, page(path, VISITOR), containsString(NAME));
    }
    assertThat(page("/sitemap.xml", VISITOR), containsString(plan.getId().toString()));

    setActive(false);

    for (String path : lists) {
      assertThat(path, page(path, VISITOR), not(containsString(NAME)));
    }
    assertThat(page("/sitemap.xml", VISITOR), not(containsString(plan.getId().toString())));

    setActive(true);

    for (String path : lists) {
      assertThat(path, page(path, VISITOR), containsString(NAME));
    }
  }

  /** Quien tiene el link lo sigue leyendo; el nombre queda, sin un link a un perfil que no abre. */
  @Test
  public void theLinkKeepsWorkingWithoutALinkToTheProfile() throws Exception {
    String shared = "/plans/" + plan.getId() + "/public";
    String profile = "href=\"/profile/" + author.getId() + "\"";
    assertThat(page(shared, VISITOR), containsString(profile));
    assertThat(page("/plans/" + plan.getId(), MEMBER), containsString(profile));

    setActive(false);

    for (String html : new String[] {
      page(shared, VISITOR),
      page("/plans/" + plan.getId(), MEMBER),
    }) {
      assertThat(html, containsString("Olga Perez"));
      assertThat(html, not(containsString(profile)));
      assertThat(html, not(containsString("Desactivado por PlanIt")));
    }
    assertThat(page("/plans", MEMBER), containsString(NAME));
  }

  @Test
  public void itCanStillBeJoinedClonedAndKeptAsSaved() throws Exception {
    bookmarks.save(plan.getId(), VISITOR);
    setActive(false);

    mvc
      .perform(post("/plans/{id}/clone", plan.getId()).with(csrf()).with(user(VISITOR)))
      .andExpect(status().is3xxRedirection());
    assertThat(plans.findByAdministratorId(idOf(VISITOR)).size(), is(1));
    mvc
      .perform(post("/plans/join").param("shortCode", CODE).with(csrf()).with(user(VISITOR)))
      .andExpect(redirectedUrl("/plans/" + plan.getId()));

    BookmarkEntry saved = bookmarks.getBookmarks(VISITOR).get(0);
    assertThat(saved.administratorName(), is("Olga Perez"));
    assertThat(saved.administratorId(), is(nullValue()));

    // Con el plan ya borrado queda la copia guardada, y el perfil sigue sin abrir.
    plans.deleteById(plan.getId());
    assertThat(bookmarks.getBookmarks(VISITOR).get(0).administratorId(), is(nullValue()));
    setActive(true);
    assertThat(bookmarks.getBookmarks(VISITOR).get(0).administratorId(), is(author.getId()));
  }

  @Test
  public void theAdminReadsWhatHappensBeforeAndAfter() throws Exception {
    String list = page("/admin/users?q=" + AUTHOR, ADMIN);
    assertThat(list, containsString("data-confirm-title=\"¿Desactivar a Olga Perez?\""));
    assertThat(list, containsString("su plan público deja de aparecer en el listado"));

    mvc
      .perform(
        post("/admin/users/{id}/deactivate", author.getId())
          .with(csrf())
          .with(user(ADMIN).roles("ADMIN"))
      )
      .andExpect(
        flash()
          .attribute(
            "successToast",
            "Usuario desactivado. Se cerraron sus sesiones y su plan público ya no aparece en el" +
            " listado."
          )
      );
  }

  // --- helpers ---

  private void setActive(boolean active) throws Exception {
    mvc
      .perform(
        post("/admin/users/{id}/" + (active ? "activate" : "deactivate"), author.getId())
          .with(csrf())
          .with(user(ADMIN).roles("ADMIN"))
      )
      .andExpect(redirectedUrl("/admin/users"));
  }

  private void logIn(String email, MockHttpSession session) throws Exception {
    mvc.perform(
      post("/auth/validate-login")
        .session(session)
        .with(csrf())
        .param("username", email)
        .param("password", PASSWORD)
    );
  }

  /** /plans se dibuja solo con una sesión viva: sin ella redirige o se corta antes. */
  private boolean isSignedIn(MockHttpSession session) throws Exception {
    return (mvc.perform(get("/plans").session(session)).andReturn().getModelAndView() != null);
  }

  private String page(String path, String email) throws Exception {
    return mvc
      .perform(get(path).with(user(email).roles(ADMIN.equals(email) ? "ADMIN" : "USER")))
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  private UUID idOf(String email) {
    return users.findByEmail(email).orElseThrow().getId();
  }

  private User createUser(String email, String role, String firstName) {
    userService.create(email, PASSWORD, role, firstName, "Perez");
    return users.findByEmail(email).orElseThrow();
  }
}
