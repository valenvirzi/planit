package com.valhalla.presentation.notification;

import com.valhalla.language.Languages;
import com.valhalla.language.Texts;
import com.valhalla.presentation.city.VisitorCity;
import jakarta.servlet.http.HttpServletRequest;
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
 * Cuándo fue un aviso, contado desde ahora. Los minutos y las horas no dependen de la
 * zona; "Ayer", los días y la fecha se cuentan en la de quien lee ({@link VisitorCity#zoneOf}). Los templates lo piden como {@code @notificationTimes.ago(...)}.
 */
@Component("notificationTimes")
public class NotificationTimes {

  private static final Duration MINUTE = Duration.ofMinutes(1);
  private static final Duration HOUR = Duration.ofHours(1);
  private static final Duration DAY = Duration.ofDays(1);
  private static final int DAYS_BEFORE_DATE = 7;

  private final Clock clock;
  // El pedido en curso: Spring inyecta un proxy, no uno fijo.
  private final HttpServletRequest request;

  @Autowired
  public NotificationTimes(Clock clock, HttpServletRequest request) {
    this.clock = clock;
    this.request = request;
  }

  /** "Recién", "Hace 5 min", "Hace 3 h", "Ayer", "Hace 4 días"; desde una semana, la fecha. */
  public String ago(Instant at) {
    Instant now = this.clock.instant();
    Duration elapsed = Duration.between(at, now);
    if (elapsed.compareTo(MINUTE) < 0) {
      return Texts.get("notifications.time.just-now");
    }
    if (elapsed.compareTo(HOUR) < 0) {
      return Texts.get("notifications.time.minutes", elapsed.toMinutes());
    }
    if (elapsed.compareTo(DAY) < 0) {
      return Texts.get("notifications.time.hours", elapsed.toHours());
    }
    ZoneId zone = VisitorCity.zoneOf(this.request);
    LocalDate today = LocalDate.ofInstant(now, zone);
    LocalDate day = LocalDate.ofInstant(at, zone);
    if (day.equals(today.minusDays(1))) {
      return Texts.get("notifications.time.yesterday");
    }
    long days = ChronoUnit.DAYS.between(day, today);
    if (days < DAYS_BEFORE_DATE) {
      return Texts.get("notifications.time.days", days);
    }
    String pattern = Texts.get(
      day.getYear() == today.getYear() ? "notifications.date.day" : "notifications.date.day-year"
    );
    return DateTimeFormatter.ofPattern(pattern, Languages.current()).format(day);
  }

  /** "Viernes 25 de diciembre de 2026, 14:41": el momento exacto, para el {@code title}. */
  public String full(Instant at) {
    Locale language = Languages.current();
    String label = DateTimeFormatter
      .ofPattern(Texts.get("notifications.date.exact"), language)
      .format(at.atZone(VisitorCity.zoneOf(this.request)));
    return label.substring(0, 1).toUpperCase(language) + label.substring(1);
  }
}
