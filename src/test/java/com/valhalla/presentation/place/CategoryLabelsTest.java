package com.valhalla.presentation.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

import com.valhalla.domain.place.PlaceCategory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

public class CategoryLabelsTest {

  private static final Path JS_LABELS = Path.of(
    "src/main/webapp/resources/core/js/lib/category-labels.js"
  );

  private final CategoryLabels labels = new CategoryLabels();

  @Test
  public void everyCategoryHasTheSameLabelAsTheJavaScriptTable() throws IOException {
    String js = Files.readString(JS_LABELS, StandardCharsets.UTF_8);
    for (PlaceCategory category : PlaceCategory.values()) {
      assertThat(js, containsString(category.name() + ": '" + labels.of(category) + "'"));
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
