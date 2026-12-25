package com.valhalla.presentation.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.planplace.PlanPlace;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Los días que ocupa un plan en el calendario (docs/calendar-prototype.md). */
class PlanCalendarEntryTest {

  @Test
  void unPlanSinParadasQuedaEnSuFecha() {
    Plan plan = plan("2026-12-31", "10:30");

    assertEquals(List.of("2026-12-31 10:30 null"), describe(plan));
  }

  @Test
  void unPlanSinNingunaFechaNoOcupaDias() {
    Plan plan = plan(null, "10:30", stop(null, null));

    assertEquals(List.of(), describe(plan));
  }

  @Test
  void cadaDiaConParadasTieneLaHoraDeSuPrimeraParada() {
    Plan plan = plan(
      "2026-12-31",
      "10:00",
      stop("2026-12-31", "10:00"),
      stop("2026-12-31", "21:00"),
      stop("2027-01-01", "15:00"),
      stop("2027-01-01", "11:30"),
      stop("2027-01-03", null)
    );

    assertEquals(
      List.of(
        "2026-12-31 10:00 Día 1 de 3",
        "2027-01-01 11:30 Día 2 de 3",
        "2027-01-03 null Día 3 de 3"
      ),
      describe(plan)
    );
  }

  @Test
  void mandanLosDiasDeLasParadasYNoLaFechaDelPlan() {
    Plan plan = plan("2027-01-01", "22:30", stop("2027-01-02", "09:00"), stop(null, null));

    assertEquals(List.of("2027-01-02 09:00 null"), describe(plan));
  }

  @Test
  void lasParadasSinFechaNoSacanAlPlanDeSuDia() {
    Plan plan = plan("2027-01-01", null, stop(null, "09:00"));

    assertEquals(List.of("2027-01-01 null null"), describe(plan));
  }

  private static List<String> describe(Plan plan) {
    return PlanCalendarEntry
      .of(plan)
      .stream()
      .map(entry -> entry.date() + " " + entry.time() + " " + entry.dayLabel())
      .toList();
  }

  private static Plan plan(String date, String time, PlanPlace... stops) {
    Plan plan = new Plan();
    plan.setName("Finde en Palermo");
    plan.setEventDate(date == null ? null : LocalDate.parse(date));
    plan.setEventTime(time == null ? null : LocalTime.parse(time));
    Stream.of(stops).forEach(plan::addPlanPlace);
    return plan;
  }

  private static PlanPlace stop(String date, String time) {
    PlanPlace stop = new PlanPlace();
    stop.setVisitDate(date == null ? null : LocalDate.parse(date));
    stop.setVisitTime(time == null ? null : LocalTime.parse(time));
    return stop;
  }
}
