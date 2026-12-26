package com.valhalla.presentation.plan;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanDiscovery;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * [PVP] La fecha de un plan en palabras, con el día de la semana: es lo primero que mira un grupo.
 * El año se escribe solo cuando no es el corriente. Los templates la piden como
 * {@code @planDates.day(...)}: la vista pública, las tarjetas de plan, la solicitud para sumarse y
 * el panel de planes de /explore dicen la fecha igual.
 */
@Component("planDates")
public class PlanDates {

  private static final Locale SPANISH = Locale.forLanguageTag("es-AR");
  private static final DateTimeFormatter WORDS = DateTimeFormatter.ofPattern(
    "EEEE d 'de' MMMM",
    SPANISH
  );
  private static final DateTimeFormatter WORDS_WITH_YEAR = DateTimeFormatter.ofPattern(
    "EEEE d 'de' MMMM 'de' yyyy",
    SPANISH
  );

  private final Clock clock;

  @Autowired
  public PlanDates(Clock clock) {
    this.clock = clock;
  }

  /** "Lunes 4 de enero", o "Lunes 4 de enero de 2027" fuera del año corriente. */
  public String day(LocalDate date) {
    boolean thisYear = date.getYear() == PlanDiscovery.today(this.clock).getYear();
    String label = (thisYear ? WORDS : WORDS_WITH_YEAR).format(date);
    return label.substring(0, 1).toUpperCase(SPANISH) + label.substring(1);
  }

  /** Si el plan ya pasó, contando hasta el final de su último día. */
  public boolean isPast(Plan plan) {
    return plan.isPast(PlanDiscovery.today(this.clock));
  }

  /** Lo mismo para una tarjeta, que lleva el último día del plan como texto ISO o {@code null}. */
  public boolean hasPassed(String lastDay) {
    return (lastDay != null && LocalDate.parse(lastDay).isBefore(PlanDiscovery.today(this.clock)));
  }

  /** Las tarjetas llevan la fecha como texto ISO: comparten el modelo con la API. */
  public String day(String isoDate) {
    return day(LocalDate.parse(isoDate));
  }
}
