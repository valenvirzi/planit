import { locale, texts } from '../lib/language.js';

const SHORT_DATE = new Intl.DateTimeFormat(locale, {
  month: 'short',
  day: 'numeric',
  timeZone: 'UTC'
});

/* Hoja imprimible del itinerario cuando el detalle la vuelve a escribir en pantalla. */
export default texts({
  noSchedule: { es: 'Horario por definir', en: 'Time not set' },
  day: {
    es: (number, date) =>
      'Día ' + number + (date ? ' · ' + date.slice(8, 10) + '/' + date.slice(5, 7) : ''),
    en: (number, date) =>
      'Day ' + number + (date ? ' · ' + SHORT_DATE.format(new Date(date + 'T00:00:00Z')) : '')
  },
  empty: {
    es: 'Este plan todavía no tiene lugares.',
    en: 'This plan doesn’t have any places yet.'
  }
});
