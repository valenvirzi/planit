/**
 * The public plan view: one Leaflet map with the itinerary and its route. Extracted from
 * WEB-INF/templates/pages/plans/public.html (docs/guide-js.md R4).
 *
 * The stops come from the page as a seed object, because only Thymeleaf can serialize the
 * model. Nothing here fetches: a shared plan is read-only, and the vote is a plain form.
 */

import { categoryColor } from '../lib/category-colors.js';
import { categoryLabel } from '../lib/category-labels.js';
import { el } from '../lib/dom.js';
import { initBudgetDescription } from '../lib/plan-budget.js';
import { buildMarker, directionsLink } from '../lib/places-map.js';

const RATED_KEY = 'planit-rated-plan';

const stops = (window.PUBLIC_PLAN_SEED || {}).stops || [];

/** El trazo del recorrido usa el azul de la marca, leido del token como los de categoria. */
const routeColor = () =>
  getComputedStyle(document.documentElement).getPropertyValue('--primary').trim();

/**
 * One finger over the map scrolls the page, as anywhere else; two fingers move and zoom the map
 * (Leaflet's touchZoom follows the midpoint of the pinch). The mouse keeps dragging it. Decided per
 * gesture, not per device: a laptop can have both. `pointerdown` arrives before the `touchstart` or
 * `mousedown` that Leaflet listens to, and the `touch-action` that lets the browser scroll is in
 * the page's own styles.
 */
function letOneFingerScroll(map) {
  map.getContainer().addEventListener(
    'pointerdown',
    (event) => {
      if (event.pointerType === 'mouse') map.dragging.enable();
      else map.dragging.disable();
    },
    true
  );
}

function renderMap() {
  const container = document.getElementById('plan-map');
  if (!container || stops.length === 0) {
    return;
  }

  const map = L.map('plan-map');
  letOneFingerScroll(map);
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    attribution: '&copy; OpenStreetMap'
  }).addTo(map);

  const bounds = [];
  stops.forEach(function (stop, index) {
    if (!stop.latitude || !stop.longitude) {
      return;
    }
    // Mismo marcador que pages/plans/detail.html (.custom-map-icon en brand.css): el aro lleva
    // el color de la categoria, con los mismos tokens que /explore, y el centro el numero de
    // parada. El numero va en un nodo, no en un string con el nombre.
    const badge = el(
      'div',
      {
        class: 'custom-map-icon in-itinerary',
        style: '--category-color: ' + categoryColor(stop.category)
      },
      [el('span', { text: String(index + 1) })]
    );
    // El popup se arma con DOM, no con string concatenado: un nombre de lugar con
    // "<script>" tiene que renderizarse como texto.
    const popup = el('div', {}, [
      el('strong', { text: stop.name }),
      ...(stop.category ? [el('br'), el('small', { text: categoryLabel(stop.category) })] : []),
      // [MAPS] Como llegar desde el popup, igual que en el detalle y en explore. Usa la
      // direccion de texto (no la coordenada) y el nombre delante para desambiguar.
      el('br'),
      directionsLink(stop, { class: 'link mt-1 inline-block py-1 font-medium' })
    ]);
    buildMarker(stop, { badge }).addTo(map).bindPopup(popup);
    bounds.push([stop.latitude, stop.longitude]);
  });

  // Linea que une las paradas en orden, con las mismas opciones que el detalle. Como alla,
  // solo con 2+ paradas: una sola parada no tiene trayecto que dibujar.
  if (stops.length > 1) {
    const routeLatLngs = [];
    stops.forEach(function (stop) {
      if (stop.latitude && stop.longitude) {
        routeLatLngs.push([stop.latitude, stop.longitude]);
      }
    });
    L.polyline(routeLatLngs, {
      color: routeColor(),
      weight: 3,
      opacity: 0.8,
      dashArray: '6, 6'
    }).addTo(map);
  }

  if (bounds.length === 1) {
    map.setView(bounds[0], 14);
  } else if (bounds.length > 1) {
    map.fitBounds(bounds, { padding: [30, 30] });
  } else {
    // Ningun lugar trae coordenadas: el mapa queda en un default y la lista de abajo
    // sigue siendo la fuente de verdad del itinerario.
    map.setView([-34.59, -58.40], 12);
  }
}

/**
 * Voting posts the form and the page loads again from the top, but the rating is well below the
 * itinerary: whoever just voted goes back to it to see their score. It waits for the styles,
 * because until the layout reveals the page nothing is in its final place.
 */
function returnToRatingAfterVoting() {
  const rating = document.querySelector('[data-plan-rating]');
  rating.addEventListener('submit', () => sessionStorage.setItem(RATED_KEY, location.pathname));

  const ratedPath = sessionStorage.getItem(RATED_KEY);
  sessionStorage.removeItem(RATED_KEY);
  if (ratedPath !== location.pathname) return;
  const showRating = () => {
    if (getComputedStyle(document.documentElement).visibility === 'visible') {
      rating.scrollIntoView({ block: 'center' });
    } else {
      requestAnimationFrame(showRating);
    }
  };
  showRating();
}

initBudgetDescription();
renderMap();
returnToRatingAfterVoting();
