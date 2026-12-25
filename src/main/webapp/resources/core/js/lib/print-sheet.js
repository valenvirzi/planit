/**
 * [PRINT] El recorrido de la hoja imprimible, con lo que muestra la pantalla: el servidor arma la
 * hoja al cargar la página (`PrintSheet.java`, components/print-sheet.html) y cada cambio guardado
 * sin recargar la vuelve a escribir acá, con el mismo markup y las mismas reglas.
 */
import { categoryLabel } from './category-labels.js';
import { el } from './dom.js';
import { effectiveMinutes, formatClock, formatDuration, travelMinutes } from './plan-schedule.js';

const MODE_LABELS = { WALK: 'a pie', BIKE: 'en bici', BUS: 'en colectivo', CAR: 'en auto' };

const scheduleLabel = (visitTime, minutes) => {
  if (!visitTime) return 'Horario por definir';
  const [hour, minute] = visitTime.split(':').map(Number);
  const start = hour * 60 + minute;
  return formatClock(start) + ' – ' + formatClock(start + minutes);
};

/** Tramo hacia la parada siguiente, solo dentro del mismo día. */
const legNode = (stop, next, defaultMode) => {
  if (!next || (stop.visitDate || null) !== (next.visitDate || null)) return null;
  const mode = stop.transportModeToNext || defaultMode;
  return el('p', {
    class: 'print-stop-leg',
    text: '→ ' + travelMinutes(stop, next, mode) + ' min ' + (MODE_LABELS[mode] || MODE_LABELS.WALK)
  });
};

const stopNode = (stop, number, next, defaultMode) => {
  const minutes = effectiveMinutes(stop);
  const { name, category, address } = stop.place;
  return el('li', { class: 'print-stop' }, [
    el('span', { class: 'print-stop-number', text: number }),
    el('div', { class: 'print-stop-body' }, [
      el('p', { class: 'print-stop-title' }, [
        el('span', { class: 'print-stop-name', text: name }),
        ' ',
        el('span', { class: 'print-stop-category', text: categoryLabel(category) })
      ]),
      el('p', { class: 'print-stop-schedule' }, [
        el('span', { text: scheduleLabel(stop.visitTime, minutes) }),
        ' ',
        el('span', { text: ' · ' + formatDuration(minutes) })
      ]),
      address ? el('p', { class: 'print-stop-address', text: address }) : null
    ]),
    legNode(stop, next, defaultMode)
  ]);
};

const dayNode = (number, date, stops) =>
  el('section', { class: 'print-day' }, [
    el('p', {
      class: 'print-day-heading',
      text: 'Día ' + number + (date ? ' · ' + date.slice(8, 10) + '/' + date.slice(5, 7) : '')
    }),
    el('ol', { class: 'print-stops' }, stops)
  ]);

/**
 * Reescribe los días de la hoja. Las paradas llegan en el orden del itinerario y con la forma que
 * usa `plan-schedule.js`: el lugar en `place` y el horario arriba.
 */
export function renderPrintSheet(stops, defaultMode) {
  const sheet = document.querySelector('[data-print-sheet]');
  if (!sheet) return;
  const days = [];
  stops.forEach((stop, index) => {
    const date = stop.visitDate || null;
    if (!days.length || days.at(-1).date !== date) days.push({ date, stops: [] });
    days.at(-1).stops.push(stopNode(stop, index + 1, stops[index + 1], defaultMode));
  });
  sheet.querySelectorAll('.print-day, .print-sheet-empty').forEach((node) => node.remove());
  sheet.querySelector('.print-sheet-footer').before(
    ...(days.length
      ? days.map((day, index) => dayNode(index + 1, day.date, day.stops))
      : [el('p', { class: 'print-sheet-empty', text: 'Este plan todavía no tiene lugares.' })])
  );
}
