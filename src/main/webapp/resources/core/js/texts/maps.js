import { texts } from '../lib/language.js';

/* Textos de mapas y horarios legibles, compartidos entre lugares, planes y el importador. */
export default texts({
  zoomIn: { es: 'Acercar', en: 'Zoom in' },
  zoomOut: { es: 'Alejar', en: 'Zoom out' },
  leafletDescription: {
    es: 'Una biblioteca de JavaScript para mapas interactivos',
    en: 'A JavaScript library for interactive maps'
  },
  placePin: { es: 'Ubicación del lugar', en: 'Place location' },
  closePopup: { es: 'Cerrar el globo', en: 'Close popup' },

  groupLabel: {
    es: (count) => `${count} puntos: acercar el mapa`,
    en: (count) => `${count} spots: zoom in`
  },

  directions: { es: 'Cómo llegar', en: 'Get directions' },
  stopName: {
    es: (number, name) => `Parada ${number}: ${name}`,
    en: (number, name) => `Stop ${number}: ${name}`
  },

  days: {
    es: ['lun', 'mar', 'mié', 'jue', 'vie', 'sáb', 'dom'],
    en: ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
  },
  holidays: { es: 'feriados', en: 'holidays' },
  everyDay: { es: 'todos los días', en: 'every day' },
  closed: { es: 'cerrado', en: 'closed' },
  open24Hours: { es: 'abierto las 24 horas', en: 'open 24 hours' },
  allDay: { es: 'las 24 horas', en: '24 hours' },
  fromTime: {
    es: (time) => `desde ${time}`,
    en: (time) => `from ${time}`
  },
  range: {
    es: (from, to) => `${from} a ${to}`,
    en: (from, to) => `${from} to ${to}`
  }
});
