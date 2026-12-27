/**
 * Feed /for-you: los filtros y "Cargar mas", sin recargar la pagina.
 *
 * [SEARCH] Elegir en un select aplica el form entero, con el texto que haya escrito: pide la misma
 * pagina que pediria "Buscar" y cambia solo sus partes ([data-feed-part]). Recargar sacaria del
 * control a quien recorre las opciones con las flechas, porque cada paso ya es un cambio.
 *
 * [PAGE] "Cargar mas" pide el endpoint parcial con la pagina siguiente y agrega las cards al grid
 * existente. El link del template ya es un fallback real a la pagina completa; el fragmento y la
 * pagina completa comparten el mismo markup (components/feed-cards), asi no hay dos versiones de la
 * card.
 */
import { ApiError, fetchFragment } from '../lib/api.js';

const filtersToggle = document.querySelector('[data-filters-toggle]');
const filters = document.querySelector('#feed-filters');
const form = document.querySelector('[data-feed-filters]');
const status = document.querySelector('#feed-load-more-status');
const error = document.querySelector('#feed-load-more-error');

const partIn = (root, name) => root.querySelector(`[data-feed-part="${name}"]`);
const plansLabel = (count) => (count === 1 ? '1 plan' : `${count} planes`);

filtersToggle?.addEventListener('click', () => {
  const open = filtersToggle.getAttribute('aria-expanded') !== 'true';
  filtersToggle.setAttribute('aria-expanded', String(open));
  filters.classList.toggle('max-md:hidden', !open);
});

function clearError() {
  error.hidden = true;
  error.textContent = '';
}

let applying = null;
let loadingMore = null;

/* Lo que se estaba cargando es de la lista que se va: ni sus cards ni su foco llegan a la nueva. */
function cancelLoadMore() {
  loadingMore?.abort();
  loadingMore = null;
}

async function applyFilters(select) {
  applying?.abort();
  cancelLoadMore();
  applying = new AbortController();
  const { signal } = applying;
  const url = `${form.action}?${new URLSearchParams(new FormData(form))}`;
  const shown = partIn(document, 'results');
  shown.setAttribute('aria-busy', 'true');
  status.textContent = '';
  clearError();
  try {
    const next = new DOMParser().parseFromString(await fetchFragment(url, { signal }), 'text/html');
    // Sin el feed adentro no es el feed: "Siguiendo" con la sesion vencida contesta el login.
    if (!partIn(next, 'results')) throw new Error('La respuesta no trae el feed.');
    // Tambien el que se pidio mientras llegaba esta lista.
    cancelLoadMore();
    const focused = document.activeElement;
    document.querySelectorAll('[data-feed-part]').forEach((part) => {
      part.replaceWith(document.importNode(partIn(next, part.dataset.feedPart), true));
    });
    if (!focused.isConnected) select.focus();
    history.replaceState(null, '', url);
    const results = partIn(document, 'results');
    status.textContent = `${plansLabel(Number(results.dataset.feedTotal))}.`;
    // La lista es otra: quien habia bajado la ve desde arriba, como al buscar.
    if (results.getBoundingClientRect().top < 0) window.scrollTo(0, 0);
  } catch (failure) {
    // La pidio otra eleccion, mas nueva: la espera sigue siendo de ella.
    if (failure.name === 'AbortError') return;
    if (failure instanceof ApiError) {
      shown.removeAttribute('aria-busy');
      window.planitToast('No se pudieron actualizar los planes. Probá de nuevo con “Buscar”.');
    } else window.location.assign(url);
  }
}

filters.addEventListener('change', (event) => applyFilters(event.target));

function setLoading(button, grid, value) {
  button.setAttribute('aria-disabled', String(value));
  button.style.pointerEvents = value ? 'none' : '';
  button.textContent = value ? 'Cargando…' : 'Cargar más';
  grid.setAttribute('aria-busy', String(value));
}

document.addEventListener('click', async (event) => {
  const button = event.target.closest('[data-load-more]');
  // Deja pasar ctrl/cmd/shift-click: abrir el fallback en otra pestana sigue siendo util.
  if (!button || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
  event.preventDefault();
  if (loadingMore) return;

  const request = new AbortController();
  loadingMore = request;
  const grid = document.querySelector('[data-feed-grid]');
  setLoading(button, grid, true);
  status.textContent = '';
  clearError();
  try {
    const html = await fetchFragment(button.dataset.loadMoreUrl, { signal: request.signal });
    const page = new DOMParser().parseFromString(html, 'text/html').querySelector('[data-feed-page]');
    if (!page) throw new Error('El feed no devolvió una página válida.');

    const cards = [...page.querySelectorAll('article')].map(card => document.importNode(card, true));
    grid.append(...cards);

    if (page.dataset.hasMore === 'true') {
      button.href = page.dataset.nextPageUrl;
      button.dataset.loadMoreUrl = page.dataset.nextPartialUrl;
    } else {
      document.querySelector('[data-feed-more]').remove();
    }

    // El foco pasa a la primera tarjeta nueva: el boton quedo despues de todas, o ya no esta.
    if (cards.length > 0) {
      cards[0].querySelector('a')?.focus();
      status.textContent = `${plansLabel(cards.length)} más.`;
    }
  } catch {
    if (request.signal.aborted) return;
    error.textContent = 'No se pudieron cargar más planes. Probá de nuevo.';
    error.hidden = false;
  } finally {
    setLoading(button, grid, false);
    if (loadingMore === request) loadingMore = null;
  }
});
