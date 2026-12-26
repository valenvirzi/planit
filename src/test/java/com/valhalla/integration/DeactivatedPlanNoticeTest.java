package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.follow.FollowService;
import com.valhalla.domain.notification.NotificationService;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanRepository;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * [PABM] AC-25 y [NOTIF] AC-25: lo que se le cuenta a cada quien cuando PlanIt desactiva un plan y
 * cuando lo devuelve. Escenarios I-20..I-29 de 25-PABM.
 */
@WebIntegrationTest
@Transactional
public class DeactivatedPlanNoticeTest {

  private static final String OWNER = "owner.aviso@test.com";
  private static final String EDITOR = "editor.aviso@test.com";
  private static final String MEMBER = "member.aviso@test.com";
  private static final String OUTSIDER = "outsider.aviso@test.com";
  private static final String ADMIN = "admin.aviso@test.com";
  private static final String NAME = "Milonga con aviso";
  private static final String BADGE = "Desactivado por PlanIt";
  private static final String REASON = "Usa fotos que no son tuyas";
  private static final String INVITATION_REJECTED =
    "No se envió la invitación: el plan está desactivado.";
  private static final String SHARE = "data-share-url=\"";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private PlanRepository plans;

  @Autowired
  private UserRepository users;

  @Autowired
  private NotificationService notifications;

  @Autowired
  private FollowService follows;

  private MockMvc mvc;
  private Plan plan;
  private User owner;

