import { locale, texts } from '../lib/language.js';

/* Textos de Explorar lugares que llevan datos o que arma el script. */

const list = (parts) => new Intl.ListFormat(locale).format(parts.map(String));

const paradas = (count) => (count === 1 ? '1 parada' : `${count} paradas`);
const stops = (count) => (count === 1 ? '1 stop' : `${count} stops`);
const enParadas = (numbers) =>
  `${numbers.length === 1 ? 'la parada' : 'las paradas'} ${list(numbers)}`;
const asStops = (numbers) => `${numbers.length === 1 ? 'stop' : 'stops'} ${list(numbers)}`;

/* El motivo llega del servidor, a veces con punto final y a veces sin él. */
const sentence = (text) => (/[.!?…]$/.test(text) ? text : `${text}.`);

export default texts({
  loadingPlaces: { es: 'Cargando lugares…', en: 'Loading places…' },
  placesFailed: {
    es: 'No se pudieron cargar los lugares. Recargá la página.',
    en: 'Couldn’t load the places. Reload the page.'
  },
  noPlaces: {
    es: 'Todavía no hay lugares en esta ciudad.',
    en: 'There are no places in this city yet.'
  },
  noMatches: { es: 'Ningún lugar coincide con los filtros.', en: 'No places match the filters.' },
  places: {
    es: (count) => (count === 1 ? '1 lugar' : `${count} lugares`),
    en: (count) => (count === 1 ? '1 place' : `${count} places`)
  },
  placeNotFound: {
    es: 'No encontramos ese lugar. Puede que ya no esté en PlanIt.',
    en: 'We couldn’t find that place. It may no longer be on PlanIt.'
  },
  planCity: {
    es: (city) => `El plan es en ${city}.`,
    en: (city) => `The plan is in ${city}.`
  },
  draftInOtherCity: {
    es: (city) => `Este plan sigue siendo en ${city}, donde elegiste sus paradas.`,
    en: (city) => `This plan is still in ${city}, where you chose its stops.`
  },
  /* Los que van en un botón o un link de Vue: como hijo directo, sin un elemento de más. */
  viewDetail: { es: 'Ver detalle', en: 'View details' },
  next: { es: 'Siguiente', en: 'Next' },
  discard: { es: 'Descartar', en: 'Discard' },
  openPlan: { es: 'Abrir el plan', en: 'Open the plan' },
  /* El nombre de una licencia no se traduce; que no haga falta ninguna, sí. */
  license: {
    es: (name) => (name === 'Public domain' ? 'dominio público' : name),
    en: (name) => (name === 'Public domain' ? 'public domain' : name)
  },
  viewPage: { es: 'Ver ficha', en: 'View place page' },
  viewDetailOf: {
    es: (name) => `Ver detalle de ${name}`,
    en: (name) => `View details of ${name}`
  },
  detailOf: {
    es: (name) => `Detalle de ${name}`,
    en: (name) => `Details of ${name}`
  },

  addToPlan: { es: 'Agregar al plan', en: 'Add to plan' },
  addAgain: { es: 'Agregar otra vez', en: 'Add again' },
  adding: { es: 'Agregando…', en: 'Adding…' },
  addedTo: {
    es: (plan) => `Agregado a ${plan}.`,
    en: (plan) => `Added to ${plan}.`
  },
  alreadyHasPlace: {
    es: (plan) => `${plan} (ya contiene el lugar)`,
    en: (plan) => `${plan} (already has this place)`
  },
  addToPlanLabel: {
    es: (name) => `Agregar ${name} al plan`,
    en: (name) => `Add ${name} to the plan`
  },
  addAgainLabel: {
    es: (name, numbers) => `Agregar ${name} otra vez: ya está en ${enParadas(numbers)}`,
    en: (name, numbers) => `Add ${name} again: it’s already in the plan as ${asStops(numbers)}`
  },
  alreadyInDraft: {
    es: (numbers) => `Ya está en ${enParadas(numbers)} del plan que estás creando.`,
    en: (numbers) => `It’s already in the plan you’re creating as ${asStops(numbers)}.`
  },
  repeatSummary: {
    es: (name, numbers, next) =>
      `${name} ya está en ${enParadas(numbers)}. Si lo agregás de nuevo, va a ser también la parada ${next}.`,
    en: (name, numbers, next) =>
      `${name} is already in the plan as ${asStops(numbers)}. If you add it again, it’ll also be stop ${next}.`
  },
  stopAdded: {
    es: (name, number) => `${name} se agregó al plan: es la parada ${number}.`,
    en: (name, number) => `${name} was added to the plan as stop ${number}.`
  },

  noDate: { es: 'Sin fecha', en: 'No date set' },
  sharePlanOf: {
    es: (name) => `Compartir ${name}`,
    en: (name) => `Share ${name}`
  },
  savePlanOf: {
    es: (name) => `Guardar ${name}`,
    en: (name) => `Save ${name}`
  },
  average: {
    es: (value) => value.toFixed(1).replace('.', ','),
    en: (value) => value.toFixed(1)
  },
  ratings: {
    es: (count) => (count === 1 ? '1 calificación' : `${count} calificaciones`),
    en: (count) => (count === 1 ? '1 rating' : `${count} ratings`)
  },
  ratingLabel: {
    es: (average, count) =>
      `Puntuación ${average.toFixed(1).replace('.', ',')} de 5, con ${count} ${count === 1 ? 'calificación' : 'calificaciones'}`,
    en: (average, count) =>
      `Rated ${average.toFixed(1)} out of 5, with ${count} ${count === 1 ? 'rating' : 'ratings'}`
  },

  createPlan: { es: 'Crear plan', en: 'Create plan' },
  creating: { es: 'Creando…', en: 'Creating…' },
  retry: { es: 'Probar de nuevo', en: 'Try again' },
  step: {
    es: (step) => `Paso ${step} de 3: ${['Datos del plan', 'Lugares', 'Privacidad y permisos'][step - 1]}`,
    en: (step) => `Step ${step} of 3: ${['Plan details', 'Places', 'Privacy and permissions'][step - 1]}`
  },
  stops: { es: paradas, en: stops },
  /* Para el lector de pantalla, al lado del número que ya se ve en la pestaña. */
  stopWord: {
    es: (count) => (count === 1 ? 'parada' : 'paradas'),
    en: (count) => (count === 1 ? 'stop' : 'stops')
  },
  backToPlan: {
    es: (count) => (count ? `Volver al plan (${paradas(count)})` : 'Volver al plan'),
    en: (count) => (count ? `Back to plan (${stops(count)})` : 'Back to plan')
  },
  /* En inglés el mes va con nombre: 03/04 se lee distinto según el país. */
  dayLabel: {
    es: (number, isoDate) => `Día ${number} · ${isoDate.slice(8, 10)}/${isoDate.slice(5, 7)}`,
    en: (number, isoDate) => {
      const date = new Intl.DateTimeFormat(locale, { month: 'short', day: 'numeric', timeZone: 'UTC' });
      return `Day ${number} · ${date.format(new Date(isoDate))}`;
    }
  },
  days: {
    es: (count) => (count === 1 ? '1 día' : `${count} días`),
    en: (count) => (count === 1 ? '1 day' : `${count} days`)
  },
  timeAtPlaces: {
    es: (duration) => `${duration} en lugares`,
    en: (duration) => `${duration} at places`
  },
  noSchedule: { es: 'Horario por definir', en: 'Time not set' },
  arrival: {
    es: (time) => `Llegada ${time}`,
    en: (time) => `Arrival ${time}`
  },
  stay: {
    es: (duration) => `Permanencia ${duration}`,
    en: (duration) => `Stay ${duration}`
  },
  travel: {
    es: (minutes) => `Traslado ${minutes} min`,
    en: (minutes) => `Travel ${minutes} min`
  },
  removeStop: {
    es: (name) => `Quitar ${name}`,
    en: (name) => `Remove ${name}`
  },
  moveUp: {
    es: (name) => `Subir ${name}`,
    en: (name) => `Move ${name} up`
  },
  moveDown: {
    es: (name) => `Bajar ${name}`,
    en: (name) => `Move ${name} down`
  },
  noteOf: {
    es: (name) => `Nota de ${name}`,
    en: (name) => `Note for ${name}`
  },
  legModeFrom: {
    es: (name) => `Cómo van de ${name} a la próxima parada`,
    en: (name) => `How you get to the next stop from ${name}`
  },
  travelMinutesFrom: {
    es: (name) => `Traslado a la siguiente (min) desde ${name}`,
    en: (name) => `Travel to the next stop (min) from ${name}`
  },

  /* El lugar de un borrador rechazado, hasta que llega el catálogo con su nombre. */
  unnamedPlace: { es: 'Lugar', en: 'Place' },
  draftRecovered: {
    es: 'Recuperamos el plan que estabas armando.',
    en: 'We restored the plan you were putting together.'
  },
  pastDate: {
    es: 'La fecha que habías elegido ya pasó: elegí otra.',
    en: 'The date you chose has passed: choose another one.'
  },
  removedPlaces: {
    es: (names) =>
      `Sacamos ${list(names)}: ya no ${names.length === 1 ? 'está disponible' : 'están disponibles'}.`,
    en: (names) =>
      `We removed ${list(names)}: ${names.length === 1 ? 'it’s' : 'they’re'} no longer available.`
  },
  discardSummary: {
    es: (changedData, count, withNotes) => {
      const losses = [];
      if (changedData) losses.push('los datos que cargaste');
      if (count) losses.push(paradas(count));
      if (withNotes) losses.push(count === 1 ? 'su nota' : 'sus notas');
      return `Vas a perder ${list(losses)}.`;
    },
    en: (changedData, count, withNotes) => {
      const losses = [];
      if (changedData) losses.push('what you entered');
      if (count) losses.push(stops(count));
      if (withNotes) losses.push(count === 1 ? 'its note' : 'their notes');
      return `You’ll lose ${list(losses)}.`;
    }
  },

  draftRejected: {
    es: (reason) => `No se creó el plan. ${sentence(reason)} Lo que cargaste sigue acá.`,
    en: (reason) => `The plan wasn’t created. ${sentence(reason)} What you entered is still here.`
  },
  expiredDraftKept: {
    es: (signIn) => `No se creó el plan: tu sesión venció. ${signIn} y seguí: lo que cargaste te espera.`,
    en: (signIn) =>
      `The plan wasn’t created: your session expired. ${signIn} and keep going: what you entered is waiting.`
  },
  expiredDraftLost: {
    es: (signIn) => `No se creó el plan: tu sesión venció. ${signIn}.`,
    en: (signIn) => `The plan wasn’t created: your session expired. ${signIn}.`
  },
  createOffline: {
    es: 'No pudimos crear el plan: no hay conexión. Lo que cargaste sigue acá.',
    en: 'We couldn’t create the plan: you’re offline. What you entered is still here.'
  },
  createTimeout: {
    es: 'No pudimos crear el plan: la respuesta no llega. Lo que cargaste sigue acá.',
    en: 'We couldn’t create the plan: the response didn’t arrive. What you entered is still here.'
  },
  createFailed: {
    es: 'No pudimos crear el plan. Lo que cargaste sigue acá.',
    en: 'We couldn’t create the plan. What you entered is still here.'
  },
  alreadyCreated: {
    es: 'El plan ya se había creado en el intento anterior, sin lo que cambiaste después.',
    en: 'The plan was already created on your previous try, without what you changed afterward.'
  }
});
