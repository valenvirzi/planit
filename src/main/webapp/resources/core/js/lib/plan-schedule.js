/**
 * Preview del itinerario para el creador de planes: espeja `PlanScheduleCalculator` (Java) para
 * mostrar el horario mientras se arma el plan. Es solo preview: el horario que se guarda lo
 * calcula el servidor al crear o editar, y si los dos divergen gana el servidor.
 *
 * El cálculo es aritmética de reloj sobre minutos del día más un índice de jornada, nunca sobre
 * objetos `Date`: un `Date` mete zona horaria y horario de verano en una cuenta que no los tiene.
 */

export const CATEGORY_MINUTES = {
  RESTAURANT: 90,
  BAR: 60,
  CAFE: 45,
  MUSEUM: 90,
  PARK: 60,
  SHOPPING: 60,
  NIGHTLIFE: 120,
  CULTURE: 90,
  SPORT: 90,
  OTHER: 60
};

export const TRANSPORT_SPEEDS = { WALK: 4.5, BIKE: 14, BUS: 16, CAR: 22 };

export const TRANSPORT_LABELS = {
  WALK: 'A pie',
  BIKE: 'Bicicleta',
  BUS: 'Colectivo',
  CAR: 'Auto'
};

/** El modo dicho en un tramo: `55 min en colectivo`. */
export const LEG_MODE_LABELS = {
  WALK: 'a pie',
  BIKE: 'en bici',
  BUS: 'en colectivo',
  CAR: 'en auto'
};

/** Límites de la duración que se puede cargar en una parada; los exige el servidor. */
export const MIN_VISIT_MINUTES = 5;
export const MAX_VISIT_MINUTES = 1440;

/** `dd/mm/yyyy` de una fecha ISO `YYYY-MM-DD`; vacío si no hay fecha. */
export function formatDate(isoDate) {
  if (!isoDate) return '';
  const [year, month, day] = isoDate.split('-');
  return day + '/' + month + '/' + year;
}

const DEFAULT_DURATION_MINUTES = 60;
const DEFAULT_DAY_END = '23:00';
const DEFAULT_MODE = 'WALK';
const DEFAULT_GAP_MINUTES = 15;
const MIN_GAP_MINUTES = 5;
const MAX_GAP_MINUTES = 90;
const GAP_ROUNDING_MINUTES = 5;
const ROAD_FACTOR = 1.3;
const EARTH_RADIUS_KM = 6371.0088;
const MINUTES_PER_HOUR = 60;
const MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR;
const MILLISECONDS_PER_DAY = MINUTES_PER_DAY * 60 * 1000;
const CLOCK_PATTERN = /^(\d{1,2}):(\d{2})/;

/** Minutos del día de un `HH:mm`; `null` si el valor no es una hora. */
const minuteOfDay = (value) => {
  const match = CLOCK_PATTERN.exec(String(value || '').trim());
  return match ? Number(match[1]) * MINUTES_PER_HOUR + Number(match[2]) : null;
};

/** Duración de la visita: override, duración del lugar, default de la categoría, 60. */
export function effectiveMinutes(stop) {
  const override = stop?.durationMinutes;
  if (override > 0) return override;
  const place = stop?.place || {};
  if (place.defaultDurationMinutes > 0) {
    return Math.min(place.defaultDurationMinutes, MAX_VISIT_MINUTES);
  }
  return CATEGORY_MINUTES[place.category] ?? DEFAULT_DURATION_MINUTES;
}

const hasCoordinates = (stop) =>
  stop?.place?.latitude != null && stop?.place?.longitude != null;

/** Distancia en línea recta entre dos paradas, en kilómetros. */
function haversineKm(from, to) {
  const fromLatitude = (from.place.latitude * Math.PI) / 180;
  const toLatitude = (to.place.latitude * Math.PI) / 180;
  const deltaLatitude = toLatitude - fromLatitude;
  const deltaLongitude = ((to.place.longitude - from.place.longitude) * Math.PI) / 180;
  const sinLatitude = Math.sin(deltaLatitude / 2);
  const sinLongitude = Math.sin(deltaLongitude / 2);
  const haversine =
    sinLatitude * sinLatitude +
    Math.cos(fromLatitude) * Math.cos(toLatitude) * sinLongitude * sinLongitude;
  return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(haversine));
}

/** Kilómetros del tramo con el rodeo urbano; `null` si a alguna de las dos le falta coordenada. */
export const roadDistanceKm = (from, to) =>
  hasCoordinates(from) && hasCoordinates(to) ? haversineKm(from, to) * ROAD_FACTOR : null;

