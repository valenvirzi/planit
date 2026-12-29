package com.valhalla.presentation.plan;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanItinerarySummary;
import com.valhalla.domain.plan.PlanScheduleCalculator;
import com.valhalla.domain.plan.TransportMode;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.language.Languages;
import com.valhalla.language.Texts;
import com.valhalla.presentation.place.CategoryLabels;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Modelo de la hoja imprimible del itinerario: los dias, las paradas de cada dia y el
 * tramo de traslado hacia la parada siguiente.
 *
 * <p>Se arma en Java y no reciclando el DOM del detalle: ahi el recorrido lo pinta Vue y la vista
 * publica lo renderiza server-side con otro markup. Un unico modelo deja las dos vistas con el
 * mismo papel y se puede probar sin levantar el navegador. La agrupacion por dia copia la del JS
 * (fechas consecutivas iguales forman un grupo; una fecha que reaparece arranca un dia nuevo) y el
 * numero de parada es global, el mismo de los marcadores del mapa.
 *
 * <p>La vista publica tambien dibuja el recorrido en pantalla con estos dias y tramos. Su hoja va
 * sin las notas de las visitas; la del detalle, que abre quien participa del plan, las lleva.
 */
public record PrintSheet(List<Day> days) {
  private static final String OLD_SURPRISE_NOTE = "Costo estimado";

  private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

  private static final Map<TransportMode, String> MODE_KEYS = Map.of(
    TransportMode.WALK,
    "print.leg.walk",
    TransportMode.BIKE,
    "print.leg.bike",
    TransportMode.BUS,
    "print.leg.bus",
    TransportMode.CAR,
    "print.leg.car"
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
      if (this.date == null) {
        return Texts.get("print.day", this.number);
      }
      String formatted = DateTimeFormatter
        .ofPattern(Texts.get("print.date.short"), Languages.current())
        .format(this.date);
      return Texts.get("print.day-with-date", this.number, formatted);
    }
  }

  /**
   * Una parada del itinerario impreso.
   *
   * @param number numero global de la parada, el mismo de los marcadores del mapa
   * @param name nombre del lugar
   * @param category categoria traducida al idioma del pedido
   * @param schedule rango horario ({@code 09:00 – 10:30}) o el texto de horario por definir
   * @param duration duracion de la visita ({@code 45m}, {@code 1h 30m})
   * @param address direccion del lugar, vacia si no tiene
   * @param note nota de la visita, vacia si no tiene o si la hoja va sin notas
   * @param leg tramo hacia la parada siguiente del mismo dia, o {@code null} si es la ultima
   */
  public record Stop(
    int number,
    String name,
    String category,
    String schedule,
    String duration,
    String address,
    String note,
    String leg
  ) {}

  /** La hoja de un plan, sin notas; un plan nulo o sin paradas devuelve una hoja sin dias. */
  public static PrintSheet of(Plan plan) {
    return of(plan, false);
  }

  /** La misma hoja con la nota de cada visita, para quien ya las lee en el detalle. */
  public static PrintSheet withNotes(Plan plan) {
    return of(plan, true);
  }

  private static PrintSheet of(Plan plan, boolean withNotes) {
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
      currentStops.add(stop(plan, entry, index + 1, next, withNotes ? note(entry) : ""));
    }
    return new PrintSheet(
      days.stream().map(day -> new Day(day.number(), day.date(), List.copyOf(day.stops()))).toList()
    );
  }

  private static Stop stop(Plan plan, PlanPlace entry, int number, PlanPlace next, String note) {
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
      PlanItinerarySummary.durationLabel(duration),
      place == null ? "" : blankToEmpty(place.getAddress()),
      note,
      leg(plan, entry, next)
    );
  }

  /** La nota que muestra la fila del recorrido: la de un plan sorpresa viejo no la escribio nadie. */
  private static String note(PlanPlace entry) {
    String note = blankToEmpty(entry.getDescription());
    return note.startsWith(OLD_SURPRISE_NOTE) ? "" : note;
  }

  private static String schedule(LocalTime start, int duration) {
    if (start == null) {
      return Texts.get("print.no-schedule");
    }
    return CLOCK.format(start) + " – " + CLOCK.format(start.plusMinutes(duration));
  }

  /**
   * Tramo hacia la parada siguiente, solo dentro del mismo dia: cruzar la medianoche es una jornada
   * nueva, no un viaje. Los minutos fijados a mano mandan; sin ellos se usa la estimacion del
   * planificador con el modo del tramo o el del plan.
   */
  private static String leg(Plan plan, PlanPlace entry, PlanPlace next) {
    if (next == null || !Objects.equals(entry.getVisitDate(), next.getVisitDate())) {
      return null;
    }
    // `PlanSchedule#getTransportMode` ya normaliza el nulo a WALK, asi que el modo nunca llega
    // nulo aca; el fallback del mapa de etiquetas cubre un enum nuevo sin traducir.
    TransportMode mode = entry.getTransportModeToNext() == null
      ? plan.getTransportMode()
      : entry.getTransportModeToNext();
    String key = MODE_KEYS.getOrDefault(mode, MODE_KEYS.get(TransportMode.WALK));
    return Texts.get(key, legMinutes(plan, entry, next));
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
