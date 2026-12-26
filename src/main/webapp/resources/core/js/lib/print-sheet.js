/**
 * [PRINT] El recorrido de la hoja imprimible, con lo que muestra la pantalla: el servidor arma la
 * hoja al cargar la página (`PrintSheet.java`, components/print-sheet.html) y cada cambio guardado
 * sin recargar la vuelve a escribir acá, con el mismo markup y las mismas reglas.
 */
import { categoryLabel } from './category-labels.js';
import { el } from './dom.js';
import {
  effectiveMinutes,
  formatClock,
  formatDuration,
  legBetween,
  overlapNotes
} from './plan-schedule.js';

const scheduleLabel = (visitTime, minutes) => {
  if (!visitTime) return 'Horario por definir';
  const [hour, minute] = visitTime.split(':').map(Number);
  const start = hour * 60 + minute;
  return formatClock(start) + ' – ' + formatClock(start + minutes);
};

/** Tramo hacia la parada siguiente, solo dentro del mismo día. */
const legNode = (stop, next, defaultMode) => {
  const leg = legBetween(stop, next, defaultMode);
  return leg && el('p', { class: 'print-stop-leg', text: '→ ' + leg.label });
};

/** La nota que muestra la fila del recorrido: la de un plan sorpresa viejo no la escribió nadie. */
const noteText = (stop) => {
  const note = (stop.description || '').trim();
  return note.startsWith('Costo estimado') ? '' : note;
};

const stopNode = (stop, number, next, defaultMode) => {
  const minutes = effectiveMinutes(stop);
  const { name, category, address } = stop.place;
  const note = noteText(stop);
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
      address ? el('p', { class: 'print-stop-address', text: address }) : null,
      note ? el('p', { class: 'print-stop-note', text: note }) : null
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
 * Escribe al lado del horario qué paradas empiezan antes de que termine otra, en la hoja que ya está
 * en la página: el servidor no conoce esa regla, que vive una sola vez en `plan-schedule.js`.
 */
export function markPrintOverlaps(stops, planDate) {
  const nodes = document.querySelectorAll('[data-print-sheet] .print-stop-schedule');
  overlapNotes(stops, planDate).forEach((note, index) => {
    if (note) nodes[index]?.append(el('span', { text: ' · ' + note }));
  });
}

/**
 * Reescribe los días de la hoja del detalle. Las paradas llegan en el orden del itinerario y con la
 * forma que usa `plan-schedule.js`: el lugar en `place`, y el horario y la nota (`description`) arriba.
 */
export function renderPrintSheet(stops, defaultMode, planDate) {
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
  markPrintOverlaps(stops, planDate);
}