/**
 * Traslado hacia la parada siguiente. Con minutos fijados a mano en la parada de origen manda el
 * override (piso 1, sin el techo del cálculo); sin override, sin coordenadas 15, si no distancia
 * con rodeo y redondeo. Espeja el `gap()` de la calculadora del servidor.
 */
export function travelMinutes(from, to, mode) {
  const override = parseInt(from?.travelMinutesToNext, 10);
  if (Number.isFinite(override)) return Math.max(1, override);
  const distanceKm = roadDistanceKm(from, to);
  if (distanceKm === null) return DEFAULT_GAP_MINUTES;
  const speed = TRANSPORT_SPEEDS[mode] || TRANSPORT_SPEEDS[DEFAULT_MODE];
  const minutes =
    Math.round(((distanceKm / speed) * MINUTES_PER_HOUR) / GAP_ROUNDING_MINUTES) *
    GAP_ROUNDING_MINUTES;
  return Math.max(MIN_GAP_MINUTES, Math.min(MAX_GAP_MINUTES, minutes));
}

/**
 * El tramo que se muestra entre dos paradas: el modo que vale, los minutos con ese modo y si son
 * estimados o fijados a mano. Solo dentro del mismo día (`null` si no): de una jornada a la otra
 * nadie va directo de una parada a la siguiente.
 */
export function legBetween(stop, next, defaultMode) {
  if (!next || (stop.visitDate || null) !== (next.visitDate || null)) return null;
  const mode = LEG_MODE_LABELS[stop.transportModeToNext || defaultMode]
    ? stop.transportModeToNext || defaultMode
    : DEFAULT_MODE;
  return {
    mode,
    label: travelMinutes(stop, next, mode) + ' min ' + LEG_MODE_LABELS[mode],
    estimated: stop.travelMinutesToNext == null
  };
}

/** `YYYY-MM-DD` de la jornada `dayIndex` después de `planDate`; aritmética UTC, sin zona. */
const dateOf = (planDate, dayIndex) => {
  const [year, month, day] = planDate.split('-').map(Number);
  const moment = new Date(Date.UTC(year, month - 1, day + dayIndex));
  return moment.toISOString().slice(0, 10);
};

/** [REO] Jornada relativa de `isoDate` respecto de `planDate` (negativa si cae antes). */
const dayIndexOf = (planDate, isoDate) => {
  const [baseYear, baseMonth, baseDay] = planDate.split('-').map(Number);
  const [year, month, day] = isoDate.split('-').map(Number);
  const difference =
    Date.UTC(year, month - 1, day) - Date.UTC(baseYear, baseMonth - 1, baseDay);
  return Math.round(difference / MILLISECONDS_PER_DAY);
};

/**
 * Reparte las paradas en jornadas desde `startTime`, igual que el servidor.
 *
 * [REO] Una parada con `timePinned` y hora fijada ancla su inicio en esa hora (24-SCH D-6):
 * si trae `visitDate`, su jornada sale de la diferencia contra `planDate` (puede ser una que
 * la cadena ya pasó); las siguientes reencadenan desde el pin.
 *
 * @param {object} plan `{ planDate, startTime, dayEnd, mode, stops }`
 * @returns {Array<{date: string, dayIndex: number, startMinutes: number, endMinutes: number,
 *   minutes: number, legMinutes: number}>} un tramo por parada, en el orden recibido
 */
export function scheduleStops({ planDate, startTime, dayEnd, mode, stops } = {}) {
  const dayStart = minuteOfDay(startTime);
  if (!planDate || dayStart === null || !Array.isArray(stops) || stops.length === 0) return [];

  const windowEnd = minuteOfDay(dayEnd) ?? minuteOfDay(DEFAULT_DAY_END);
  const defaultMode = mode || DEFAULT_MODE;
  const schedule = [];
  let dayIndex = 0;
  let cursor = dayStart;

  stops.forEach((stop, index) => {
    const minutes = effectiveMinutes(stop);
    // [REO] El pin manda sobre la cadena (espejo de resolveStart de la calculadora): muestra
    // su hora fijada y su día, y las paradas siguientes salen de ahí. Sin pin, la parada rueda
    // una sola jornada cuando no entra en la ventana.
    const pinnedStart = stop.timePinned ? minuteOfDay(stop.visitTime) : null;
    let startMinutes;
    if (pinnedStart !== null) {
      if (stop.visitDate) dayIndex = dayIndexOf(planDate, stop.visitDate);
      startMinutes = pinnedStart;
    } else {
      // Una parada que no entra en la ventana rueda una sola vez; si su duración sola ya
      // excede la ventana, desborda en vez de iterar.
      if (cursor + minutes > windowEnd) {
        dayIndex += 1;
        cursor = dayStart;
      }
      startMinutes = cursor;
    }
    const hasNext = index + 1 < stops.length;
    const legMinutes = hasNext
      ? travelMinutes(stop, stops[index + 1], stop.transportModeToNext || defaultMode)
      : 0;
    schedule.push({
      date: dateOf(planDate, dayIndex),
      dayIndex,
      startMinutes,
      endMinutes: startMinutes + minutes,
      minutes,
      legMinutes
    });
    cursor = startMinutes + minutes + legMinutes;
  });

  return schedule;
}

