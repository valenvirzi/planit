package com.valhalla.e2e;

import java.util.List;
import org.hamcrest.MatcherAssert;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;

class SpanishTextTest {

  private final SpanishText spanish = new SpanishText(List.of());

  @Test
  void shouldCatchCommonSpanishWordsNotPoisonedByLanguageSwitcherOrExamples() {
    MatcherAssert.assertThat(
      spanish.foundIn("Ver plan en español el 5 de mayo"),
      Matchers.hasItems("Ver", "en", "español", "el", "de", "mayo")
    );
  }

  @Test
  void shouldIgnoreExactLandingExampleAddressesWithoutAllowingLooseWords() {
    MatcherAssert.assertThat(spanish.foundIn("Av. de Mayo 825"), Matchers.empty());
    MatcherAssert.assertThat(spanish.foundIn("El Ateneo Grand Splendid"), Matchers.empty());
  }

  @Test
  void shouldNotTreatDatePatternTokensAsSpanishWords() {
    MatcherAssert.assertThat(spanish.foundIn("59dd"), Matchers.empty());
    MatcherAssert.assertThat(spanish.foundIn("dd"), Matchers.empty());
  }

  @Test
  void shouldReadSpanishScriptLiteralsThatContainEnColon() {
    MatcherAssert.assertThat(
      spanish.foundIn("Todavía hay cambios sin guardar en:"),
      Matchers.hasItems("Todavía", "hay", "cambios", "sin", "guardar", "en")
    );
  }
}
