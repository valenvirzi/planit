package com.valhalla.presentation.plan;

import com.valhalla.domain.plan.PlanDateMove;
import com.valhalla.language.Languages;
import com.valhalla.language.Texts;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;

/** La confirmacion de guardar un plan, con lo que se corrio por cambiarle la fecha. */
final class PlanDateMoveNotice {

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
    return confirmation + " " + moved(dates, move.days());
  }

  private static String moved(List<LocalDate> dates, long days) {
    LocalDate from = Collections.min(dates);
    LocalDate to = Collections.max(dates);
    String pattern = inOneYear(from, to, days)
      ? Texts.get("plan.date.short")
      : Texts.get("plan.date.full");
    DateTimeFormatter format = DateTimeFormatter.ofPattern(pattern, Languages.current());
    if (from.equals(to)) {
      return dates.size() == 1
        ? Texts.get("plan.date-move.one", format.format(to))
        : Texts.get("plan.date-move.same-day", dates.size(), format.format(to));
    }
    return Texts.get(
      "plan.date-move.range",
      dates.size(),
      Math.abs(days),
      format.format(from),
      format.format(to)
    );
  }
}
