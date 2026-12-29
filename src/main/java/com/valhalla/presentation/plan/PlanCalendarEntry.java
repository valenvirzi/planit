package com.valhalla.presentation.plan;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.language.Texts;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

/**
 * Un plan en uno de sus días: el calendario muestra el plan en cada día en el que tiene paradas.
 *
 * @param plan el plan
 * @param date el día
 * @param time a qué hora empieza ese día, o {@code null} si todavía no se sabe
 * @param day qué jornada del plan es, desde 1
 * @param days cuántas jornadas tiene el plan
 */
public record PlanCalendarEntry(Plan plan, LocalDate date, LocalTime time, int day, int days) {
  /** Por hora, con las que no la tienen al final. */
  static final Comparator<PlanCalendarEntry> BY_TIME = Comparator.comparing(
    PlanCalendarEntry::time,
    Comparator.nullsLast(Comparator.naturalOrder())
  );

  /** Los días del plan en orden. Sin paradas con fecha queda el del plan, y sin ese, ninguno. */
  static List<PlanCalendarEntry> of(Plan plan) {
    List<LocalDate> stopDays = plan
      .getPlanPlaces()
      .stream()
      .map(PlanPlace::getVisitDate)
      .filter(Objects::nonNull)
      .distinct()
      .sorted()
      .toList();
    List<LocalDate> days = stopDays.isEmpty() && plan.getEventDate() != null
      ? List.of(plan.getEventDate())
      : stopDays;
    return IntStream
      .range(0, days.size())
      .mapToObj(index ->
        new PlanCalendarEntry(
          plan,
          days.get(index),
          startOn(plan, days.get(index)),
          index + 1,
          days.size()
        )
      )
      .toList();
  }

  /** "Día 2 de 3" en un plan de varios días, o {@code null} en el resto. */
  public String dayLabel() {
    return days == 1 ? null : Texts.get("calendar.entry.day", day, days);
  }

  /** El primer día arranca a la hora del plan; los demás, con su primera parada. */
  private static LocalTime startOn(Plan plan, LocalDate date) {
    if (date.equals(plan.getEventDate()) && plan.getEventTime() != null) {
      return plan.getEventTime();
    }
    return plan
      .getPlanPlaces()
      .stream()
      .filter(stop -> date.equals(stop.getVisitDate()))
      .map(PlanPlace::getVisitTime)
      .filter(Objects::nonNull)
      .min(Comparator.naturalOrder())
      .orElse(null);
  }
}
