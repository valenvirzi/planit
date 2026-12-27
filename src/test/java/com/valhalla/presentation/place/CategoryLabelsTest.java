package com.valhalla.presentation.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.language.Languages;
import com.valhalla.language.Texts;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

public class CategoryLabelsTest {

  private static final Path JS_LABELS = Path.of(
    "src/main/webapp/resources/core/js/texts/categories.js"
  );

  private final CategoryLabels labels = new CategoryLabels();

  @Test
  public void everyCategoryHasTheSameLabelsAsTheJavaScriptTable() throws IOException {
    String js = Files.readString(JS_LABELS, StandardCharsets.UTF_8);
    for (PlaceCategory category : PlaceCategory.values()) {
      String key = "common.category." + category.name().toLowerCase(Locale.ROOT);
      String spanish = Texts.messageSource().getMessage(key, null, Languages.SPANISH);
      String english = Texts.messageSource().getMessage(key, null, Languages.ENGLISH);
      assertThat(
        js,
        containsString("%s: { es: '%s', en: '%s' }".formatted(category, spanish, english))
      );
    }
  }

  @Test
  public void acceptsTheEnumNameAndFallsBackToOther() {
    assertThat(labels.of("CAFE"), is(equalTo("Café")));
    assertThat(labels.of(null), is(equalTo("Otro")));
    assertThat(labels.of("NOPE"), is(equalTo("Otro")));
  }

  @Test
  public void colorStylePointsAtTheBrandToken() {
    assertThat(
      labels.colorStyle(PlaceCategory.PARK),
      is(equalTo("--category-color: var(--category-park)"))
    );
    assertThat(labels.colorStyle(null), is(equalTo("--category-color: var(--category-other)")));
  }
}
