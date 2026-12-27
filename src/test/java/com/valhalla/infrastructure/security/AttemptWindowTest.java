package com.valhalla.infrastructure.security;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import com.valhalla.config.MutableClock;
import java.time.Duration;
import org.junit.jupiter.api.Test;

public class AttemptWindowTest {

  private static final Duration LENGTH = Duration.ofMinutes(10);

  private final MutableClock clock = new MutableClock();
  private final AttemptWindow attempts = new AttemptWindow(2, LENGTH, clock);

  @Test
  public void allowsUpToTheLimitAndCountsEachKeyApart() {
    assertThat(attempts.allows("ana"), is(true));
    assertThat(attempts.allows("ana"), is(true));
    assertThat(attempts.allows("ana"), is(false));
    assertThat(attempts.allows("beto"), is(true));
  }

  @Test
  public void startsOverWhenTheWindowEndsEvenIfAttemptsNeverStopped() {
    attempts.allows("ana");
    attempts.allows("ana");
    clock.advance(LENGTH.minusMinutes(1));
    assertThat(attempts.allows("ana"), is(false));

    clock.advance(Duration.ofMinutes(1));

    assertThat(attempts.allows("ana"), is(true));
  }

  @Test
  public void forgetsTheExpiredKeysInsteadOfGrowingForever() {
    for (int i = 0; i < 100; i++) {
      attempts.allows("visitor" + i);
    }
    clock.advance(LENGTH);

    attempts.allows("ana");

    assertThat(attempts.size(), is(1));
  }

  @Test
  public void keepsACeilingEvenIfNothingHasExpired() {
    for (int i = 0; i < AttemptWindow.MAX_KEYS + 50; i++) {
      attempts.allows("visitor" + i);
    }

    assertThat(attempts.size(), is(AttemptWindow.MAX_KEYS));
  }
}