/**
 * Las paradas cuyo horario no se puede cumplir en el orden del recorrido: la que empieza antes de
 * que termine una anterior y la que alguien fijó antes de la fecha del plan. No impide nada, solo
 * lo cuenta. Una parada calculada que sale de otra ya avisada no repite el aviso.
 *
 * @returns {Array<null|{after: number|null}>} por parada, `null` si está bien; si no, el índice de
 *   la anterior que todavía no terminó, o `after: null` si cae antes de la fecha del plan
 */
export function scheduleConflicts(stops, planDate) {
  let previousEnd = -Infinity;
  let latest = { end: -Infinity, index: null };
  // Sin fecha del plan los días igual tienen un orden entre sí.
  const firstDate = planDate || stops.find((stop) => stop.visitDate)?.visitDate;
  return stops.map((stop, index) => {
    const clock = minuteOfDay(stop.visitTime);
    if (clock === null) return null;
    const dayIndex = stop.visitDate ? dayIndexOf(firstDate, stop.visitDate) : 0;
    const start = dayIndex * MINUTES_PER_DAY + clock;
    const end = start + effectiveMinutes(stop);
    const after = latest.index;
    const overlaps = start < latest.end && (stop.timePinned || start < previousEnd);
    previousEnd = end;
    if (end > latest.end) latest = { end, index };
    if (overlaps) return { after };
    return planDate && stop.timePinned && dayIndex < 0 ? { after: null } : null;
  });
}

/**
 * Lo mismo, para quien solo lee el plan, sin decir qué corregir y vacío en las demás. No dice "se
 * superpone" porque puede no hacerlo: la parada entera puede ser anterior.
 */
export function overlapNotes(stops, planDate) {
  return scheduleConflicts(stops, planDate).map((conflict) =>
    conflict && conflict.after !== null
      ? 'Empieza antes de que termine la parada ' + (conflict.after + 1)
      : ''
  );
}

/** `HH:mm` de unos minutos del día; da la vuelta como un reloj si se pasa de las 24:00. */
export function formatClock(minutesOfDay) {
  const total = ((Math.round(minutesOfDay) % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY;
  const hours = Math.floor(total / MINUTES_PER_HOUR);
  const minutes = total % MINUTES_PER_HOUR;
  return String(hours).padStart(2, '0') + ':' + String(minutes).padStart(2, '0');
}

/** Duración legible, escrita como la del servidor: `45 min`, `2 h`, `1 h 30 min`. */
export function formatDuration(minutes) {
  const total = Math.max(0, Math.round(minutes || 0));
  const hours = Math.floor(total / MINUTES_PER_HOUR);
  const rest = total % MINUTES_PER_HOUR;
  if (hours === 0) return rest + ' min';
  return rest === 0 ? hours + ' h' : hours + ' h ' + rest + ' min';
}

/** Kilómetros con un decimal y coma, `12,4 km`. */
export const formatKm = (km) => km.toFixed(1).replace('.', ',') + ' km';

/**
 * Resumen del recorrido en una línea, `5 paradas · 6 h 20 min · 12,4 km`. Espeja
 * `PlanItinerarySummary.headline()`: el detalle lo recalcula en vivo y tiene que decir lo mismo
 * que la vista compartida, que lo recibe del servidor. Sin ningún tramo medible no hay kilómetros.
 */
export function itineraryHeadline(stops, defaultMode) {
  let minutes = 0;
  let distanceKm = null;
  stops.forEach((stop, index) => {
    minutes += effectiveMinutes(stop);
    const next = stops[index + 1];
    if (!next) return;
    minutes += travelMinutes(stop, next, stop.transportModeToNext || defaultMode);
    const legKm = roadDistanceKm(stop, next);
    if (legKm !== null) distanceKm = (distanceKm ?? 0) + legKm;
  });
  return [
    stops.length + (stops.length === 1 ? ' parada' : ' paradas'),
    formatDuration(minutes),
    ...(distanceKm === null ? [] : [formatKm(distanceKm)])
  ].join(' · ');
}
