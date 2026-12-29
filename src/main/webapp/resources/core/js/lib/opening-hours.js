/**
 * Horarios de OpenStreetMap (tag `opening_hours`) en castellano, solo para mostrar: lo guardado no
 * cambia. "Mo-Th,Su 06:00-02:00" se lee "Lun a jue y dom 06:00 a 02:00".
 *
 * Entiende días, feriados (PH), franjas, "24/7" y "off". La especificación tiene mucho más (meses,
 * semanas, amanecer, comentarios): si una sola parte no se entiende, se devuelve el texto original
 * entero, porque media traducción diría un horario equivocado.
 */

import { locale } from './language.js';
import t from '../texts/maps.js';

/* Códigos de dos letras de OpenStreetMap (lunes a domingo) y feriados. */
const DAYS = 'MoTuWeThFrSaSu'.match(/../g);
const HOLIDAYS = 'PH';
const LIST_FORMAT = new Intl.ListFormat(locale, { style: 'long', type: 'conjunction' });

const DAY = `(?:${DAYS.join('|')}|${HOLIDAYS})`;
const DAY_LIST = new RegExp('^' + DAY + '(?:-' + DAY + ')?(?:,' + DAY + '(?:-' + DAY + ')?)*$');
/* Una coma separa días o franjas; después de una hora y antes de un día, separa reglas. */
const RULE_COMMA = new RegExp('(\\d|off|closed),(?=' + DAY + '\\b)', 'g');
const TIME_RANGE = /^(\d{1,2}):([0-5]\d)(?:-(\d{1,2}):([0-5]\d)|\+)$/;

const listOf = (parts) => LIST_FORMAT.format(parts);

const dayRange = (text) => {
  const [from, to] = text.split('-').map((day) => DAYS.indexOf(day));
  if (text === HOLIDAYS) return [t.holidays];
  if (from < 0 || to < 0 || from === to) return null;
  if (to === undefined) return [t.days[from]];
  const length = ((to - from + DAYS.length) % DAYS.length) + 1;
  if (length === DAYS.length) return [t.everyDay];
  /* Dos días seguidos se listan separados para que "vie, sáb y lun" no repita la conjunción. */
  if (length === 2) return [t.days[from], t.days[to]];
  return [t.range(t.days[from], t.days[to])];
};

const daysOf = (text) => {
  if (!DAY_LIST.test(text)) return null;
  const ranges = text.split(',').map(dayRange);
  if (ranges.includes(null)) return null;
  return listOf(ranges.flat());
};

/* La madrugada del día siguiente también se escribe 26:00. */
const clock = (hours, minutes) =>
  String(hours > 24 || (hours === 24 && minutes !== '00') ? hours - 24 : hours).padStart(2, '0') +
  ':' + minutes;

const timeRange = (text) => {
  const match = TIME_RANGE.exec(text);
  if (!match) return null;
  const [from, to] = [Number(match[1]), Number(match[3])];
  if (from > 23 || to > 48) return null;
  if (match[3] === undefined) return t.fromTime(clock(from, match[2]));
  if (from === 0 && match[2] === '00' && to === 24 && match[4] === '00') return t.allDay;
  return t.range(clock(from, match[2]), clock(to, match[4]));
};

const hoursOf = (text) => {
  if (text === 'off' || text === 'closed') return t.closed;
  if (text === '24/7') return t.open24Hours;
  const ranges = text.split(',').map(timeRange);
  return ranges.includes(null) ? null : listOf(ranges);
};

const ruleOf = (rule) => {
  const [first, ...rest] = rule.split(' ');
  if (!rest.length) return hoursOf(first);
  if (rest.length > 1 || rest[0] === '24/7') return null;
  const [days, hours] = [daysOf(first), hoursOf(rest[0])];
  return days && hours ? days + ' ' + hours : null;
};

/** El horario en castellano, o el mismo texto que llegó si tiene algo que no se entiende. */
export const readableHours = (raw) => {
  if (!raw) return raw;
  const rules = raw
    .trim()
    .replace(/\s*([,;-])\s*/g, '$1')
    .replace(/\s+/g, ' ')
    .replace(RULE_COMMA, '$1;')
    .split(';')
    .filter(Boolean)
    .map(ruleOf);
  if (!rules.length || rules.includes(null)) return raw;
  const text = rules.join('; ');
  return text[0].toUpperCase() + text.slice(1);
};
