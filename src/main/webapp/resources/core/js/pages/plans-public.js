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
import { letOneFingerScroll } from '../lib/map-gestures.js';
import { initBudgetDescription } from '../lib/plan-budget.js';
import { overlapNotes } from '../lib/plan-schedule.js';
import { MAP_FRAME, MAP_POPUP, buildMarker, directionsLink, stopName } from '../lib/places-map.js';
import { markPrintOverlaps } from '../lib/print-sheet.js';
import { submitOnce } from '../lib/submit-once.js';

const { stops = [], cityCenter = {}, planDate = null } = window.PUBLIC_PLAN_SEED || {};

/** El trazo del recorrido usa el azul de la marca, leido del token como los de categoria. */
const routeColor = () =>
  getComputedStyle(document.documentElement).getPropertyValue('--primary').trim();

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
      // Como llegar desde el popup, igual que en el detalle y en explore. Usa la
      // direccion de texto (no la coordenada) y el nombre delante para desambiguar.
      el('br'),
      directionsLink(stop, { class: 'link link--alone mt-1 inline-block py-1 font-medium' })
    ]);
    buildMarker(stop, { name: stopName(index + 1, stop), badge }).addTo(map).bindPopup(popup, MAP_POPUP);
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

  if (bounds.length > 0) {
    map.fitBounds(bounds, MAP_FRAME);
  } else {
    // Ningun lugar trae coordenadas: el mapa queda en la ciudad del plan y la lista de abajo
    // sigue siendo la fuente de verdad del itinerario.
    map.setView([cityCenter.latitude, cityCenter.longitude], 12);
  }
}

/**
 * Two stops at the same time look like a mistake to whoever opens the link. The mark says it in the
 * list and on paper with the rule the editor sees (`scheduleConflicts`), without asking for a fix.
 */
function markOverlaps() {
  const scheduled = stops.map((stop) => ({ ...stop, place: stop }));
  const rows = document.querySelectorAll('[data-plan-stop]');
  overlapNotes(scheduled, planDate).forEach((note, index) => {
    if (!note) return;
    rows[index]
      .querySelector('[data-plan-stop-head]')
      .after(el('p', { class: 'my-1' }, [el('span', { class: 'badge-app whitespace-normal!', text: note })]));
  });
  markPrintOverlaps(scheduled, planDate);
}

/**
 * Voting loads the page again, and the rating is well below the itinerary. The URL points to the
 * confirmation (#rating-saved), but the browser may look for it while the page is still hidden:
 * scroll and focus wait for the layout to reveal it, when everything is in its final place.
 */
function returnToRatingAfterVoting() {
  const saved = document.getElementById('rating-saved');
  if (!saved) return;
  const showRating = () => {
    if (getComputedStyle(document.documentElement).visibility === 'visible') {
      saved.scrollIntoView();
      saved.focus({ preventScroll: true });
    } else {
      requestAnimationFrame(showRating);
    }
  };
  showRating();
}

initBudgetDescription();
markOverlaps();
renderMap();
returnToRatingAfterVoting();
submitOnce();
