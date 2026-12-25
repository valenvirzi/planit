package com.valhalla.presentation.plan;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanScheduleCalculator;
import com.valhalla.domain.plan.TransportMode;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.presentation.place.CategoryLabels;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * [PRINT] Modelo de la hoja imprimible del itinerario: los dias, las paradas de cada dia y el
 * tramo de traslado hacia la parada siguiente.
 *
 * <p>Se arma en Java y no reciclando el DOM del detalle: ahi el recorrido lo pinta Vue y la vista
 * publica lo renderiza server-side con otro markup. Un unico modelo deja las dos vistas con el
 * mismo papel y se puede probar sin levantar el navegador. La agrupacion por dia copia la del JS
 * (fechas consecutivas iguales forman un grupo; una fecha que reaparece arranca un dia nuevo) y el
 * numero de parada es global, el mismo de los marcadores del mapa.
 *
 * <p>La vista publica tambien dibuja el recorrido en pantalla con estos dias y tramos.
 */
public record PrintSheet(List<Day> days) {
  /** Horario sin hora de inicio: la parada todavia no tiene lugar en el reloj. */
  public static final String NO_SCHEDULE = "Horario por definir";

  private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
  private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("dd/MM");
  private static final int MINUTES_PER_HOUR = 60;

  private static final Map<TransportMode, String> MODE_LABELS = Map.of(
    TransportMode.WALK,
    "a pie",
    TransportMode.BIKE,
    "en bici",
    TransportMode.BUS,
    "en colectivo",
    TransportMode.CAR,
    "en auto"
  );

  /**
   * Un dia del itinerario.
   *
   * @param number numero de jornada, desde 1
   * @param date fecha de la jornada, o {@code null} si sus paradas todavia no la tienen
   * @param stops paradas de ese dia, en el orden del itinerario
   */
  public record Day(int number, LocalDate date, List<Stop> stops) {
    /** Encabezado impreso, con el numero de jornada y la fecha corta cuando la hay. */
    public String label() {
      String label = "Día " + this.number;
      return this.date == null ? label : label + " · " + SHORT_DATE.format(this.date);
    }
  }

  /**
   * Una parada del itinerario impreso.
   *
   * @param number numero global de la parada, el mismo de los marcadores del mapa
   * @param name nombre del lugar
   * @param category categoria traducida al espanol
   * @param schedule rango horario ({@code 09:00 – 10:30}) o {@link #NO_SCHEDULE}
   * @param duration duracion de la visita ({@code 45m}, {@code 1h 30m})
   * @param address direccion del lugar, vacia si no tiene
   * @param leg tramo hacia la parada siguiente del mismo dia, o {@code null} si es la ultima
   */
  public record Stop(
    int number,
    String name,
    String category,
    String schedule,
    String duration,
    String address,
    String leg
  ) {}

  /** Arma la hoja de un plan; un plan nulo o sin paradas devuelve una hoja sin dias. */
  public static PrintSheet of(Plan plan) {
    if (plan == null || plan.getPlanPlaces() == null || plan.getPlanPlaces().isEmpty()) {
      return new PrintSheet(List.of());
    }
    List<PlanPlace> places = plan.getPlanPlaces();
    List<Day> days = new ArrayList<>();
    List<Stop> currentStops = null;
    LocalDate currentDate = null;
    for (int index = 0; index < places.size(); index++) {
      PlanPlace entry = places.get(index);
      LocalDate date = entry.getVisitDate();
      if (currentStops == null || !Objects.equals(currentDate, date)) {
        currentStops = new ArrayList<>();
        days.add(new Day(days.size() + 1, date, currentStops));
        currentDate = date;
      }
      PlanPlace next = index + 1 < places.size() ? places.get(index + 1) : null;
      currentStops.add(stop(plan, entry, index + 1, next, date));
    }
    return new PrintSheet(
      days.stream().map(day -> new Day(day.number(), day.date(), List.copyOf(day.stops()))).toList()
    );
  }

  private static Stop stop(Plan plan, PlanPlace entry, int number, PlanPlace next, LocalDate date) {
    Place place = entry.getPlace();
    int duration = PlanScheduleCalculator.effectiveDuration(
      entry.getDurationMinutes(),
      place == null ? null : place.getDefaultDurationMinutes(),
      place == null ? null : place.getCategory()
    );
    return new Stop(
      number,
      place == null ? "" : blankToEmpty(place.getName()),
      CategoryLabels.labelOf(place == null ? null : place.getCategory()),
      schedule(entry.getVisitTime(), duration),
      formatDuration(duration),
      place == null ? "" : blankToEmpty(place.getAddress()),
      leg(plan, entry, next, date)
    );
  }

  private static String schedule(LocalTime start, int duration) {
    if (start == null) {
      return NO_SCHEDULE;
    }
    return CLOCK.format(start) + " – " + CLOCK.format(start.plusMinutes(duration));
  }

  /** Misma cuenta que el chip del detalle: horas enteras sin minutos, y minutos solos bajo la hora. */
  static String formatDuration(int minutes) {
    int total = Math.max(0, minutes);
    int hours = total / MINUTES_PER_HOUR;
    int rest = total % MINUTES_PER_HOUR;
    if (hours == 0) {
      return rest + "m";
    }
    return rest == 0 ? hours + "h" : hours + "h " + rest + "m";
  }

  /**
   * Tramo hacia la parada siguiente, solo dentro del mismo dia: cruzar la medianoche es una jornada
   * nueva, no un viaje. Los minutos fijados a mano mandan; sin ellos se usa la estimacion del
   * planificador con el modo del tramo o el del plan.
   */
  private static String leg(Plan plan, PlanPlace entry, PlanPlace next, LocalDate date) {
    if (next == null || !Objects.equals(date, next.getVisitDate())) {
      return null;
    }
    // `PlanSchedule#getTransportMode` ya normaliza el nulo a WALK, asi que el modo nunca llega
    // nulo aca; el fallback del mapa de etiquetas cubre un enum nuevo sin traducir.
    TransportMode mode = entry.getTransportModeToNext() == null
      ? plan.getTransportMode()
      : entry.getTransportModeToNext();
    return (
      legMinutes(plan, entry, next) +
      " min " +
      MODE_LABELS.getOrDefault(mode, MODE_LABELS.get(TransportMode.WALK))
    );
  }

  /** Minutos del tramo entre dos paradas seguidas, con los fijados a mano por delante. */
  static int legMinutes(Plan plan, PlanPlace entry, PlanPlace next) {
    return PlanScheduleCalculator.travelMinutes(
      calculatorStop(entry),
      calculatorStop(next),
      plan.getTransportMode()
    );
  }

  private static PlanScheduleCalculator.Stop calculatorStop(PlanPlace entry) {
    Place place = entry.getPlace();
    return new PlanScheduleCalculator.Stop(
      entry.getVisitDate(),
      entry.getVisitTime(),
      entry.getDurationMinutes(),
      place == null ? null : place.getDefaultDurationMinutes(),
      place == null ? null : place.getCategory(),
      place == null ? null : place.getLatitude(),
      place == null ? null : place.getLongitude(),
      entry.getTransportModeToNext(),
      entry.getTravelMinutesToNext()
    );
  }

  private static String blankToEmpty(String value) {
    return value == null ? "" : value.trim();
  }
}
