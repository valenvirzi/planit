package com.valhalla.presentation.notification;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * [NOTIF] AC-22: cuándo fue un aviso, contado desde ahora. Los minutos y las horas no dependen de la
 * zona; "Ayer", los días y la fecha se cuentan en la de Buenos Aires y no en la del servidor, que en
 * Docker es UTC. Los templates lo piden como {@code @notificationTimes.ago(...)}.
 */
@Component("notificationTimes")
public class NotificationTimes {

  private static final ZoneId ZONE = ZoneId.of("America/Argentina/Buenos_Aires");
  private static final Locale SPANISH = Locale.forLanguageTag("es-AR");
  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d 'de' MMMM", SPANISH);
  private static final DateTimeFormatter DATE_WITH_YEAR = DateTimeFormatter.ofPattern(
    "d 'de' MMMM 'de' yyyy",
    SPANISH
  );
  private static final DateTimeFormatter EXACT = DateTimeFormatter.ofPattern(
    "EEEE d 'de' MMMM 'de' yyyy, HH:mm",
    SPANISH
  );
  private static final Duration MINUTE = Duration.ofMinutes(1);
  private static final Duration HOUR = Duration.ofHours(1);
  private static final Duration DAY = Duration.ofDays(1);
  private static final int DAYS_BEFORE_DATE = 7;

  private final Clock clock;

  @Autowired
  public NotificationTimes(Clock clock) {
    this.clock = clock;
  }

  /** "Recién", "Hace 5 min", "Hace 3 h", "Ayer", "Hace 4 días"; desde una semana, la fecha. */
  public String ago(Instant at) {
    Instant now = this.clock.instant();
    Duration elapsed = Duration.between(at, now);
    if (elapsed.compareTo(MINUTE) < 0) {
      return "Recién";
    }
    if (elapsed.compareTo(HOUR) < 0) {
      return "Hace " + elapsed.toMinutes() + " min";
    }
    if (elapsed.compareTo(DAY) < 0) {
      return "Hace " + elapsed.toHours() + " h";
    }
    LocalDate today = LocalDate.ofInstant(now, ZONE);
    LocalDate day = LocalDate.ofInstant(at, ZONE);
    if (day.equals(today.minusDays(1))) {
      return "Ayer";
    }
    long days = ChronoUnit.DAYS.between(day, today);
    if (days < DAYS_BEFORE_DATE) {
      return "Hace " + days + " días";
    }
    return (day.getYear() == today.getYear() ? DATE : DATE_WITH_YEAR).format(day);
  }

  /** "Viernes 25 de diciembre de 2026, 14:41": el momento exacto, para el {@code title}. */
  public String full(Instant at) {
    String label = EXACT.format(at.atZone(ZONE));
    return label.substring(0, 1).toUpperCase(SPANISH) + label.substring(1);
  }
}
