import { texts } from '../lib/language.js';

/* Textos del alta en pasos, la edición por secciones y el selector de lugares del ABM de planes. */
export default texts({
  stepDetails: { es: 'Datos del plan', en: 'Plan details' },
  stepPlaces: { es: 'Lugares', en: 'Places' },
  stepPrivacy: { es: 'Privacidad y permisos', en: 'Privacy and permissions' },
  stepLabel: {
    es: (number, total, name) => `Paso ${number} de ${total}: ${name}`,
    en: (number, total, name) => `Step ${number} of ${total}: ${name}`
  },
  noPlaces: {
    es: 'Agregá al menos un lugar desde el mapa antes de continuar.',
    en: 'Add at least one place from the map before continuing.'
  },
  stopCount: {
    es: (count) => (count === 1 ? '1 parada' : `${count} paradas`),
    en: (count) => (count === 1 ? '1 stop' : `${count} stops`)
  },
  moveUp: { es: 'Subir', en: 'Move up' },
  moveUpPlace: { es: (name) => `Subir ${name}`, en: (name) => `Move ${name} up` },
  moveDown: { es: 'Bajar', en: 'Move down' },
  moveDownPlace: { es: (name) => `Bajar ${name}`, en: (name) => `Move ${name} down` },
  remove: { es: 'Quitar', en: 'Remove' },
  removePlace: { es: (name) => `Quitar ${name}`, en: (name) => `Remove ${name}` },
  noteLabel: { es: 'Nota (opcional)', en: 'Note (optional)' },
  noteAria: {
    es: (name) => `Nota (opcional) de ${name}`,
    en: (name) => `Note (optional) for ${name}`
  },
  transportToNextLabel: { es: 'Traslado a la siguiente', en: 'How you get to the next stop' },
  transportToNextAria: {
    es: (name) => `Traslado a la siguiente desde ${name}`,
    en: (name) => `How you get to the next stop from ${name}`
  },
  travelMinutesPlaceholder: { es: 'Automático', en: 'Automatic' },
  travelMinutesLabel: { es: 'Minutos de traslado', en: 'Travel minutes' },
  travelMinutesAria: {
    es: (name) => `Minutos de traslado desde ${name}`,
    en: (name) => `Travel minutes from ${name}`
  },

  unsavedIntro: {
    es: 'Todavía hay cambios sin guardar en:',
    en: 'You still have unsaved changes in:'
  },

  pickerLoadError: {
    es: 'No se pudo leer el catálogo de lugares. Recargá la página.',
    en: 'Couldn’t load the places catalog. Reload the page.'
  },
  pickerLoading: { es: 'Cargando el catálogo...', en: 'Loading catalog…' },
  pickerMoveMap: {
    es: 'Mové el mapa para ver los lugares de esta zona.',
    en: 'Move the map to see places in this area.'
  },
  pickerAllAdded: {
    es: 'Ya agregaste los lugares que coinciden.',
    en: 'You’ve already added all matching places.'
  },
  pickerEmpty: {
    es: 'No hay lugares disponibles en esta zona.',
    en: 'No places available in this area.'
  },
  pickerCount: {
    es: (count) => (count === 1 ? '1 lugar en la zona' : `${count} lugares en la zona`),
    en: (count) => (count === 1 ? '1 place in this area' : `${count} places in this area`)
  }
});
