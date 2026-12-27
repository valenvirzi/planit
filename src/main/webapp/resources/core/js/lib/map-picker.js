/**
 * Lo que comparten los dos mapas de lugares del admin: el importador del catalogo OSM
 * (pages/place-import.js) y el picker del ABM de planes (pages/plan-places-picker.js). Antes cada
 * uno tenia su copia de la misma logica de mapa, de busqueda sin acentos y de markers.
 *
 * `L` y `el` son lo que ya usan las vistas: Leaflet es un script clasico vendorizado y `el` es el
 * helper del DOM. Ningun HTML sale de aca: los popups llevan texto, no markup.
 */

import { categoryColor } from './category-colors.js';
import { el } from './dom.js';
import './map-keyboard.js';
import './map-labels.js';

const TILE_URL = 'https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png';
const TILE_ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors';

/* Sin acentos ni mayusculas: "cafe" tiene que encontrar "Café". */
export const normalizeName = (text) =>
  (text || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase();

/* Dos cajas de bordes {south, west, north, east} se tocan. */
export const intersects = (a, b) =>
  a.south < b.north && a.north > b.south && a.west < b.east && a.east > b.west;

/* Un punto tiene coordenadas: el mapa no puede dibujar uno sin latitud y longitud. */
export const hasCoordinates = (poi) =>
  poi.latitude !== null && poi.latitude !== undefined &&
  poi.longitude !== null && poi.longitude !== undefined;

/* El panel muestra todo lo que el alta va a recibir, con un guion largo (U+2014) donde OSM no trajo
   nada: es el mismo caracter que el importador usaba antes de compartir este modulo. */
const EMPTY = '\u2014';

export const orDash = (value) => (value === null || value === undefined || value === '' ? EMPTY : value);

export const coordinatesOf = (poi) => (hasCoordinates(poi) ? poi.latitude + ', ' + poi.longitude : EMPTY);

/**
 * Mapa Leaflet con la capa base de OpenStreetMap. Cada vista decide el centro y el zoom; el
 * resto (tamaño real y redimensionado) es igual en las dos.
 */
export const createMap = (elementId, { center, zoom }) => {
  const map = L.map(elementId, { center, zoom });
  L.tileLayer(TILE_URL, { attribution: TILE_ATTRIBUTION }).addTo(map);
  /* El compilador de Tailwind corre diferido: sin esto el mapa se crea midiendo 0 y queda
     centrado fuera de lugar (la misma razon que en /explore). El invalidateSize va con pan por
     defecto: conserva el centro geografico. Tambien cubre el mapa que nace oculto (paso del
     wizard): el ResizeObserver lo redimensiona cuando se muestra. */
  new ResizeObserver(() => map.invalidateSize()).observe(map.getContainer());
  requestAnimationFrame(() => map.invalidateSize());
  return map;
};

/**
 * Redibuja los markers de categoria: quita los anteriores y dibuja uno por punto con
 * coordenadas. El color sale del mismo token que usa /explore, asi un punto se lee igual en los
 * dos mapas. Devuelve los markers nuevos, para que la vista pueda quitarlos despues.
 */
export const drawPoiMarkers = (map, previous, pois, onSelect) => {
  previous.forEach((marker) => map.removeLayer(marker));
  return pois.filter(hasCoordinates).map((poi) => {
    const color = categoryColor(poi.category);
    const marker = L.circleMarker([poi.latitude, poi.longitude], {
      radius: 9,
      color: color,
      weight: 3,
      fillColor: color,
      fillOpacity: 0.9
    }).addTo(map);
    /* Leaflet parsea un popup String como HTML y el nombre de OSM no viene sanitizado: el
       rotulo es un nodo, no markup. */
    marker.bindPopup(el('strong', { text: poi.name }));
    marker.on('click', () => onSelect(poi));
    return marker;
  });
};

/* Hasta acá los puntos se agrupan; desde este zoom (una cuadra ocupa unos 100 px) van sueltos. */
const LOOSE_ZOOM = 17;
/* Lado de la celda en px y lugar que ocupa un grupo: el centro del grupo nunca se acerca al borde
   más que su propio radio, así que dos grupos vecinos no se pisan. */
const CELL_PX = 64;
const GROUP_PX = 36;
/* Radio del aro del elegido, con su borde. */
const RING_PX = 21;

/* Capa del elegido: por encima de los grupos (600 en Leaflet) y por debajo de los rótulos (650). */
const SELECTED_PANE = 'poi-selected';
const SELECTED_Z_INDEX = 610;

const latLngOf = (poi) => [poi.latitude, poi.longitude];

/* Los puntos de cada celda. La grilla se cuenta en píxeles del mundo y no de la pantalla: al
   arrastrar el mapa los grupos se quedan donde estaban. */
const cellsOf = (map, pois) => {
  const zoom = map.getZoom();
  const cells = new Map();
  pois.forEach((poi) => {
    const pixel = map.project(latLngOf(poi), zoom);
    const key = zoom >= LOOSE_ZOOM
      ? cells.size
      : Math.floor(pixel.x / CELL_PX) + ':' + Math.floor(pixel.y / CELL_PX);
    if (!cells.has(key)) cells.set(key, []);
    cells.get(key).push({ poi, pixel });
  });
  return [...cells.values()];
};

/* El centro de los puntos de la celda, sin acercarse al borde. */
const groupCenter = (map, cell) => {
  const middle = (axis) => {
    const average = cell.reduce((sum, { pixel }) => sum + pixel[axis], 0) / cell.length;
    const start = Math.floor(average / CELL_PX) * CELL_PX;
    return Math.min(Math.max(average, start + GROUP_PX / 2), start + CELL_PX - GROUP_PX / 2);
  };
  return map.unproject([middle('x'), middle('y')], map.getZoom());
};

const zoomInto = (map, cell) => {
  const bounds = L.latLngBounds(cell.map(({ poi }) => latLngOf(poi)));
  /* Siempre avanza al menos un nivel, aunque los puntos no entren más cerca en un mapa angosto. */
  const zoom = Math.min(LOOSE_ZOOM, Math.max(map.getBoundsZoom(bounds), map.getZoom() + 1));
  map.setView(bounds.getCenter(), zoom);
};

const groupMarker = (map, cell) => {
  const label = cell.length + ' puntos: acercar el mapa';
  return L.marker(groupCenter(map, cell), {
    icon: L.divIcon({
      className: 'poi-group',
      html: el('span', { text: String(cell.length) }),
      iconSize: [GROUP_PX, GROUP_PX]
    }),
    title: label,
    /* Sin parada de Tab: la vía de teclado es la lista, y acá habría una por grupo. */
    keyboard: false
  }).on('click', () => zoomInto(map, cell));
};

const poiMarker = (poi, onSelect, options) => {
  const color = categoryColor(poi.category);
  return L.circleMarker(latLngOf(poi), {
    className: 'poi-dot',
    radius: 8,
    weight: 2,
    fillColor: color,
    fillOpacity: 1,
    ...options
  })
    /* Leaflet parsea un rótulo String como HTML y el nombre de OSM no viene sanitizado. */
    .bindTooltip(el('span', { text: poi.name }), { direction: 'top', offset: [0, -8] })
    .on('click', () => onSelect(poi));
};

/* El aro del elegido: azul sobre un borde blanco, para que se lea sobre cualquier parte del mapa,
   también con el tema oscuro. */
const ringOf = (poi) =>
  [{ weight: 9, className: 'poi-ring-edge' }, { weight: 4, className: 'poi-ring' }].map((style) =>
    L.circleMarker(latLngOf(poi), {
      pane: SELECTED_PANE,
      radius: 16,
      fill: false,
      interactive: false,
      ...style
    })
  );

/**
 * Los puntos del importador: con el mapa alejado, los que caen juntos se dibujan como un grupo con
 * su cantidad, que al activarse acerca el mapa. `draw(pois, selected)` reemplaza lo dibujado; el
 * elegido va siempre suelto y con su aro, aunque esté en medio de un grupo. Se rehace solo cuando
 * cambia el zoom.
 */
export const createPoiLayer = (map, onSelect) => {
  const layer = L.layerGroup().addTo(map);
  map.createPane(SELECTED_PANE).style.zIndex = SELECTED_Z_INDEX;
  let drawn = { pois: [], selected: null };

  const render = () => {
    const { pois, selected } = drawn;
    layer.clearLayers();
    const visible = pois.filter(hasCoordinates);
    cellsOf(map, visible.filter((poi) => poi !== selected)).forEach((cell) => {
      layer.addLayer(cell.length > 1 ? groupMarker(map, cell) : poiMarker(cell[0].poi, onSelect));
    });
    if (selected && visible.includes(selected)) {
      [...ringOf(selected), poiMarker(selected, onSelect, { pane: SELECTED_PANE })]
        .forEach((mark) => layer.addLayer(mark));
    }
  };
  map.on('zoomend', render);

  return {
    draw: (pois, selected) => {
      drawn = { pois, selected };
      render();
    }
  };
};

/**
 * Mueve el mapa para que el punto quede en la parte que `cover` (un panel sobre el mapa) deja
 * libre: la franja más grande a alguno de sus lados. Sin `always`, si ya se ve no se mueve.
 * Devuelve si hubo movimiento.
 */
export const revealBeside = (map, poi, cover, always) => {
  if (!hasCoordinates(poi)) return false;
  const box = map.getContainer().getBoundingClientRect();
  const panel = cover.getBoundingClientRect();
  const [left, top] = [panel.left - box.left, panel.top - box.top];
  const [right, bottom] = [panel.right - box.left, panel.bottom - box.top];
  const free = [
    { x: 0, y: 0, width: left, height: box.height },
    { x: right, y: 0, width: box.width - right, height: box.height },
    { x: 0, y: 0, width: box.width, height: top },
    { x: 0, y: bottom, width: box.width, height: box.height - bottom }
  ].reduce((best, area) => (area.width * area.height > best.width * best.height ? area : best));
  const point = map.latLngToContainerPoint(latLngOf(poi));
  const inside = (value, start, size) => value > start + RING_PX && value < start + size - RING_PX;
  if (!always && inside(point.x, free.x, free.width) && inside(point.y, free.y, free.height)) {
    return false;
  }
  const move = [
    Math.round(point.x - free.x - free.width / 2),
    Math.round(point.y - free.y - free.height / 2)
  ];
  if (!move[0] && !move[1]) return false;
  map.panBy(move, { animate: !matchMedia('(prefers-reduced-motion: reduce)').matches });
  return true;
};
