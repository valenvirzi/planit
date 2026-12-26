package com.valhalla.presentation.plan;

import com.valhalla.domain.plan.PlanDateMove;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;

/** [SCH] La confirmacion de guardar un plan, con lo que se corrio por cambiarle la fecha. */
final class PlanDateMoveNotice {

  private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("dd/MM");
  private static final DateTimeFormatter WITH_YEAR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private PlanDateMoveNotice() {}

  /** El año sobra solo si las fechas de antes y las de ahora caen todas en el mismo. */
  private static boolean inOneYear(LocalDate from, LocalDate to, long days) {
    List<LocalDate> ends = List.of(from, to, from.minusDays(days), to.minusDays(days));
    return Collections.min(ends).getYear() == Collections.max(ends).getYear();
  }

  static String after(String confirmation, PlanDateMove move) {
    List<LocalDate> dates = move.stopDates();
    if (dates.isEmpty()) {
      return confirmation;
    }
    LocalDate from = Collections.min(dates);
    LocalDate to = Collections.max(dates);
    boolean one = dates.size() == 1;
    String stops = one
      ? "La parada con horario fijo"
      : "Las " + dates.size() + " paradas con horario fijo";
    DateTimeFormatter format = inOneYear(from, to, move.days()) ? SHORT : WITH_YEAR;
    if (from.equals(to)) {
      return (
        confirmation + " " + stops + (one ? " pasó al " : " pasaron al ") + format.format(to) + "."
      );
    }
    long days = Math.abs(move.days());
    return (
      confirmation +
      " " +
      stops +
      " se corrieron " +
      days +
      (days == 1 ? " día" : " días") +
      ": ahora van del " +
      format.format(from) +
      " al " +
      format.format(to) +
      "."
    );
  }
}
