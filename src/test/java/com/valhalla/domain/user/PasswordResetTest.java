package com.valhalla.domain.user;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import java.time.Instant;
import org.junit.jupiter.api.Test;

public class PasswordResetTest {

  @Test
  public void shouldLastHalfAnHourFromTheRequest() {
    PasswordReset reset = new PasswordReset(
      new User(),
      "hash",
      "account",
      Instant.parse("2026-12-25T10:00:00Z")
    );

    assertThat(reset.getExpiresAt(), is(Instant.parse("2026-12-25T10:30:00Z")));
  }
}
