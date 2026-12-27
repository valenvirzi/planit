package com.valhalla.integration;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.valhalla.config.MutableClock;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.ForwardedHeaderFilter;

/**
 * [AUT] AC-25: los forms que prueban contraseñas o crean cuentas tienen un límite por visitante. Está
 * apagado en desarrollo, así que esta clase corre como un despliegue.
 */
@WebIntegrationTest
@TestPropertySource(properties = "live.reload=false")
public class SignInLimitTest {

  private static final int LIMIT = 20;
  private static final String LOGIN = "/auth/validate-login";

  @Autowired
  private WebApplicationContext context;

  @Autowired
  private MutableClock clock;

  private MockMvc mvc;

  @BeforeEach
  public void setUp() {
    // The proxy header is read as in the real app, where this filter runs first.
    mvc =
      MockMvcBuilders
        .webAppContextSetup(context)
        .addFilters(new ForwardedHeaderFilter())
        .apply(springSecurity())
        .build();
    // Each test starts with the windows of the previous one already over.
    clock.advance(Duration.ofMinutes(10));
  }

  @ParameterizedTest
  @ValueSource(strings = { LOGIN, "/admin/validate-login", "/auth/register", "/auth/recover" })
  public void pastTheLimitItAsksToWait(String form) throws Exception {
    for (int i = 0; i < LIMIT; i++) {
      submit(form, "203.0.113.7").andExpect(status().is(notTooMany()));
    }

    submit(form, "203.0.113.7")
      .andExpect(status().isTooManyRequests())
      .andExpect(header().string("Retry-After", "600"))
      .andExpect(content().string(containsString("Demasiados intentos")));

    clock.advance(Duration.ofMinutes(10));
    submit(form, "203.0.113.7").andExpect(status().is(notTooMany()));
  }

  /** El principio del encabezado lo escribe quien manda el pedido: cambiarlo no puede servir. */
  @Test
  public void anInventedAddressDoesNotResetTheCount() throws Exception {
    for (int i = 0; i < LIMIT; i++) {
      submit(LOGIN, "198.51.100." + i + ", 203.0.113.7");
    }

    submit(LOGIN, "198.51.100.99, 203.0.113.7").andExpect(status().isTooManyRequests());
    submit(LOGIN, "203.0.113.8").andExpect(status().is(notTooMany()));
  }

  @Test
  public void openingTheFormIsNeverLimited() throws Exception {
    for (int i = 0; i <= LIMIT; i++) {
      submit(LOGIN, "203.0.113.7");
    }

    mvc
      .perform(get("/auth/login").header("X-Forwarded-For", "203.0.113.7"))
      .andExpect(status().isOk());
  }

  private ResultActions submit(String form, String forwardedFor) throws Exception {
    return mvc.perform(post(form).header("X-Forwarded-For", forwardedFor).with(csrf()));
  }

  private static org.hamcrest.Matcher<Integer> notTooMany() {
    return org.hamcrest.Matchers.not(429);
  }
}