  @BeforeEach
  public void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    owner = createUser(OWNER, "USER");
    createUser(ADMIN, "ADMIN");
    User editor = createUser(EDITOR, "USER");
    plan = new Plan();
    plan.setName(NAME);
    plan.setShortCode("AVISADO1");
    plan.setAdministrator(owner);
    plan.getParticipants().add(createUser(MEMBER, "USER"));
    plan.getParticipants().add(editor);
    plan.getEditors().add(editor);
    plan.setIsPublic(true);
    plans.save(plan);
  }

  @Test
  public void theOwnerReadsTheReasonAndTheOthersOnlyTheState() throws Exception {
    toggle(false, REASON);

    for (String path : new String[] { "/plans", "/plans/" + plan.getId(), "/notifications" }) {
      assertThat(path, page(path, OWNER), containsString("Motivo: " + REASON));
      for (String other : new String[] { MEMBER, EDITOR }) {
        assertThat(path, page(path, other), containsString(NAME));
        assertThat(path, page(path, other), not(containsString(REASON)));
      }
    }
    for (String reader : new String[] { OWNER, MEMBER, EDITOR }) {
      assertThat(page("/plans", reader), containsString(BADGE));
      assertThat(page("/plans/" + plan.getId(), reader), containsString(BADGE));
      assertThat(page("/notifications", reader), containsString("desactivó el plan"));
    }
  }

  /** El aviso es de la plataforma: no dice qué admin fue ni linkea a su perfil. */
  @Test
  public void theNoticeIsSignedByPlanIt() throws Exception {
    toggle(false, null);

    String html = page("/notifications", OWNER);

    assertThat(html, not(containsString("Motivo:")));
    assertThat(html, not(containsString("Admin Secreto")));
    assertThat(html, not(containsString("/profile/" + idOf(ADMIN))));
    assertThat(html, containsString("href=\"/plans/" + plan.getId() + "\""));
  }

  @Test
  public void itIsNotOfferedForSharingUntilItIsBack() throws Exception {
    String detail = "/plans/" + plan.getId();
    assertThat(page(detail, OWNER), containsString(SHARE));
    assertThat(page("/plans", OWNER), containsString(SHARE));

    toggle(false, null);
    for (String reader : new String[] { OWNER, MEMBER, EDITOR }) {
      for (String path : new String[] { detail, detail + "/public", "/plans" }) {
        assertThat(path, page(path, reader), not(containsString(SHARE)));
      }
    }
    assertThat(page(detail, OWNER), not(containsString("id=\"invite-panel\"")));

    toggle(true, null);
    assertThat(page(detail, OWNER), containsString(SHARE));
    assertThat(page(detail, OWNER), containsString("id=\"invite-panel\""));
    assertThat(page("/plans", OWNER), containsString(SHARE));
    assertThat(page(detail, OWNER), not(containsString(BADGE)));
    assertThat(page("/plans", OWNER), not(containsString(BADGE)));
  }

  /** Con el plan desactivado, el link de esos avisos no les abriría. */
  @Test
  public void nobodyElseIsCalledToAPlanThatWouldNotOpen() throws Exception {
    User outsider = createUser(OUTSIDER, "USER");
    follows.follow(outsider.getId(), owner.getId());
    plan.setIsPublic(false);
    toggle(false, null);

    mvc
      .perform(
        post("/plans/{id}/participants/invite", plan.getId())
          .param("participantEmail", OUTSIDER)
          .with(csrf())
          .with(user(OWNER).roles("USER"))
      )
      .andExpect(flash().attribute("invitationError", INVITATION_REJECTED));
    mvc
      .perform(
        post("/api/plans/{id}/publish", plan.getId()).with(csrf()).with(user(OWNER).roles("USER"))
      )
      .andExpect(status().isOk());

    mvc
      .perform(
        get("/plans/{id}", plan.getId())
          .flashAttr("invitationError", INVITATION_REJECTED)
          .with(user(OWNER).roles("USER"))
      )
      .andExpect(content().string(containsString(INVITATION_REJECTED)));
    assertThat(stored().getIsPublic(), is(true));
    assertThat(stored().getInvitations().isEmpty(), is(true));
    assertThat(notifications.unreadCount(outsider.getId()), is(0L));
  }

  @Test
  public void bringingItBackTellsOnlyTheOwner() throws Exception {
    toggle(false, REASON);
    toggle(true, null);

    assertThat(page("/notifications", OWNER), containsString("volvió a activar el plan"));
    assertThat(notifications.unreadCount(owner.getId()), is(2L));
    assertThat(notifications.unreadCount(idOf(MEMBER)), is(1L));
  }

  @Test
  public void askingTwiceNotifiesOnce() throws Exception {
    toggle(false, REASON);
    toggle(false, "Otro motivo");
    assertThat(notifications.unreadCount(owner.getId()), is(1L));
    assertThat(stored().getDeactivationReason(), is(REASON));

    toggle(true, null);
    toggle(true, null);
    assertThat(notifications.unreadCount(owner.getId()), is(2L));
  }

  /** Lo escribe un admin y lo lee otra persona: sale como texto, también adentro de Vue. */
  @Test
  public void theReasonIsAlwaysPlainText() throws Exception {
    toggle(false, "<b>\"Hola\"</b> {{ 1 + 1 }} 🎉\r\nchau");

    for (String path : new String[] { "/plans", "/plans/" + plan.getId(), "/notifications" }) {
      String html = page(path, OWNER);
      assertThat(html, containsString("&lt;b&gt;&quot;Hola&quot;&lt;/b&gt; {{ 1 + 1 }} 🎉 chau"));
      assertThat(html, not(containsString("<b>\"Hola")));
    }
  }

  @Test
  public void aReasonThatDoesNotFitChangesNothing() throws Exception {
    mvc
      .perform(toggleRequest(false).param("reason", "x".repeat(256)))
      .andExpect(status().isBadRequest());

    assertThat(stored().getActive(), is(true));
    assertThat(notifications.unreadCount(owner.getId()), is(0L));
  }

  /** El admin lo desactiva desde el listado y desde la edición: las dos preguntan lo mismo. */
  @Test
  public void theAdminPagesAskForTheReasonAndShowIt() throws Exception {
    String list = page("/admin/plans?q=" + NAME, ADMIN);
    assertThat(list, containsString("data-confirm-title=\"¿Desactivar " + NAME + "?\""));
    assertThat(page("/admin/plans/" + plan.getId() + "/edit", ADMIN), containsString("Motivo ("));

    toggle(false, REASON);

    list = page("/admin/plans?q=" + NAME, ADMIN);
    assertThat(list, not(containsString("data-confirm-title=\"¿Desactivar")));
    for (String path : new String[] { "", "/edit" }) {
      assertThat(page("/admin/plans/" + plan.getId() + path, ADMIN), containsString(REASON));
    }
  }

  /** Si volviera tildado, corregir el error y guardar dejaría el plan activo sin decirlo. */
  @Test
  public void aRejectedEditKeepsTheDeactivationAndItsReason() throws Exception {
    assertRejectedEdit("", REASON);
    assertRejectedEdit(NAME, "x".repeat(256));
    toggle(false, null);
    assertRejectedEdit("", "");
  }

  // --- helpers ---

  private void assertRejectedEdit(String name, String reason) throws Exception {
    String html = mvc
      .perform(
        post("/admin/plans/{id}", plan.getId())
          .param("name", name)
          .param("eventDate", "2030-01-05")
          .param("isPublic", "true")
          .param("deactivationReason", reason)
          .with(csrf())
          .with(user(ADMIN).roles("ADMIN"))
      )
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
    String box = html.substring(html.indexOf("<input id=\"active\""));
    assertThat(box.substring(0, box.indexOf('>')), not(containsString("checked")));
    assertThat(html, containsString(reason));
  }

  private void toggle(boolean active, String reason) throws Exception {
    mvc
      .perform(toggleRequest(active).param("reason", reason == null ? "" : reason))
      .andExpect(redirectedUrl("/admin/plans"));
  }

  private MockHttpServletRequestBuilder toggleRequest(boolean active) {
    return post("/admin/plans/{id}/toggle-active", plan.getId())
      .param("active", String.valueOf(active))
      .with(csrf())
      .with(user(ADMIN).roles("ADMIN"));
  }

  private String page(String path, String email) throws Exception {
    return mvc
      .perform(get(path).with(user(email).roles(ADMIN.equals(email) ? "ADMIN" : "USER")))
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString();
  }

  private Plan stored() {
    return plans.findById(plan.getId()).orElseThrow();
  }

  private UUID idOf(String email) {
    return users.findByEmail(email).orElseThrow().getId();
  }

  private User createUser(String email, String role) {
    User user = new User();
    user.setEmail(email);
    user.setPassword("irrelevante");
    user.setFirstName("ADMIN".equals(role) ? "Admin" : "Ana");
    user.setLastName("ADMIN".equals(role) ? "Secreto" : "Perez");
    user.setRole(role);
    user.setActive(true);
    users.save(user);
    return user;
  }
}
