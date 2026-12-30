/**
 * How a place is drawn on a Leaflet map: the category icon, the coloured badge and the
 * marker that carries them. Extracted from the three views that were building the same
 * `divIcon` by hand (docs/guide-js.md, phase 5).
 *
 * The category-to-icon table used to exist twice, once with Font Awesome class names in
 * `plans-detail.js` and once with Lucide names in `places-list.js`: one icon language, one
 * table. Leaflet and Lucide are vendored classic scripts, so `L` and `lucide` are globals
 * here, exactly as they are in the pages.
 */

import { el } from './dom.js';
import './map-keyboard.js';
import './map-labels.js';
import t from '../texts/maps.js';

/* Dónde terminan los botones de zoom, desde el borde izquierdo del mapa: con el dedo miden 44px y
   no 30 (brand.css, `pointer: coarse`). */
const ZOOM_EDGE = window.matchMedia('(pointer: coarse)').matches ? 58 : 44;

/* El encuadre del mapa de un plan, en el detalle y en la vista pública. El margen de arriba a la
   izquierda esquiva los botones de zoom y el acercamiento tiene tope: con una sola parada, o varias
   en la misma cuadra, no hay área que ajustar y el mapa se iba al detalle de la calle. */
export const MAP_FRAME = {
  paddingTopLeft: [ZOOM_EDGE + 16, 44],
  paddingBottomRight: [44, 44],
  maxZoom: 16,
  animate: false
};

/* El globo entra en el mapa de un teléfono de 320px al lado de los botones de zoom, que van encima.
   Leaflet mide el contenido: el borde blanco del globo suma casi 50px a cada nombre largo. */
export const MAP_POPUP = {
  maxWidth: 224 - ZOOM_EDGE,
  autoPanPaddingTopLeft: [ZOOM_EDGE + 8, 20],
  autoPanPaddingBottomRight: [8, 8]
};

const CATEGORY_ICONS = {
  RESTAURANT: 'Utensils',
  NIGHTLIFE: 'Music',
  MUSEUM: 'Landmark',
  SHOPPING: 'ShoppingBag',
  CAFE: 'Coffee',
  PARK: 'Trees',
  CULTURE: 'BookOpen',
  BAR: 'Wine',
  SPORT: 'Trophy',
  OTHER: 'MapPin'
};

/** The Lucide name for a category; unknown categories fall back to the generic pin. */
export const categoryIconName = (category) => CATEGORY_ICONS[category] || CATEGORY_ICONS.OTHER;

/**
 * The category icon as an SVG element, for a marker badge. Lucide draws with
 * `stroke="currentColor"`, so the badge's colour is what paints it.
 */
export const categoryIconNode = (category, size = 16) =>
  lucide.createElement(lucide.icons[categoryIconName(category)], {
    width: size,
    height: size,
    'aria-hidden': 'true'
  });

/** The same icon as markup, for a Vue `v-html` slot. Trusted: it is our own SVG. */
export const categoryIconHtml = (category, size = 16) =>
  categoryIconNode(category, size).outerHTML;

/**
 * A Google Maps directions URL built from the place's ADDRESS text, not its coordinate:
 * the imported dataset carries the two out of step, and the coordinate sends drivers to
 * the wrong street. The name goes in front so vague addresses ("Palermo") resolve. A place
 * without an address goes to its coordinates, and one without either has no URL: ''.
 * The server-rendered twin is `Directions.java`; change both.
 */
export const directionsUrl = (place) => {
  const address = (place.address || '').trim();
  const located = place.latitude != null && place.longitude != null;
  if (!address && !located) return '';
  const destination = address
    ? ((place.name || '') + ' ' + address).trim()
    : place.latitude + ',' + place.longitude;
  return 'https://www.google.com/maps/dir/?api=1&destination=' + encodeURIComponent(destination);
};

/** The "Cómo llegar" link the three popups share. `props` overrides the classes. */
export const directionsLink = (place, props = {}) => {
  const href = directionsUrl(place);
  return href
    ? el('a', { href, target: '_blank', rel: 'noopener', text: t.directions, ...props })
    : null;
};

/** El nombre del pin de una parada, igual en el detalle, la vista pública y el borrador. */
export const stopName = (number, place) => t.stopName(number, place.name);

/**
 * A marker at the place's coordinates, carrying `options.badge` as its icon, NOT added to
 * a map: the caller chains `.addTo(map).bindPopup(popup)` so it stays obvious which map
 * and which popup it belongs to.
 *
 * `name` is required: Leaflet makes the pin a focusable button and gives it no name. It becomes
 * the `aria-label`, or the `title` of a pin that only the pointer reaches.
 * `badge` is an Element (Leaflet 1.9 appends it). `size` drives both the icon box and the
 * anchor, which is always the badge's centre. `popupAnchor` is only passed when a view
 * needs the popup to clear the badge. `shift` draws the badge that many pixels to the right of
 * its point, at any zoom, for two markers that would otherwise cover each other.
 * `focusable: false` leaves the marker to the pointer: the keyboard needs another way in.
 */
export const buildMarker = (place, options) => {
  const { name, badge, className = 'custom-div-icon', size = 30, shift = 0, popupAnchor, focusable = true } = options;
  if (!name) throw new Error('buildMarker() requires a marker name');
  const icon = L.divIcon({
    className,
    html: badge,
    iconSize: [size, size],
    iconAnchor: [size / 2 - shift, size / 2],
    ...(popupAnchor ? { popupAnchor } : {})
  });
  const marker = L.marker([place.latitude, place.longitude], {
    icon,
    keyboard: focusable,
    title: focusable ? '' : name
  });
  // El elemento existe recién cuando el pin entra en un mapa.
  if (focusable) marker.on('add', () => marker.getElement().setAttribute('aria-label', name));
  return marker;
};
