package com.valhalla.presentation.plan;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

import com.valhalla.domain.place.City;
import com.valhalla.domain.plan.Plan;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** Unit tests of {@link PlanDates}: la fecha de un plan en palabras. */
public class PlanDatesTest {

  private static final ZoneId BUENOS_AIRES = ZoneId.of("America/Argentina/Buenos_Aires");

  @Test
  public void escribeElDiaDeLaSemanaYOmiteElAnioCorriente() {
    PlanDates dates = datesOn(LocalDate.of(2027, 6, 1));

    assertThat(dates.day(LocalDate.of(2027, 1, 4)), is(equalTo("Lunes 4 de enero")));
    assertThat(
      dates.day(LocalDate.of(2026, 12, 26)),
      is(equalTo("Sábado 26 de diciembre de 2026"))
    );
    assertThat(dates.day(LocalDate.of(2028, 1, 1)), is(equalTo("Sábado 1 de enero de 2028")));
  }

  @Test
  public void aceptaLaFechaIsoDeLasTarjetas() {
    PlanDates dates = datesOn(LocalDate.of(2027, 6, 1));

    assertThat(dates.day("2027-01-04"), is(equalTo("Lunes 4 de enero")));
  }

  /** El reloj de la app es UTC: a la noche del 31 ya marca otro año, y acá sigue siendo este. */
  @Test
  public void elAnioCorrienteEsElDelLugarYNoElDeUtc() {
    ZoneId here = BUENOS_AIRES;
    PlanDates lastSecond = new PlanDates(
      Clock.fixed(
        LocalDate.of(2027, 1, 1).atStartOfDay(here).minusSeconds(1).toInstant(),
        ZoneOffset.UTC
      )
    );
    PlanDates firstSecond = new PlanDates(
      Clock.fixed(LocalDate.of(2027, 1, 1).atStartOfDay(here).toInstant(), ZoneOffset.UTC)
    );

    assertThat(lastSecond.day("2026-12-31"), is(equalTo("Jueves 31 de diciembre")));
    assertThat(firstSecond.day("2027-01-04"), is(equalTo("Lunes 4 de enero")));
  }

  /** Una tarjeta pasa cuando termina su último día acá, no en UTC, donde ya es el siguiente. */
  @Test
  public void aCardHasPassedOnceItsLastDayIsOverHere() {
    Instant lateNight = LocalDate.of(2026, 12, 25).atTime(23, 30).atZone(BUENOS_AIRES).toInstant();
    PlanDates dates = new PlanDates(Clock.fixed(lateNight, ZoneOffset.UTC));

    assertThat(dates.hasPassed("2026-12-24", City.BUENOS_AIRES), is(true));
    assertThat(dates.hasPassed("2026-12-25", City.BUENOS_AIRES), is(false));
    assertThat(dates.hasPassed("2026-12-26", City.BUENOS_AIRES), is(false));
    assertThat("sin fecha", dates.hasPassed(null, City.BUENOS_AIRES), is(false));
  }

  /** Lunes a las 20 en Nueva York: el plan de ese lunes sigue allá y en Tokio ya terminó. */
  @Test
  public void eachPlanEndsWithTheDayOfItsCity() {
    PlanDates dates = new PlanDates(
      Clock.fixed(Instant.parse("2026-12-29T01:00:00Z"), ZoneOffset.UTC)
    );
    Plan plan = new Plan();
    plan.setEventDate(LocalDate.of(2026, 12, 28));

    plan.setCity(City.NEW_YORK);
    assertThat(dates.isPast(plan), is(false));
    assertThat(dates.hasPassed("2026-12-28", City.NEW_YORK), is(false));

    plan.setCity(City.TOKYO);
    assertThat(dates.isPast(plan), is(true));
    assertThat(dates.hasPassed("2026-12-28", City.TOKYO), is(true));
  }

  private static PlanDates datesOn(LocalDate today) {
    return new PlanDates(
      Clock.fixed(today.atTime(12, 0).atZone(BUENOS_AIRES).toInstant(), ZoneOffset.UTC)
    );
  }
}
