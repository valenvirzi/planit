package com.valhalla.infrastructure.sample;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.in;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;

import com.valhalla.domain.place.BoundingBox;
import com.valhalla.domain.place.City;
import com.valhalla.infrastructure.sample.SampleCity.Bilingual;
import com.valhalla.infrastructure.sample.SampleCity.Photo;
import com.valhalla.infrastructure.sample.SampleCity.SamplePlace;
import com.valhalla.infrastructure.sample.SampleCity.SamplePlan;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Lo que una mano puede romper al editar {@code sample-data/*.json} sin que nada más lo note. */
public class SampleCityTest {

  private static final Path IMAGES = Path.of("src/main/webapp/resources/images");

  @ParameterizedTest
  @EnumSource(City.class)
  void everyPlaceIsCompleteAndInItsCity(City city) {
    SampleCity sample = SampleCity.of(city);

    assertThat(sample.places(), hasSize(greaterThanOrEqualTo(8)));
    List<String> ids = sample.places().stream().map(SamplePlace::id).toList();
    assertThat(ids.stream().distinct().toList(), hasSize(ids.size()));
    BoundingBox area = city.getArea();
    for (SamplePlace place : sample.places()) {
      assertBilingual(place.id(), place.name());
      assertBilingual(place.id(), place.description());
      assertThat(place.id(), place.address().isBlank(), is(false));
      boolean inside =
        place.latitude() > area.south() &&
        place.latitude() < area.north() &&
        place.longitude() > area.west() &&
        place.longitude() < area.east();
      assertThat(place.id() + " está en " + city, inside, is(true));
    }
  }

  @ParameterizedTest
  @EnumSource(City.class)
  void everyPhotoIsOursAndSaysWhoseItIs(City city) throws Exception {
    Path folder = IMAGES.resolve("places").resolve(city.getSlug());
    List<SamplePlace> places = SampleCity.of(city).places();
    for (SamplePlace place : places) {
      assertThat(
        place.id() + " tiene el dibujo de su categoría",
        Files.exists(
          IMAGES
            .resolve("categories")
            .resolve(place.category().name().toLowerCase(Locale.ROOT) + ".svg")
        ),
        is(true)
      );
      Photo photo = place.photo();
      Path file = folder.resolve(place.id() + ".webp");
      assertThat(file + " existe si hay crédito", Files.exists(file), is(photo != null));
      if (photo != null) {
        assertThat(place.id(), photo.author().isBlank(), is(false));
        assertThat(
          photo.license(),
          matchesPattern("CC (BY|BY-SA) .+|CC0|Public domain|Attribution")
        );
        assertThat(photo.sourceUrl(), startsWith("https://commons.wikimedia.org/wiki/File:"));
        if (photo.license().startsWith("CC")) {
          assertThat(photo.licenseUrl(), startsWith("https://creativecommons.org/"));
        }
        assertThat(file + " es liviana", Files.size(file), is(lessThan(250_000L)));
      }
    }
    try (Stream<Path> files = Files.list(folder)) {
      List<String> used = places.stream().map(place -> place.id() + ".webp").toList();
      assertThat(
        files.map(file -> file.getFileName().toString()).toList(),
        everyItem(is(in(used)))
      );
    }
  }

  @ParameterizedTest
  @EnumSource(City.class)
  void everyPlanCanBePublished(City city) {
    SampleCity sample = SampleCity.of(city);
    List<String> ids = sample.places().stream().map(SamplePlace::id).toList();

    assertThat(sample.plans(), hasSize(greaterThanOrEqualTo(2)));
    for (SamplePlan plan : sample.plans()) {
      assertBilingual(city + "", plan.name());
      assertBilingual(city + "", plan.description());
      assertThat(plan.name().es(), plan.stops(), hasSize(greaterThanOrEqualTo(2)));
      assertThat(plan.stops(), everyItem(is(in(ids))));
      // Solo opina quien va, y quien publica no se califica a sí mismo.
      int guests = Math.max(0, plan.people().size() - 1);
      assertThat(plan.name().es(), guests, is(greaterThanOrEqualTo(plan.ratings().size())));
      List<Integer> impossible = plan.ratings().stream().filter(r -> r < 1 || r > 5).toList();
      assertThat(plan.name().es(), impossible, is(empty()));
    }
  }

  private static void assertBilingual(String where, Bilingual text) {
    assertThat(where, text.es().isBlank() || text.en().isBlank(), is(false));
    assertThat(where, Math.max(text.es().length(), text.en().length()), is(lessThan(255)));
  }
}
