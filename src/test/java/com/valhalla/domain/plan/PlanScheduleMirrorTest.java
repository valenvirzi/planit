package com.valhalla.domain.plan;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;

import com.valhalla.domain.place.PlaceCategory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * [SCH] El detalle recalcula el resumen del itinerario en el navegador y la vista compartida lo
 * recibe del servidor: los dos dicen lo mismo solo si {@code lib/plan-schedule.js} usa los mismos
 * valores que {@link PlanScheduleCalculator}. Que además hagan la misma cuenta lo comprueba
 * {@code PlanDetailMapE2E} con las dos páginas a la vista.
 */
public class PlanScheduleMirrorTest {

  private static final Path JS_MIRROR = Path.of(
    "src/main/webapp/resources/core/js/lib/plan-schedule.js"
  );

  private String js;

  @BeforeEach
  public void readTheMirror() throws IOException {
    this.js = Files.readString(JS_MIRROR, StandardCharsets.UTF_8);
  }

  @Test
  public void laDistanciaUsaElMismoRodeoYElMismoRadio() {
    assertThat(jsConstant("ROAD_FACTOR"), is(PlanScheduleCalculator.ROAD_FACTOR));
    assertThat(jsConstant("EARTH_RADIUS_KM"), is(PlanScheduleCalculator.EARTH_RADIUS_KM));
  }

  @Test
  public void elTrasladoUsaLosMismosLimitesYVelocidades() {
    assertThat(
      jsConstant("DEFAULT_GAP_MINUTES"),
      is((double) PlanScheduleCalculator.DEFAULT_GAP_MINUTES)
    );
    assertThat(jsConstant("MIN_GAP_MINUTES"), is((double) PlanScheduleCalculator.MIN_GAP_MINUTES));
    assertThat(jsConstant("MAX_GAP_MINUTES"), is((double) PlanScheduleCalculator.MAX_GAP_MINUTES));
    for (TransportMode mode : TransportMode.values()) {
      assertThat(mode.name(), jsEntry("TRANSPORT_SPEEDS", mode.name()), is(mode.speedKmh()));
    }
  }

  @Test
  public void cadaCategoriaDuraLoMismo() {
    for (PlaceCategory category : PlaceCategory.values()) {
      assertThat(
        category.name(),
        jsEntry("CATEGORY_MINUTES", category.name()),
        is((double) PlanScheduleCalculator.defaultDurationMinutes(category))
      );
    }
  }

  @Test
  public void unaVisitaTieneLosMismosLimites() {
    assertThat(
      jsConstant("MIN_VISIT_MINUTES"),
      is((double) PlanScheduleCalculator.MIN_VISIT_MINUTES)
    );
    assertThat(
      jsConstant("MAX_VISIT_MINUTES"),
      is((double) PlanScheduleCalculator.MAX_VISIT_MINUTES)
    );
  }

  private double jsConstant(String name) {
    return number(Pattern.compile("const " + name + " = ([\\d.]+);"), name);
  }

  private double jsEntry(String table, String key) {
    assertThat(js, containsString("const " + table + " = {"));
    return number(
      Pattern.compile("const " + table + " = \\{[^}]*?\\b" + key + ": ([\\d.]+)"),
      table + "." + key
    );
  }

  private double number(Pattern pattern, String what) {
    Matcher matcher = pattern.matcher(js);
    assertThat(what + " está en " + JS_MIRROR, matcher.find(), is(true));
    return Double.parseDouble(matcher.group(1));
  }
}
