import { texts } from '../lib/language.js';

/* Textos del alta/edición de lugares, el importador del mapa y sumar un lugar a un plan. */
export default texts({
  alreadyInPlan: {
    es: 'El lugar ya está en el plan.',
    en: 'That place is already in the plan.'
  },
  addFailed: {
    es: 'No se pudo agregar el lugar al plan. Intentá de nuevo.',
    en: 'Couldn’t add the place to the plan. Try again.'
  },

  notANumber: { es: 'Ingresá un número válido.', en: 'Enter a valid number.' },
  latitudeMissing: {
    es: 'Escribí la latitud o marcá el punto en el mapa.',
    en: 'Enter the latitude or pick the spot on the map.'
  },
  latitudeRange: {
    es: 'La latitud va de -90 a 90.',
    en: 'Latitude must be between -90 and 90.'
  },
  longitudeMissing: {
    es: 'Escribí la longitud o marcá el punto en el mapa.',
    en: 'Enter the longitude or pick the spot on the map.'
  },
  longitudeRange: {
    es: 'La longitud va de -180 a 180.',
    en: 'Longitude must be between -180 and 180.'
  },

  errorStored: {
    es: 'No se pudieron leer los puntos guardados. Recargá la página.',
    en: 'Couldn’t load the saved spots. Reload the page.'
  },
  errorRefresh: {
    es: 'No se pudieron traer los puntos de OpenStreetMap. Probá de nuevo en unos segundos.',
    en: 'Couldn’t fetch spots from OpenStreetMap. Try again in a few seconds.'
  },
  errorCreateOne: {
    es: 'No se pudo crear el lugar. Probá de nuevo.',
    en: 'Couldn’t create the place. Try again.'
  },
  errorCreateMany: {
    es: 'No se pudieron crear los lugares. Probá de nuevo.',
    en: 'Couldn’t create the places. Try again.'
  },
  errorMissing: {
    es: 'Este punto ya no está entre los cargados. Actualizá la zona.',
    en: 'This spot is no longer in the loaded list. Refresh the area.'
  },

  statusRefreshing: {
    es: 'Consultando OpenStreetMap: puede tardar hasta 30 s…',
    en: 'Querying OpenStreetMap: this may take up to 30 s…'
  },
  readingStored: {
    es: 'Leyendo los puntos guardados…',
    en: 'Loading saved spots…'
  },

  queryRestaurants: { es: 'Restaurantes', en: 'Restaurants' },
  queryBars: { es: 'Bares', en: 'Bars' },
  queryCafes: { es: 'Cafés', en: 'Cafés' },
  queryShops: { es: 'Tiendas', en: 'Shops' },
  queryMuseums: { es: 'Museos', en: 'Museums' },

  filteredCount: {
    es: (shown, total) => `${shown} de ${total === 1 ? '1 punto' : `${total} puntos`}`,
    en: (shown, total) => `${shown} of ${total === 1 ? '1 spot' : `${total} spots`}`
  },
  foundCount: {
    es: (total) => (total === 1 ? '1 punto encontrado' : `${total} puntos encontrados`),
    en: (total) => (total === 1 ? '1 spot found' : `${total} spots found`)
  },

  justNow: { es: 'recién', en: 'just now' },
  minutesAgo: {
    es: (minutes) => `hace ${minutes} min`,
    en: (minutes) => `${minutes} min ago`
  },
  hoursAgo: {
    es: (hours) => `hace ${hours} h`,
    en: (hours) => `${hours} h ago`
  },
  daysAgo: {
    es: (days) => (days === 1 ? 'hace 1 día' : `hace ${days} días`),
    en: (days) => (days === 1 ? '1 day ago' : `${days} days ago`)
  },
  lastLoaded: {
    es: (ago) => `Última carga de esta zona: ${ago}.`,
    en: (ago) => `Last loaded for this area: ${ago}.`
  },

  refreshZone: { es: 'Actualizar puntos de esta zona', en: 'Refresh spots in this area' },
  loadZone: { es: 'Cargar puntos de esta zona', en: 'Load spots in this area' },

  selectMatching: {
    es: (count) => `Elegir los que coinciden (${count})`,
    en: (count) => `Select matching (${count})`
  },
  selectAll: {
    es: (count) => `Elegir todos (${count})`,
    en: (count) => `Select all (${count})`
  },
  hiddenChosen: {
    es: (count) =>
      count === 1
        ? '1 elegido no coincide con el filtro.'
        : `${count} elegidos no coinciden con el filtro.`,
    en: (count) =>
      count === 1
        ? '1 selected spot doesn’t match the filter.'
        : `${count} selected spots don’t match the filter.`
  },
  creating: { es: 'Creando…', en: 'Creating…' },
  createPlaces: {
    es: (count) => (count === 1 ? 'Crear 1 lugar' : `Crear ${count} lugares`),
    en: (count) => (count === 1 ? 'Create 1 place' : `Create ${count} places`)
  },
  tooManyPlaces: {
    es: (max) => `Podés crear hasta ${max} lugares por vez.`,
    en: (max) => `You can create up to ${max} places at a time.`
  },
  selectPoi: {
    es: (name, address) => `Elegir ${name}${address ? `, ${address}` : ''}`,
    en: (name, address) => `Select ${name}${address ? `, ${address}` : ''}`
  },
  noAddress: { es: 'Sin dirección', en: 'No address' },
  noMatch: {
    es: (term) => `Ningún punto coincide con «${term}». Probá con otro nombre.`,
    en: (term) => `No spots match “${term}”. Try another name.`
  },
  createPlace: { es: 'Crear lugar', en: 'Create place' },
  openForm: { es: 'Abrir el formulario', en: 'Open form' },
  editBeforeCreating: { es: 'Editar antes de crear', en: 'Edit before creating' },

  goneFromSelection: {
    es: (count) =>
      count === 1
        ? '1 punto elegido ya no está en la lista y salió de la selección.'
        : `${count} puntos elegidos ya no están en la lista y salieron de la selección.`,
    en: (count) =>
      count === 1
        ? '1 selected spot is no longer in the list and was removed from your selection.'
        : `${count} selected spots are no longer in the list and were removed from your selection.`
  },
  createdAnnouncement: {
    es: (name) => `Se creó el lugar ${name}.`,
    en: (name) => `Created place ${name}.`
  },
  outsideCityMap: {
    es: (city) => `Esta zona está fuera de ${city}.`,
    en: (city) => `This area is outside ${city}.`
  },
  outsideCityHint: {
    es: (city) => `La zona visible está fuera de ${city}: acercate a la ciudad para buscar.`,
    en: (city) => `The visible area is outside ${city}: move back to the city to search.`
  },
  outsideArea: {
    es: (city) => `Este punto queda fuera de ${city}. Si es correcto, guardalo igual.`,
    en: (city) => `This spot is outside ${city}. If it’s right, you can still save it.`
  },
  neverLoadedMap: {
    es: 'Esta zona todavía no se cargó: hacelo desde Lista.',
    en: 'This area hasn’t been loaded yet: load it from List.'
  },
  emptyAreaMap: {
    es: 'No hay puntos de este tipo en la zona visible.',
    en: 'No spots of this type in the visible area.'
  },
  freshZoneNote: {
    es: 'Esta zona se actualizó hace instantes: se usaron los puntos guardados.',
    en: 'This area was just refreshed: showing saved spots.'
  },

  resultCreatedNone: {
    es: 'No se creó ningún lugar.',
    en: 'No places were created.'
  },
  resultCreated: {
    es: (count) => (count === 1 ? 'Se creó 1 lugar.' : `Se crearon ${count} lugares.`),
    en: (count) => (count === 1 ? 'Created 1 place.' : `Created ${count} places.`)
  },
  resultExisting: {
    es: (count) =>
      count === 1 ? '1 ya estaba en el catálogo.' : `${count} ya estaban en el catálogo.`,
    en: (count) =>
      count === 1 ? '1 was already in the catalog.' : `${count} were already in the catalog.`
  },
  resultIncomplete: {
    es: (count) =>
      count === 1
        ? 'A 1 punto le faltan datos: completalo en el formulario.'
        : `A ${count} puntos les faltan datos: completalos en el formulario.`,
    en: (count) =>
      count === 1
        ? '1 spot is missing info: complete it on the form.'
        : `${count} spots are missing info: complete them on the form.`
  },
  resultMissing: {
    es: (count) =>
      count === 1
        ? '1 punto ya no está entre los cargados: actualizá la zona.'
        : `${count} puntos ya no están entre los cargados: actualizá la zona.`,
    en: (count) =>
      count === 1
        ? '1 spot is no longer in the loaded list: refresh the area.'
        : `${count} spots are no longer in the loaded list: refresh the area.`
  },
  resultFailed: {
    es: (count) =>
      count === 1
        ? '1 no se pudo crear y sigue elegido: probá de nuevo.'
        : `${count} no se pudieron crear y siguen elegidos: probá de nuevo.`,
    en: (count) =>
      count === 1
        ? '1 couldn’t be created and is still selected: try again.'
        : `${count} couldn’t be created and are still selected: try again.`
  }
});
