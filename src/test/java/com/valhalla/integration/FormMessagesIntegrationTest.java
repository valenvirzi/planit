package com.valhalla.integration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.domain.user.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/** Un formulario rechazado tiene que decir por qué, en el idioma de la app y en la página. */
@WebIntegrationTest
@Transactional
public class FormMessagesIntegrationTest {

  private static final String EMAIL = "mensajes@unlam.edu.ar";
  private static final String PASSWORD = "password123";

  @Autowired
  private WebApplicationContext wac;

  @Autowired
  private UserService userService;

  private MockMvc mockMvc;

  @BeforeEach
  public void setUp() {
    this.mockMvc = MockMvcBuilders.webAppContextSetup(this.wac).apply(springSecurity()).build();
    this.userService.create(EMAIL, PASSWORD, "USER", "Ada", "Lovelace");
  }

  @Test
  @WithMockUser(username = EMAIL)
  public void aNumberThatDoesNotFitIsExplainedInSpanish() throws Exception {
    this.mockMvc.perform(
        post("/plans/surprise")
          .with(csrf())
          .param("budget", "20000")
          .param("date", "2999-01-01")
          .param("people", "99999999999")
          .param("style", "mixto")
      )
      .andExpect(status().isOk())
      .andExpect(content().string(containsString("Ingresá un número válido.")))
      .andExpect(content().string(not(containsString("Failed to convert"))));
  }

  /** Un ejemplo adentro del campo se lee como un valor ya cargado, y mandar el form falla. */
  @Test
  @WithMockUser(username = EMAIL)
  public void surpriseFormStartsWithEmptyFieldsAndNoExampleValues() throws Exception {
    String html =
      this.mockMvc.perform(get("/plans/surprise"))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
    String form = html.split("for=\"budget\"")[1].split("</form>")[0];

    assertThat(form, not(containsString("placeholder=")));
    assertThat(form, containsString("Estimamos el costo de cada lugar según su categoría."));
    assertThat(form, not(containsString("museo, parque")));
  }

  @Test
  @WithMockUser(username = EMAIL)
  public void aPasswordThatDoesNotMatchItsConfirmationSaysSo() throws Exception {
    this.mockMvc.perform(
        post("/profile/change-password")
          .with(csrf())
          .param("currentPassword", PASSWORD)
          .param("newPassword", "contrasena-nueva")
          .param("confirmPassword", "contrasena-distinta")
      )
      .andExpect(status().isOk())
      .andExpect(
        content().string(containsString("La contraseña nueva y su confirmación no coinciden"))
      );
  }
}
