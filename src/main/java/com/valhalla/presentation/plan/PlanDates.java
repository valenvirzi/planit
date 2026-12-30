package com.valhalla.presentation.plan;

import com.valhalla.domain.place.City;
import com.valhalla.domain.plan.Plan;
import com.valhalla.language.Languages;
import com.valhalla.language.Texts;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * La fecha de un plan en palabras, con el día de la semana: es lo primero que mira un grupo.
 * El año se escribe solo cuando no es el corriente. Los templates la piden como
 * {@code @planDates.day(...)}: la vista pública, las tarjetas de plan, la solicitud para sumarse y
 * el panel de planes de /explore dicen la fecha igual.
 */
@Component("planDates")
public class PlanDates {

  private final Clock clock;

  @Autowired
  public PlanDates(Clock clock) {
    this.clock = clock;
  }

  /** "Lunes 4 de enero", o "Lunes 4 de enero de 2027" fuera del año corriente; "Monday, January 4". */
  public String day(LocalDate date) {
    boolean thisYear = isCurrentYear(date.getYear());
    Locale language = Languages.current();
    String pattern = Texts.get(thisYear ? "common.date.day" : "common.date.day-year");
    String label = DateTimeFormatter.ofPattern(pattern, language).format(date);
    return label.substring(0, 1).toUpperCase(language) + label.substring(1);
  }

  /**
   * En Año Nuevo hay ciudades en dos años a la vez: vale cualquiera de los dos, desde la primera que
   * lo empieza hasta la última que lo termina.
   */
  private boolean isCurrentYear(int year) {
    Instant now = this.clock.instant();
    return (
      year == now.atOffset(ZoneOffset.ofHours(14)).getYear() ||
      year == now.atOffset(ZoneOffset.ofHours(-12)).getYear()
    );
  }

  /** Si el plan ya pasó, contando hasta el final de su último día. */
  public boolean isPast(Plan plan) {
    return plan.isPast(this.clock);
  }

  /** Lo mismo para una tarjeta, que lleva el último día del plan como texto ISO o {@code null}. */
  public boolean hasPassed(String lastDay, City city) {
    return lastDay != null && LocalDate.parse(lastDay).isBefore(city.today(this.clock));
  }

  /** Las tarjetas llevan la fecha como texto ISO: comparten el modelo con la API. */
  public String day(String isoDate) {
    return day(LocalDate.parse(isoDate));
  }
}
