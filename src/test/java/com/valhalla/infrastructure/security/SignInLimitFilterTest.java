package com.valhalla.infrastructure.security;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import com.valhalla.config.MutableClock;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** El límite encendido se prueba con la cadena entera en {@code SignInLimitTest}. */
public class SignInLimitFilterTest {

  @Test
  public void inDevelopmentNothingIsLimited() throws Exception {
    SignInLimitFilter filter = new SignInLimitFilter(
      null,
      null,
      new MutableClock(),
      new MockEnvironment()
    );
    AtomicInteger passed = new AtomicInteger();

    for (int i = 0; i <= SignInLimitFilter.LIMIT; i++) {
      filter.doFilter(
        new MockHttpServletRequest("POST", "/auth/validate-login"),
        new MockHttpServletResponse(),
        (request, response) -> passed.incrementAndGet()
      );
    }

    assertThat(passed.get(), is(SignInLimitFilter.LIMIT + 1));
  }
}
