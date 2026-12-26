package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.bookmark.BookmarkStatus;
import com.valhalla.domain.bookmark.PlanBookmarkService;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanInvitation;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * [PABM] AC-13/AC-14 en todas las rutas de un plan: desactivado, lo siguen usando su dueño, sus
 * participantes y el admin; a quien abre su link se le dice que por ahora no está disponible, y en
 * todo lo demás responde como un plan que no existe. Escenarios
 * S-09..S-20 de 25-PABM.
 */
@WebIntegrationTest
@Transactional
public class InactivePlanAccessTest {

  private static final String OWNER = "owner.inactivo@test.com";
  private static final String MEMBER = "member.inactivo@test.com";
  private static final String OUTSIDER = "outsider.inactivo@test.com";
  private static final String ADMIN = "admin.inactivo@test.com";
  private static final String NAME = "Milonga en pausa";
  private static final String CODE = "PAUSADO1";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private PlanRepository plans;

  @Autowired
  private UserRepository users;

  @Autowired
  private PlanBookmarkService bookmarks;

  @PersistenceContext
  private EntityManager entityManager;

  private MockMvc mvc;
  private Plan plan;
  private User owner;
  private User outsider;

  @BeforeEach
  public void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    owner = createUser(OWNER, "USER");
    outsider = createUser(OUTSIDER, "USER");
    createUser(ADMIN, "ADMIN");
    plan = new Plan();
    plan.setName(NAME);
    plan.setShortCode(CODE);
    plan.setAdministrator(owner);
    plan.getParticipants().add(createUser(MEMBER, "USER"));
    plan.setIsPublic(true);
    plan.setActive(false);
    plans.save(plan);
  }

  // --- Leerlo ---

  @ParameterizedTest
  @CsvSource(
    {
      "/plans/{id}/og-image, true",
      "/api/plans/{id}/places, true",
      "/plans/{id}/og-image, false",
      "/api/plans/{id}/places, false",
    }
  )
  public void anyoneElseReadsTheSameAsForAPlanThatDoesNotExist(String path, boolean isPublic)
    throws Exception {
    plan.setIsPublic(isPublic);
    plans.save(plan);

    for (RequestPostProcessor viewer : new RequestPostProcessor[] { anonymous(), user(OUTSIDER) }) {
      assertSameAsMissing(id -> get(path, id).with(viewer));
    }
  }

  @ParameterizedTest
  @CsvSource(
    {
      "/plans/{id}, true",
      "/plans/{id}/public, true",
      "/plans/{id}, false",
      "/plans/{id}/public, false",
    }
  )
  public void theLinkSaysItIsNotAvailableAndNothingElse(String path, boolean isPublic)
    throws Exception {
    plan.setIsPublic(isPublic);
    plan.setActive(true);
    plan.deactivate("Usa fotos ajenas");
    plans.save(plan);

    for (RequestPostProcessor viewer : new RequestPostProcessor[] { anonymous(), user(OUTSIDER) }) {
      mvc
        .perform(get(path, plan.getId()).with(viewer))
        .andExpect(status().isNotFound())
        .andExpect(content().string(containsString("Este plan no está disponible por ahora")))
        .andExpect(content().string(not(containsString(NAME))))
        .andExpect(content().string(not(containsString("Ana Perez"))))
        .andExpect(content().string(not(containsString("Usa fotos ajenas"))));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = { OWNER, MEMBER })
  public void theOwnerAndTheParticipantsKeepReadingIt(String email) throws Exception {
    for (String path : new String[] { "/plans/{id}", "/plans/{id}/public" }) {
      mvc
        .perform(get(path, plan.getId()).with(user(email)))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(NAME)));
    }
    mvc
      .perform(get("/api/plans/{id}/places", plan.getId()).with(user(email)))
      .andExpect(status().isOk());
  }

  @Test
  public void theAdminKeepsReadingIt() throws Exception {
    for (String path : new String[] { "/plans/{id}/public", "/admin/plans/{id}" }) {
      mvc
        .perform(get(path, plan.getId()).with(user(ADMIN).roles("ADMIN")))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(NAME)));
    }
  }

  /** La imagen se guarda en cachés compartidos: es la misma para todos, también para el dueño. */
  @Test
  public void theLinkPreviewIsTheOneAnyoneWouldSee() throws Exception {
    mvc
      .perform(get("/plans/{id}/og-image", plan.getId()).with(user(OWNER)))
      .andExpect(status().isNotFound());
  }

  @ParameterizedTest
  @ValueSource(strings = { "/auth/login", "/auth/register" })
  public void theLoginDoesNotNameIt(String page) throws Exception {
    mvc
      .perform(get(page).param("redirect", "/plans/" + plan.getId() + "/public"))
      .andExpect(status().isOk())
      .andExpect(content().string(not(containsString(NAME))))
      .andExpect(content().string(not(containsString("id=\"plan-notice\""))));
  }

  // --- Usarlo ---

  @ParameterizedTest
  @ValueSource(
    strings = {
      "/plans/{id}/clone",
      "/plans/{id}/ratings?score=4",
      "/bookmarks/{id}",
      "/api/plans/{id}/bookmarks",
    }
  )
  public void anyoneElseCannotUseIt(String path) throws Exception {
    assertSameAsMissing(id -> post(path, id).with(csrf()).with(user(OUTSIDER)));

    assertThat(plans.findByAdministratorId(outsider.getId()).isEmpty(), is(true));
    assertThat(bookmarks.getBookmarks(OUTSIDER).isEmpty(), is(true));
  }

  @Test
  public void anyoneElseCannotAskToJoin() throws Exception {
    plan.setIsPublic(false);
    plans.save(plan);

    assertSameAsMissing(id ->
      post("/plans/{id}/join-requests", id).with(csrf()).with(user(OUTSIDER))
    );
    assertThat(stored().hasPendingJoinRequest(OUTSIDER), is(false));
  }

  @ParameterizedTest
  @ValueSource(booleans = { true, false })
  public void itsCodeAnswersLikeAnUnknownOne(boolean isPublic) throws Exception {
    plan.setIsPublic(isPublic);
    plans.save(plan);

    mvc
      .perform(post("/plans/join").param("shortCode", CODE).with(csrf()).with(user(OUTSIDER)))
      .andExpect(redirectedUrl("/plans"))
      .andExpect(
        flash()
          .attribute(
            "error",
            "No encontramos ningún plan con ese código. Revisalo y probá de nuevo."
          )
      );
    assertThat(stored().isParticipant(OUTSIDER), is(false));
    assertThat(stored().hasPendingJoinRequest(OUTSIDER), is(false));
  }

  /** [PET] AC-22: mientras esté desactivado, Mis planes no lo nombra; al volver, la solicitud sigue. */
  @Test
  public void aSentRequestIsNotListedUntilItReopens() throws Exception {
    plan.setIsPublic(false);
    plan.setActive(true);
    plans.save(plan);
    mvc
      .perform(post("/plans/{id}/join-requests", plan.getId()).with(csrf()).with(user(OUTSIDER)))
      .andExpect(redirectedUrl("/plans"));
    assertSentRequestsListed(true);

    plan = stored();
    plan.setActive(false);
    plans.save(plan);
    assertSentRequestsListed(false);
  }

  private void assertSentRequestsListed(boolean listed) throws Exception {
    mvc
      .perform(get("/plans").with(user(OUTSIDER)))
      .andExpect(status().isOk())
      .andExpect(
        content()
          .string(
            listed
              ? containsString("Solicitudes enviadas")
              : not(containsString("Solicitudes enviadas"))
          )
      )
      .andExpect(
        content()
          .string(listed ? containsString(plan.getName()) : not(containsString(plan.getName())))
      );
  }

  @Test
  public void aParticipantKeepsUsingIt() throws Exception {
    mvc
      .perform(post("/plans/{id}/clone", plan.getId()).with(csrf()).with(user(MEMBER)))
      .andExpect(status().is3xxRedirection());
    mvc
      .perform(
        post("/plans/{id}/ratings", plan.getId())
          .param("score", "4")
          .with(csrf())
          .with(user(MEMBER))
      )
      .andExpect(redirectedUrl("/plans/" + plan.getId() + "/public#rating-saved"));
    bookmarks.save(plan.getId(), MEMBER);
    assertThat(bookmarks.getBookmarks(MEMBER).get(0).status(), is(BookmarkStatus.AVAILABLE));
  }

  /** Que vuelva a verse lo decide el admin: que su dueño lo edite no lo cambia. */
  @Test
  public void itsOwnerEditsItAndItStaysInactive() throws Exception {
    mvc
      .perform(
        post("/plans/{id}", plan.getId())
          .param("name", "Milonga con nombre nuevo")
          .param("eventDate", "2027-01-09")
          .param("eventTime", "10:00")
          .param("isPublic", "true")
          .with(csrf())
          .with(user(OWNER))
      )
      .andExpect(status().is3xxRedirection());
    entityManager.flush();
    entityManager.clear();
    Plan edited = plans.findById(plan.getId()).orElseThrow();
    assertThat(edited.getName(), is("Milonga con nombre nuevo"));
    assertThat(edited.getActive(), is(false));
  }

  /** Lo guardado es de quien lo guardó: queda la copia, sin nada de lo que el plan tiene hoy. */
  @Test
  public void aSavedPlanFallsBackToItsSnapshot() throws Exception {
    plan.setActive(true);
    plans.save(plan);
    bookmarks.save(plan.getId(), OUTSIDER);
    plan.setActive(false);
    plan.setName("Nombre nuevo");
    plans.save(plan);

    assertThat(bookmarks.getBookmarks(OUTSIDER).get(0).status(), is(BookmarkStatus.DELETED));
    assertThat(bookmarks.getBookmarks(OUTSIDER).get(0).name(), is(NAME));
    assertThat(bookmarks.cloneBookmark(plan.getId(), OUTSIDER).getName(), is(NAME));
  }

  // --- Una invitación pendiente ---

  @Test
  public void aPendingInvitationWaitsUntilThePlanIsBack() throws Exception {
    plan.getInvitations().add(new PlanInvitation(plan, outsider, owner, "guest"));
    plans.save(plan);
    // La invitación recibe su id al escribirse en la base.
    entityManager.flush();
    PlanInvitation invitation = stored().getInvitations().get(0);
    String link = "/plans/" + plan.getId() + "/invitations/" + invitation.getToken() + "/accept";
    String unavailable = "Este plan no está disponible por ahora";

    for (RequestPostProcessor viewer : new RequestPostProcessor[] { anonymous(), user(OUTSIDER) }) {
      mvc
        .perform(get(link).with(viewer))
        .andExpect(status().isNotFound())
        .andExpect(content().string(containsString(unavailable)));
    }
    mvc.perform(post(link).with(csrf()).with(user(OUTSIDER))).andExpect(status().isNotFound());
    mvc.perform(respond(invitation, true)).andExpect(status().isNotFound());
    assertThat(stored().isParticipant(OUTSIDER), is(false));
    mvc
      .perform(get("/plans").with(user(OUTSIDER)))
      .andExpect(content().string(not(containsString(NAME))));

    plan.setActive(true);
    plans.save(plan);
    mvc.perform(respond(invitation, true)).andExpect(redirectedUrl("/plans"));
    assertThat(stored().isParticipant(OUTSIDER), is(true));
  }

  // --- helpers ---

  private MockHttpServletRequestBuilder respond(PlanInvitation invitation, boolean accept) {
    return post("/plans/{id}/invitations/{inv}/respond", plan.getId(), invitation.getId())
      .param("accept", String.valueOf(accept))
      .with(csrf())
      .with(user(OUTSIDER));
  }

  private void assertSameAsMissing(Function<UUID, MockHttpServletRequestBuilder> request)
    throws Exception {
    MockHttpServletResponse actual = mvc
      .perform(request.apply(plan.getId()))
      .andReturn()
      .getResponse();
    UUID unknown = UUID.randomUUID();
    MockHttpServletResponse missing = mvc.perform(request.apply(unknown)).andReturn().getResponse();

    assertThat(missing.getStatus(), is(404));
    assertThat(actual.getStatus(), is(404));
    assertThat(actual.getContentType(), is(missing.getContentType()));
    assertThat(comparable(actual, plan.getId()), is(comparable(missing, unknown)));
  }

  /** El cuerpo sin lo que cambia en cada pedido: el id y el token CSRF. */
  private static String comparable(MockHttpServletResponse response, UUID id) throws Exception {
    return response
      .getContentAsString()
      .replace(id.toString(), "ID")
      .replaceAll("(name=\"_csrf\" (?:content|value)=\")[^\"]*", "$1");
  }

  private Plan stored() {
    return plans.findById(plan.getId()).orElseThrow();
  }

  private User createUser(String email, String role) {
    User user = new User();
    user.setEmail(email);
    user.setPassword("irrelevante");
    user.setFirstName("Ana");
    user.setLastName("Perez");
    user.setRole(role);
    user.setActive(true);
    users.save(user);
    return user;
  }
}
