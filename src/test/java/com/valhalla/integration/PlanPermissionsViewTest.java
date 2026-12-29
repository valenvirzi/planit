package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.UserRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Los permisos del plan se eligen con el mismo fragmento en el alta de {@code /explore}, en la
 * configuración del detalle y en el alta del admin: en las tres pantallas dicen quién puede hacer
 * cada cosa, y qué cambia la visibilidad se explica una sola vez.
 */
@WebIntegrationTest
@Transactional
public class PlanPermissionsViewTest {

  private static final String OWNER_EMAIL = "permisos@test.com";
  private static final String VISIBILITY_HELP =
    "En un plan privado, el link permite ver un resumen y pedir acceso. " +
    "Un plan público lo puede ver cualquiera, sin cuenta, y aparece en Planes públicos.";

  @Autowired
  private WebApplicationContext wac;

  @Autowired
  private UserRepository userRepository;

  private MockMvc mockMvc;

  @BeforeEach
  public void setUp() {
    this.mockMvc = MockMvcBuilders.webAppContextSetup(this.wac).apply(springSecurity()).build();
    if (userRepository.findByEmail(OWNER_EMAIL).isEmpty()) {
      User owner = new User();
      owner.setEmail(OWNER_EMAIL);
      owner.setPassword("no-se-usa");
      owner.setRole("USER");
      owner.activate();
      userRepository.save(owner);
    }
  }

  @Test
  public void exploreKeepsThePermissionsInsideAClosedBlock() throws Exception {
    String html = page("/explore", user(OWNER_EMAIL));

    assertPermissionLabels(html);
    int details = html.indexOf("<details");
    int permissions = html.indexOf("Quién puede invitar dentro de la app");
    assertThat(html.substring(details, html.indexOf('>', details)), not(containsString(" open")));
    assertThat("los permisos van adentro", permissions, greaterThan(details));
    assertThat(html.indexOf("</details>"), greaterThan(permissions));
    // La explicación de la visibilidad queda afuera, a la vista.
    assertThat(details, greaterThan(html.indexOf(VISIBILITY_HELP)));
    assertThat(html, containsString("role=\"switch\" id=\"plan-public\""));
  }

  @Test
  public void theDetailUsesTheSameNamesAsTheWizard() throws Exception {
    String location = mockMvc
      .perform(
        post("/plans")
          .with(user(OWNER_EMAIL))
          .with(csrf())
          .param("name", "Plan con nombres")
          .param("eventDate", "2099-12-31")
      )
      .andExpect(status().is3xxRedirection())
      .andReturn()
      .getResponse()
      .getRedirectedUrl();
    String html = page(location, user(OWNER_EMAIL));

    assertPermissionLabels(html);
    assertThat(
      html,
      containsString("<label v-pre for=\"eventTime\" class=\"field-label\">Hora de inicio</label>")
    );
  }

  @Test
  public void theAdminFormReadsTheSame() throws Exception {
    assertPermissionLabels(page("/admin/plans/new", user("admin@test.com").roles("ADMIN")));
  }

  private void assertPermissionLabels(String html) {
    assertThat(html, containsString(">Quién puede invitar dentro de la app</label>"));
    assertThat(html, containsString(">Quién puede invitar por correo</label>"));
    assertThat(html, containsString(">Quién puede gestionar solicitudes</label>"));
    assertThat("una sola vez", html.split(VISIBILITY_HELP, -1).length - 1, is(1));
  }

  private String page(String path, UserRequestPostProcessor visitor) throws Exception {
    return mockMvc
      .perform(get(path).with(visitor))
      .andExpect(status().isOk())
      .andReturn()
      .getResponse()
      .getContentAsString(StandardCharsets.UTF_8);
  }
}
