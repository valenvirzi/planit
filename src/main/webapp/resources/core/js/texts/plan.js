import { locale, texts } from '../lib/language.js';

const LONG_DATE = new Intl.DateTimeFormat(locale, {
  month: 'short',
  day: 'numeric',
  year: 'numeric',
  timeZone: 'UTC'
});

/* Textos del detalle del plan y del cálculo del recorrido, que también usan la vista pública, la hoja
   para imprimir y Explorar lugares. Los tramos dicen lo mismo que `print.leg.*`. */
export default texts({
  transportModes: {
    es: { WALK: 'A pie', BIKE: 'Bicicleta', BUS: 'Colectivo', CAR: 'Auto' },
    en: { WALK: 'Walk', BIKE: 'Bike', BUS: 'Bus', CAR: 'Car' }
  },
  legModes: {
    es: { WALK: 'a pie', BIKE: 'en bici', BUS: 'en colectivo', CAR: 'en auto' },
    en: { WALK: 'on foot', BIKE: 'by bike', BUS: 'by bus', CAR: 'by car' }
  },
  legLabels: {
    es: {
      WALK: (minutes) => `${minutes} min a pie`,
      BIKE: (minutes) => `${minutes} min en bici`,
      BUS: (minutes) => `${minutes} min en colectivo`,
      CAR: (minutes) => `${minutes} min en auto`
    },
    en: {
      WALK: (minutes) => `${minutes} min on foot`,
      BIKE: (minutes) => `${minutes} min by bike`,
      BUS: (minutes) => `${minutes} min by bus`,
      CAR: (minutes) => `${minutes} min by car`
    }
  },
  aboutLeg: { es: (leg) => `Unos ${leg}`, en: (leg) => `About ${leg}` },
  toNextStop: { es: 'Hasta la próxima parada:', en: 'To the next stop:' },
  date: {
    es: (isoDate) => isoDate.split('-').reverse().join('/'),
    en: (isoDate) => LONG_DATE.format(new Date(isoDate + 'T00:00:00Z'))
  },
  km: {
    es: (km) => km.toFixed(1).replace('.', ',') + ' km',
    en: (km) =>
      km.toLocaleString(locale, { minimumFractionDigits: 1, maximumFractionDigits: 1 }) + ' km'
  },
  stops: {
    es: (count) => (count === 1 ? '1 parada' : `${count} paradas`),
    en: (count) => (count === 1 ? '1 stop' : `${count} stops`)
  },
  startsBeforeStopEnds: {
    es: (number) => `Empieza antes de que termine la parada ${number}`,
    en: (number) => `Starts before stop ${number} ends`
  },

  unnamed: { es: 'Sin nombre', en: 'Unnamed' },
  place: { es: 'Lugar', en: 'Place' },
  public: { es: 'Público', en: 'Public' },
  free: { es: 'Gratis', en: 'Free' },

  save: { es: 'Guardar', en: 'Save' },
  saving: { es: 'Guardando…', en: 'Saving…' },
  saved: { es: 'Guardado', en: 'Saved' },
  changeNotSaved: { es: 'Falta guardar un cambio', en: 'A change still needs saving' },
  retry: { es: 'Reintentar', en: 'Try again' },
  fix: { es: 'Corregir', en: 'Fix' },
  tryAgain: { es: 'Probá de nuevo.', en: 'Try again.' },
  signIn: { es: 'Iniciar sesión', en: 'Sign in' },
  renameFailed: { es: 'No se pudo cambiar el nombre.', en: 'Couldn’t change the name.' },

  planAlreadyPublic: { es: 'El plan ya es público', en: 'The plan is already public' },
  planIsPrivate: { es: 'Este plan es privado', en: 'This plan is private' },
  makePublic: { es: 'Hacer público', en: 'Make public' },
  shareButton: {
    es: (opensShareSheet, isPublic) => {
      if (opensShareSheet) return isPublic ? 'Compartir el link' : 'Compartir igual';
      return isPublic ? 'Copiar el link' : 'Copiar igual';
    },
    en: (opensShareSheet, isPublic) => {
      if (opensShareSheet) return isPublic ? 'Share the link' : 'Share anyway';
      return isPublic ? 'Copy the link' : 'Copy anyway';
    }
  },

  unsavedOnClose: {
    es: 'Tenés cambios sin guardar en esta pestaña. Si cerrás, se pierden.',
    en: 'You have unsaved changes on this tab. If you close the settings, they’ll be lost.'
  },
  unsavedOnSwitch: {
    es: 'Tenés cambios sin guardar en esta pestaña. Si pasás a otra, se pierden.',
    en: 'You have unsaved changes on this tab. If you switch tabs, they’ll be lost.'
  },
  discardAndClose: { es: 'Descartar y cerrar', en: 'Discard and close' },
  discardAndSwitch: { es: 'Descartar y cambiar', en: 'Discard and switch' },
  replaceStopsTitle: { es: '¿Cambiar las paradas?', en: 'Replace the stops?' },

  loadingPlaces: { es: 'Cargando lugares…', en: 'Loading places…' },
  catalogFailed: {
    es: 'No se pudo cargar el listado de lugares.',
    en: 'Couldn’t load the list of places.'
  },
  allPlacesAdded: {
    es: 'No queda ningún lugar para agregar: ya están todos en el plan.',
    en: 'There are no places left to add: they’re all in the plan.'
  },
  noPlaceMatches: {
    es: (query) => `Ningún lugar coincide con «${query}».`,
    en: (query) => `No places match “${query}”.`
  },
  placeMatches: {
    es: (count) => (count === 1 ? '1 lugar.' : `${count} lugares.`),
    en: (count) => (count === 1 ? '1 place.' : `${count} places.`)
  },
  placeMatchesWithDistance: {
    es: (count) => `${count} lugares, con la distancia desde la última parada.`,
    en: (count) => `${count} places, with the distance from the last stop.`
  },
  underHundredMeters: { es: 'menos de 0,1 km', en: 'less than 0.1 km' },
  away: { es: (distance) => ` · a ${distance}`, en: (distance) => ` · ${distance} away` },
  morePlaces: {
    es: (count) => `Hay ${count} más. Escribí para encontrarlos.`,
    en: (count) => `${count} more. Type to find them.`
  },
  addToPlan: { es: 'Agregar al plan', en: 'Add to plan' },
  placeAdded: { es: (name) => `Se agregó «${name}».`, en: (name) => `Added “${name}”.` },
  overBudget: {
    es: (amount, maximum) =>
      `El itinerario queda $${amount} sobre tu presupuesto de $${maximum}.`,
    en: (amount, maximum) => `The itinerary is $${amount} over your budget of $${maximum}.`
  },
  addFailed: { es: 'No se pudo agregar el lugar.', en: 'Couldn’t add the place.' },
  popupStop: {
    es: (number, category) => `Parada ${number} · ${category}`,
    en: (number, category) => `Stop ${number} · ${category}`
  },

  dragToReorder: {
    es: (name) => `Arrastrar para reordenar ${name}`,
    en: (name) => `Drag to reorder ${name}`
  },
  changeTimeOf: {
    es: (time, name) => `${time}, cambiar la hora de ${name}`,
    en: (time, name) => `${time}, change the time of ${name}`
  },
  pinned: { es: 'Fijado', en: 'Fixed' },
  pinnedTitle: { es: 'Horario fijado a mano', en: 'Time set by hand' },
  directionsTo: {
    es: (name) => `Cómo llegar a ${name}`,
    en: (name) => `Get directions to ${name}`
  },
  moreAbout: { es: (name) => `Ver más de ${name}`, en: (name) => `Show more about ${name}` },
  removeFromItinerary: {
    es: (name) => `Quitar ${name} del recorrido`,
    en: (name) => `Remove ${name} from the itinerary`
  },
  removeFromItineraryTitle: { es: 'Quitar del recorrido', en: 'Remove from itinerary' },
  removed: { es: (name) => `Quitaste ${name}.`, en: (name) => `Removed ${name}.` },
  restoreFailed: {
    es: (name, detail) => `No se pudo volver a poner ${name}. ${detail}`,
    en: (name, detail) => `Couldn’t put ${name} back. ${detail}`
  },
  alreadyInItinerary: {
    es: (name) => `${name} ya está en el recorrido.`,
    en: (name) => `${name} is already in the itinerary.`
  },

  dragPosition: {
    es: (name, position, total) => `Parada ${name}, posición ${position} de ${total}.`,
    en: (name, position, total) => `Stop ${name}, position ${position} of ${total}.`
  },
  dragHint: {
    es: 'Usá las flechas para moverla y Enter para soltar.',
    en: 'Use the arrow keys to move it and Enter to drop it.'
  },
  dragCancelled: { es: 'Reorden cancelado.', en: 'Reorder canceled.' },
  dropped: {
    es: (position) => `Parada soltada en la posición ${position}.`,
    en: (position) => `Stop dropped at position ${position}.`
  },

  beforePlanDate: {
    es: (date) => `Cae antes de la fecha del plan, el ${date}.`,
    en: (date) => `It’s before the plan date, ${date}.`
  },
  overlapsStop: {
    es: (number, name) => `Empieza antes de que termine la parada ${number}, ${name}.`,
    en: (number, name) => `It starts before stop ${number}, ${name}, ends.`
  },
  stopStartsBeforeThisEnds: {
    es: (number, name) => `La parada ${number}, ${name}, empieza antes de que termine esta.`,
    en: (number, name) => `Stop ${number}, ${name}, starts before this one ends.`
  },
  stopWarning: {
    es: (number, name, warning) => `Parada ${number}, ${name}: ${warning}`,
    en: (number, name, warning) => `Stop ${number}, ${name}: ${warning}`
  },

  noAddress: { es: 'Sin dirección', en: 'No address' },
  noDescription: { es: 'Sin descripción', en: 'No description' },
  noNote: { es: 'Sin nota', en: 'No note' },
  noTime: { es: 'Sin horario', en: 'No time' },
  noDuration: { es: 'Sin duración', en: 'No duration' },
  noDay: { es: 'Sin día', en: 'No day' },
  planDefaultMode: {
    es: (mode) => `Según el plan (${mode})`,
    en: (mode) => `Same as plan (${mode})`
  },

  notSaved: {
    es: {
      visitDate: 'No se guardó el día.',
      visitTime: 'No se guardó la hora.',
      durationMinutes: 'No se guardó la duración.',
      transportModeToNext: 'No se guardó cómo van a la próxima parada.',
      travelMinutesToNext: 'No se guardó el traslado.',
      description: 'No se guardó la nota.',
      schedule: 'No se quitó el horario fijo.',
      order: 'No se guardó el nuevo orden.',
      remove: 'No se quitó la parada.'
    },
    en: {
      visitDate: 'The day wasn’t saved.',
      visitTime: 'The time wasn’t saved.',
      durationMinutes: 'The duration wasn’t saved.',
      transportModeToNext: 'How you get to the next stop wasn’t saved.',
      travelMinutesToNext: 'The travel time wasn’t saved.',
      description: 'The note wasn’t saved.',
      schedule: 'The fixed time wasn’t removed.',
      order: 'The new order wasn’t saved.',
      remove: 'The stop wasn’t removed.'
    }
  },
  badDuration: {
    es: 'No se guardó la duración: cargá minutos enteros, de 5 a 1440 (24 horas).',
    en: 'The duration wasn’t saved: enter whole minutes, from 5 to 1440 (24 hours).'
  },
  restored: {
    es: (notSaved) => `${notSaved} Recuperamos lo que habías escrito.`,
    en: (notSaved) => `${notSaved} We restored what you typed.`
  },
  lostNoteOfGoneStop: {
    es: (name, note) => `${name} ya no está y la nota que escribiste no se guardó: «${note}».`,
    en: (name, note) => `${name} is gone, so your note wasn’t saved: “${note}”.`
  },
  lostNoteWithoutAccess: {
    es: (note) =>
      `Ya no podés editar este plan y la nota que escribiste no se guardó: «${note}».`,
    en: (note) => `You can’t edit this plan anymore, so your note wasn’t saved: “${note}”.`
  },
  fixedTimeRemoved: { es: 'Quitaste el horario fijo.', en: 'Fixed time removed.' },
  fixedTimeRemovedNow: {
    es: (date, time) => `Quitaste el horario fijo. Ahora va el ${date}, ${time}.`,
    en: (date, time) => `Fixed time removed. It’s now ${date}, ${time}.`
  },

  scheduleNotRefreshed: {
    es: 'El cambio se guardó, pero no se pudo actualizar el horario. Recargá la página.',
    en: 'Your change was saved, but the schedule couldn’t be updated. Reload the page.'
  },
  reloadFailed: {
    es: 'El recorrido cambió mientras tanto y no pudimos cargar la versión nueva. Recargá la página.',
    en: 'The itinerary changed in the meantime and we couldn’t load the new version. Reload the page.'
  },
  itineraryChanged: {
    es: 'El recorrido cambió mientras tanto. Ya cargamos la versión nueva.',
    en: 'The itinerary changed in the meantime. We loaded the new version.'
  },
  checkFailed: {
    es: 'No se pudo consultar si hubo cambios: ves lo último que cargó la página.',
    en: 'Couldn’t check for changes: you’re seeing what the page last loaded.'
  }
});
