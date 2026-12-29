import { texts } from '../lib/language.js';

/* Filtros y paginación del feed de planes públicos. */
export default texts({
  plansCount: {
    es: (count) => (count === 1 ? '1 plan.' : `${count} planes.`),
    en: (count) => (count === 1 ? '1 plan.' : `${count} plans.`)
  },
  morePlansLoaded: {
    es: (count) => (count === 1 ? '1 plan más.' : `${count} planes más.`),
    en: (count) => (count === 1 ? '1 more plan.' : `${count} more plans.`)
  },
  filterFailed: {
    es: 'No se pudieron actualizar los planes. Probá de nuevo con “Buscar”.',
    en: 'Couldn’t update the plans. Try again with “Search”.'
  },
  loading: { es: 'Cargando…', en: 'Loading…' },
  loadMore: { es: 'Cargar más', en: 'Load more' },
  loadMoreFailed: {
    es: 'No se pudieron cargar más planes. Probá de nuevo.',
    en: 'Couldn’t load more plans. Try again.'
  }
});
