package com.valhalla.domain.plan;

import java.time.LocalDate;
import java.util.List;

/**
 * [SCH] Lo que paso con las paradas de horario fijo al cambiar la fecha del plan.
 *
 * @param days dias que se corrieron, negativos hacia atras; 0 si la fecha no cambio
 * @param stopDates dia nuevo de cada parada fijada que se movio, en el orden del recorrido
 */
public record PlanDateMove(long days, List<LocalDate> stopDates) {
  public static final PlanDateMove NONE = new PlanDateMove(0, List.of());
}
