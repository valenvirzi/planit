/**
 * The OSM importer: map viewport, predefined queries, the point list and the preview panel that
 * opens over the map instead of navigating to the alta. Extracted from
 * WEB-INF/templates/pages/admin/place-import.html (docs/guide-js.md R4).
 *
 * `Vue` and `L` are globals from the vendored classic scripts, which run before this
 * module. The CABA box comes from the page, because only Thymeleaf knows the backend value.
 *
 * Leer es barato, consultar cuesta medio minuto. `/pois` se pide al entrar y cada vez que el
 * admin mueve el mapa, y sale de la base; `/refresh` solo cuando presiona el boton, porque es el
 * unico que habla con Overpass. `/places` crea los lugares de los puntos elegidos: viajan sus
 * claves y nada mas.
 */
import { apiFetch } from '../lib/api.js';
import { categoryColor } from '../lib/category-colors.js';
import { categoryLabel } from '../lib/category-labels.js';
import {
  coordinatesOf,
  createMap,
  createPoiLayer,
  intersects,
  normalizeName,
  orDash,
  revealBeside
} from '../lib/map-picker.js';
import { readableHours } from '../lib/opening-hours.js';

const { cabaBounds: CABA = null, loadedAreas = [], maxPlaces = 0 } = window.PLACE_IMPORT_SEED || {};
const { createApp, ref, reactive, computed, watch, nextTick, onMounted } = Vue;

const ENDPOINT_STORED = '/admin/places/import/pois';
const ENDPOINT_REFRESH = '/admin/places/import/refresh';
const ENDPOINT_CREATE = '/admin/places/import/places';

/* Dos errores distintos a proposito: "no se pudo leer lo guardado" y "Overpass no contesto"
   piden cosas distintas del admin. */
const ERROR_STORED = 'No se pudieron leer los puntos guardados. Recargá la página.';
const ERROR_REFRESH =
  'No se pudieron traer los puntos de OpenStreetMap. Probá de nuevo en unos segundos.';

const ERROR_CREATE_ONE = 'No se pudo crear el lugar. Probá de nuevo.';
const ERROR_CREATE_MANY = 'No se pudieron crear los lugares. Probá de nuevo.';
const ERROR_MISSING = 'Este punto ya no está entre los cargados. Actualizá la zona.';

const STATUS_REFRESHING = 'Consultando OpenStreetMap: puede tardar hasta 30 s...';

/* Cada cuanto se recalcula el "hace X" de la ultima carga, sin recargar la pagina. */
const CLOCK_TICK_MS = 30000;

/* Consultas predefinidas: el par OSM que viaja a /admin/places/import/pois y la categoria que
   el importador sugiere en el form. La sugerencia no decide nada: el select del ABM deja
   cambiarla antes de guardar (AC-06) y el mapeo autoritativo sigue siendo
   PlaceCategory.fromOsm(key, value). */
const QUERIES = [
  { label: 'Restaurantes', key: 'amenity', value: 'restaurant', category: 'RESTAURANT' },
  { label: 'Bares', key: 'amenity', value: 'bar', category: 'BAR' },
  { label: 'Cafés', key: 'amenity', value: 'cafe', category: 'CAFE' },
  { label: 'Tiendas', key: 'shop', value: 'clothes', category: 'SHOPPING' },
  { label: 'Museos', key: 'amenity', value: 'museum', category: 'MUSEUM' }
];

const DEFAULT_ZONE = { center: [-34.6037, -58.3816], zoom: 13, query: QUERIES[0] };
const MAX_ZOOM = 19;

/* La zona viaja en la URL como "lat,lng,zoom,tipo": recargar, o volver del form, deja el mapa
   donde estaba. Lo que no se entiende abre el mapa de siempre. */
const zoneFromUrl = () => {
  const view = new URLSearchParams(location.search).get('view') || '';
  const match = /^(-?\d+\.\d+),(-?\d+\.\d+),(\d+),([a-z_]+)$/.exec(view);
  if (!match) return DEFAULT_ZONE;
  const [lat, lng, zoom] = match.slice(1, 4).map(Number);
  const query = QUERIES.find(({ value }) => value === match[4]);
  if (!query || Math.abs(lat) > 85 || Math.abs(lng) > 180 || zoom > MAX_ZOOM) return DEFAULT_ZONE;
  return { center: [lat, lng], zoom, query };
};

const isPhone = () => matchMedia('(max-width: 767.98px)').matches;

/* El mapa de un celular muestra tan poca ciudad que puede no tener ningún punto a la vista. Sin una
   zona pedida, ahí se abre donde ya hay algo cargado: { query, bounds }, o undefined si no hay nada. */
const LOADED_MAX_ZOOM = 15;
const loadedZone = () => QUERIES
  .map((query) => ({
    query,
    bounds: loadedAreas.find(({ tagKey, tagValue }) => tagKey === query.key && tagValue === query.value)
  }))
  .find(({ bounds }) => bounds);

/* La falta de conexión (0) y la sesión vencida (401) se explican solas; `failure` es para lo demás. */
const messageFor = (error, failure) => ([0, 401].includes(error.status) ? error.message : failure);

const plural = (count, one, many) => (count === 1 ? one : count + ' ' + many);
const placesLabel = (count) => plural(count, '1 lugar', 'lugares');

/* Que paso con cada punto pedido, en una frase por resultado. */
const resultText = (count) => [
  !count.CREATED ? 'No se creó ningún lugar.'
    : (count.CREATED === 1 ? 'Se creó ' : 'Se crearon ') + placesLabel(count.CREATED) + '.',
  count.EXISTING &&
    plural(count.EXISTING, '1 ya estaba', 'ya estaban') + ' en el catálogo.',
  count.INCOMPLETE && (count.INCOMPLETE === 1
    ? 'A 1 punto le faltan datos: completalo en el formulario.'
    : 'A ' + count.INCOMPLETE + ' puntos les faltan datos: completalos en el formulario.'),
  count.MISSING && plural(count.MISSING, '1 punto ya no está', 'puntos ya no están') +
    ' entre los cargados: actualizá la zona.',
  count.FAILED && (count.FAILED === 1
    ? '1 no se pudo crear y sigue elegido: probá de nuevo.'
    : count.FAILED + ' no se pudieron crear y siguen elegidos: probá de nuevo.')
].filter(Boolean).join(' ');

createApp({
  setup() {
    const queries = QUERIES;
    const zone = zoneFromUrl();
    /* Vale hasta la primera lectura: después manda lo que haga el admin con el mapa. */
    let opening = zone === DEFAULT_ZONE && isPhone() ? loadedZone() : null;
    const selected = ref(opening ? opening.query : zone.query);
    const pois = ref([]);
    const search = ref('');
    const error = ref('');
    /* Aviso de un refresh que no consulto Overpass porque la zona todavia valia: sin esto el
       boton "Actualizar" parece no hacer nada. */
    const note = ref('');
    const loading = ref(false);
    /* Ingesta en curso: el boton no puede disparar dos y una lectura no la cancela. */
    const refreshing = ref(false);
    /* "Todavia no leí" no es lo mismo que "leí y no habia nada": cambia el texto. */
    const loaded = ref(false);
    /* ISO-8601 de la ultima carga de esta zona y este tipo, o null si nunca se cargo. */
    const fetchedAt = ref(null);
    /* La clave del punto elegido en el mapa o en la lista: abre la vista previa sobre el mapa en
       vez de navegar. Es la clave y no el objeto para que una relectura de la zona no lo cierre. */
    const selectedKey = ref(null);
    /* En celular se ve la lista o el mapa: sin puntos, la lista dice cómo cargarlos. */
    const tab = ref(opening ? 'map' : 'list');
    /* Claves marcadas para crear juntas. */
    const chosen = ref([]);
    const selectionNote = ref('');
    const creating = ref(false);
    /* { complete, text } de la ultima creacion de varios. */
    const createResult = ref(null);
    /* { from, text }: from es 'list' o la clave del punto cuya vista previa lo pidio. */
    const createError = ref(null);
    /* Puntos que el servidor no pudo crear porque les falta algo: van por el form. */
    const incomplete = reactive(new Set());
    /* Lo creado mientras una lectura estaba en camino: su respuesta todavia no lo sabe. */
    const createdIds = new Map();
    const announcement = ref('');
    const list = ref(null);
    const preview = ref(null);
    const previewTitle = ref(null);
    const createButton = ref(null);
    const resultNote = ref(null);
    /* Reloj propio: el "hace X" tiene que envejecer aunque nadie toque la pagina. */
    const now = ref(Date.now());
    let map = null;
    let layer = null;
    let pending = 0;
    let controller = null;

    /* Bordes del area visible como numeros (no el objeto de Leaflet): Vue no envuelve en proxy
       un objeto ajeno y la comparacion queda aritmetica. */
    const area = ref(null);
    /* "lat,lng,zoom,tipo" de lo que se esta mirando. */
    const view = ref('');
    const refreshView = () => {
      const { lat, lng } = map.getCenter();
      view.value = [lat.toFixed(6), lng.toFixed(6), map.getZoom(), selected.value.value].join(',');
      history.replaceState(history.state, '', '?view=' + view.value);
    };
    const refreshArea = () => {
      const bounds = map.getBounds();
      /* Antes de que Tailwind mida el mapa, el contenedor mide 0 y getBounds() devuelve
       esquinas coincidentes. Ese "area" de cero intersecta CABA (un punto dentro de la
       ciudad ya cumple a.south < b.north && a.north > b.south) y habilitaria el boton
       para una consulta sin zona: no hay area hasta que Leaflet vea un tamaño real. */
      const degenerate = bounds.getNorth() <= bounds.getSouth() ||
        bounds.getEast() <= bounds.getWest();
      area.value = degenerate ? null : {
        south: bounds.getSouth(),
        west: bounds.getWest(),
        north: bounds.getNorth(),
        east: bounds.getEast()
      };
      if (!degenerate) refreshView();
      /* Refleja el zoom en el DOM: sirve para ver el estado y para que el E2E espere el
         cambio sin dormir (mismo criterio que data-category en los markers de /explore). */
      map.getContainer().dataset.zoom = map.getZoom();
    };
    const debounce = (fn, wait) => {
      let timer = null;
      return () => {
        clearTimeout(timer);
        timer = setTimeout(fn, wait);
      };
    };

    /* Cargar solo tiene sentido si la zona visible toca CABA: el backend recorta a la ciudad. */
    const canLoad = computed(() => !!area.value && intersects(area.value, CABA));
    /* La zona (y el tipo) que se esta mirando ya se cargo alguna vez. */
    const zoneLoaded = computed(() => !!fetchedAt.value);

    const filtered = computed(() => {
      const term = normalizeName(search.value.trim());
      if (!term) return pois.value;
      return pois.value.filter((poi) => normalizeName(poi.name).includes(term));
    });

    /* "N de M" cuando el filtro recorta; el total solo cuando no hay filtro activo. Una lectura es
       tan corta que no reemplaza el conteo: solo la ingesta (30 s) se anuncia. */
    const statusText = computed(() => {
      if (refreshing.value) return STATUS_REFRESHING;
      if (!loaded.value) return loading.value ? 'Leyendo los puntos guardados...' : '';
      if (note.value) return note.value;
      return filtered.value.length < pois.value.length
        ? filtered.value.length + ' de ' + plural(pois.value.length, '1 punto', 'puntos')
        : plural(pois.value.length, '1 punto encontrado', 'puntos encontrados');
    });

    /* Antigüedad legible de lo que hay en el mapa. Se calcula, no se guarda: el texto cambia
       con el reloj aunque los datos no. */
    const loadedAgo = computed(() => {
      if (!fetchedAt.value) return '';
      const seconds = Math.max(0, Math.round((now.value - Date.parse(fetchedAt.value)) / 1000));
      if (seconds < 60) return 'recién';
      const minutes = Math.round(seconds / 60);
      if (minutes < 60) return 'hace ' + minutes + ' min';
      const hours = Math.round(minutes / 60);
      if (hours < 24) return 'hace ' + hours + ' h';
      return 'hace ' + plural(Math.round(hours / 24), '1 día', 'días');
    });

    /* Zona que nunca se cargo: hay que decirlo, porque "no hay puntos" y "no los pediste
       todavia" se parecen demasiado. Solo aplica cuando no hay nada que mostrar. */
    const neverLoaded = computed(() => loaded.value && !loading.value && !error.value &&
      !zoneLoaded.value && pois.value.length === 0);

    /* El boton dice lo que va a hacer, no lo que esta pasando: el "en curso" va en el texto de
       estado. Asi el texto no parpadea en cada relectura de la base. */
    const loadLabel = computed(() =>
      zoneLoaded.value ? 'Actualizar puntos de esta zona' : 'Cargar puntos de esta zona'
    );

    /* Identidad de la fila, la misma que guarda el backend en source_key: dos POIs homonimos en
       esquinas distintas son dos filas y el v-for no puede confundirlas. Un POI sin identidad de
       OSM cae en la clave de respaldo (nombre@lat,lon). */
    const keyOf = (poi) => poi.externalId ||
      poi.name + '@' + poi.latitude + ',' + poi.longitude;

    const selectedPoi = computed(() => selectedKey.value === null ? null
      : filtered.value.find((poi) => keyOf(poi) === selectedKey.value) || null);

    /* Lo que el servidor no puede crear solo: se termina en el form. */
    const needsForm = (poi) => !poi.externalId || incomplete.has(keyOf(poi));
    const canCreate = (poi) => !poi.savedPlaceId && !needsForm(poi);

    /* El alta espera los mismos params que arma el marker. encodeURIComponent en cada valor:
       los nombres de OSM traen acentos, comas y parentesis. */
    const formUrl = (poi) => {
      const param = (name, value) => value === null || value === undefined || value === ''
        ? ''
        : '&' + name + '=' + encodeURIComponent(value);
      /* La categoria del punto manda (es la que se guardo en la fila); el tipo elegido en el
         selector es solo el respaldo de un punto que no la trae. */
      return '/admin/places/new?category=' +
        encodeURIComponent(poi.category || selected.value.category) +
        param('name', poi.name) +
        param('address', poi.address) +
        param('latitude', poi.latitude) +
        param('longitude', poi.longitude) +
        param('openingHours', poi.openingHours) +
        param('phone', poi.phone) +
        param('website', poi.website) +
        param('externalId', poi.externalId) +
        param('importView', view.value);
    };
    const savedUrl = (poi) => '/admin/places/' + poi.savedPlaceId + '/edit?importView=' +
      encodeURIComponent(view.value);

    /* Vaciarlo antes hace que un texto igual al anterior se vuelva a anunciar. */
    const announce = async (text) => {
      announcement.value = '';
      await nextTick();
      announcement.value = text;
    };

    /* El movimiento que hace esta pagina para mostrar el elegido no es ir a otra zona: no relee.
       Vale hasta que el admin mueve el mapa. */
    let ownMove = false;
    let zoneMoved = true;

    const openPreview = async (poi, fromList) => {
      if (createError.value?.from !== 'list') createError.value = null;
      selectedKey.value = keyOf(poi);
      tab.value = 'map';
      await nextTick();
      if (!preview.value) return;
      const before = ownMove;
      ownMove = true;
      if (!revealBeside(map, poi, preview.value, fromList)) ownMove = before;
      previewTitle.value.focus({ preventScroll: true });
    };
    /* Desde la lista el mapa se centra en el punto; desde el mapa solo se corre si el panel lo
       tapa. */
    const selectPoi = (poi) => openPreview(poi, true);
    const selectMarker = (poi) => openPreview(poi, false);

    /* El foco vuelve a la fila del punto; en celular, a la pestaña que lleva a esa lista. */
    const closePreview = async () => {
      const index = filtered.value.indexOf(selectedPoi.value);
      selectedKey.value = null;
      await nextTick();
      const target = isPhone()
        ? document.getElementById('tab-list')
        : list.value.children[index]?.querySelector('a');
      target?.focus();
    };

    /* Los puntos, los grupos y el aro del elegido viven en lib/map-picker.js. */
    watch([filtered, selectedPoi], () => layer.draw(filtered.value, selectedPoi.value));

    /* Si el elegido dejo de estar en la lista (filtro, carga nueva, cambio de tipo) el panel se
       cierra: no puede quedar mostrando un punto que ya no esta. */
    watch(selectedPoi, (poi) => {
      if (poi || selectedKey.value === null) return;
      if (preview.value?.contains(document.activeElement)) map.getContainer().focus();
      selectedKey.value = null;
    });

    const selectable = computed(() => filtered.value.filter(canCreate));
    const allChosen = computed(() => selectable.value.length > 0 &&
      selectable.value.every((poi) => chosen.value.includes(keyOf(poi))));
    const someChosen = computed(() =>
      selectable.value.some((poi) => chosen.value.includes(keyOf(poi))));
    /* Elegidos que el filtro no deja ver: tambien se crean, asi que se dice. */
    const hiddenChosen = computed(() =>
      chosen.value.length -
        selectable.value.filter((poi) => chosen.value.includes(keyOf(poi))).length);

    const clearNotes = () => {
      selectionNote.value = '';
      createResult.value = null;
      createError.value = null;
    };

    const toggleAll = () => {
      clearNotes();
      const keys = selectable.value.map(keyOf);
      chosen.value = allChosen.value
        ? chosen.value.filter((key) => !keys.includes(key))
        : [...new Set([...chosen.value, ...keys])];
    };

    /* La seleccion sobrevive a mover el mapa mientras el punto siga en la lista. Lo que se fue sale
       de la seleccion y se avisa: nadie crea lugares que ya no ve. */
    const keepChosen = () => {
      const listed = new Map(pois.value.map((poi) => [keyOf(poi), poi]));
      const gone = chosen.value.filter((key) => !listed.has(key)).length;
      chosen.value = chosen.value.filter((key) => listed.has(key) && canCreate(listed.get(key)));
      if (!gone) return;
      selectionNote.value = gone === 1
        ? '1 punto elegido ya no está en la lista y salió de la selección.'
        : gone + ' puntos elegidos ya no están en la lista y salieron de la selección.';
      /* En celular ya lo dice el aviso del mapa. */
      if (!isPhone()) announce(selectionNote.value);
    };

    /* Crea y pasa lo que contesto el servidor a la lista, sin releer la zona. Devuelve los
       resultados, o null si el pedido fallo. */
    const createPlaces = async (keys, from, failure) => {
      creating.value = true;
      clearNotes();
      try {
        const response = await apiFetch(ENDPOINT_CREATE, {
          method: 'POST',
          body: new URLSearchParams(keys.map((key) => ['key', key]))
        });
        const { results } = await response.json();
        const placeOf = new Map(results.map((result) => [result.key, result]));
        results.forEach(({ key, outcome, placeId }) => {
          if (placeId) createdIds.set(key, placeId);
          if (outcome === 'INCOMPLETE') incomplete.add(key);
        });
        pois.value.forEach((poi) => {
          const placeId = placeOf.get(keyOf(poi))?.placeId;
          if (placeId) poi.savedPlaceId = placeId;
        });
        /* Queda elegido solo lo que vale la pena reintentar. */
        chosen.value = chosen.value.filter((key) =>
          !placeOf.has(key) || placeOf.get(key).outcome === 'FAILED');
        return results;
      } catch (createFailure) {
        console.error(createFailure);
        /* El 400 de este pedido ya viene escrito para el admin. */
        const { status, message } = createFailure;
        createError.value = { from, text: status === 400 ? message : messageFor(createFailure, failure) };
        return null;
      } finally {
        creating.value = false;
      }
    };

    const createOne = async (poi) => {
      if (creating.value) return;
      const key = keyOf(poi);
      const results = await createPlaces([key], key, ERROR_CREATE_ONE);
      const outcome = results?.[0].outcome;
      if (outcome === 'MISSING' || outcome === 'FAILED') {
        createError.value = {
          from: key,
          text: outcome === 'MISSING' ? ERROR_MISSING : ERROR_CREATE_ONE
        };
      }
      if (outcome === 'CREATED') announce('Se creó el lugar ' + poi.name + '.');
      await nextTick();
      if (selectedKey.value === key) {
        /* El boton que se apreto ya no esta, o se deshabilito mientras tanto: el foco sigue en lo
           que hay para hacer ahora. */
        preview.value?.querySelector('#poi-saved-link, #poi-create, #poi-edit')?.focus();
      } else if (createError.value) {
        /* La vista previa que mostraria el error ya se cerro. */
        createError.value.from = 'list';
      }
    };

    const createChosen = async () => {
      if (creating.value) return;
      const results = await createPlaces([...chosen.value], 'list', ERROR_CREATE_MANY);
      if (results) {
        const count = { CREATED: 0, EXISTING: 0, INCOMPLETE: 0, MISSING: 0, FAILED: 0 };
        results.forEach(({ outcome }) => {
          count[outcome] += 1;
        });
        createResult.value = {
          complete: count.CREATED + count.EXISTING === results.length,
          text: resultText(count)
        };
      }
      await nextTick();
      (results ? resultNote : createButton).value?.focus();
    };

    /* En celular la lista queda en la otra pestaña: por que el mapa esta vacio se dice encima. */
    const mapStatus = computed(() => {
      if (refreshing.value) return STATUS_REFRESHING;
      if (area.value && !canLoad.value) return 'Esta zona está fuera de CABA.';
      if (error.value) return error.value;
      if (neverLoaded.value) return 'Esta zona todavía no se cargó: hacelo desde Lista.';
      if (selectionNote.value) return selectionNote.value;
      return loaded.value && !loading.value && !pois.value.length
        ? 'No hay puntos de este tipo en la zona visible.'
        : '';
    });

    /* Un solo camino para los dos endpoints: cambia la URL y el texto del error, no el contrato
       (sobre {pois, fetchedAt}) ni el manejo de la carrera entre pedidos. */
    const requestPois = async (endpoint, failure) => {
      if (!canLoad.value) return;
      const isRefresh = endpoint === ENDPOINT_REFRESH;
      /* Una lectura no cancela una ingesta: abortar el refresh dejaria la zona a medio guardar.
         Si termina, su respuesta ya trae la lista. */
      if (!isRefresh && refreshing.value) return;
      const current = ++pending;
      /* Si se aprieta dos veces, la anterior no se espera: se aborta y manda la ultima. */
      if (controller) controller.abort();
      controller = new AbortController();
      const box = area.value;
      const query = selected.value;
      const param = (name, value) => '&' + name + '=' + encodeURIComponent(value);
      loading.value = true;
      refreshing.value = isRefresh;
      error.value = '';
      createdIds.clear();
      try {
        const response = await apiFetch(
          endpoint + '?' + query.key + '=' + encodeURIComponent(query.value) +
            param('south', box.south) + param('west', box.west) +
            param('north', box.north) + param('east', box.east),
          { signal: controller.signal }
        );
        const data = await response.json();
        if (current !== pending) return;
        pois.value = (data.pois || []).map((poi) =>
          ({ ...poi, savedPlaceId: poi.savedPlaceId || createdIds.get(keyOf(poi)) || null }));
        keepChosen();
        fetchedAt.value = data.fetchedAt || null;
        note.value = isRefresh && data.refreshed === false
          ? 'Esta zona se actualizó hace instantes: se usaron los puntos guardados.'
          : '';
        loaded.value = true;
      } catch (loadError) {
        if (current !== pending || loadError.name === 'AbortError') return;
        console.error(loadError);
        note.value = '';
        error.value = messageFor(loadError, failure);
      } finally {
        if (current === pending) {
          loading.value = false;
          refreshing.value = false;
        }
      }
    };

    /* Lo guardado de la zona visible: al entrar y en cada movimiento del mapa. */
    const readStored = () => requestPois(ENDPOINT_STORED, ERROR_STORED);
    /* El boton: Overpass + diff, y devuelve la misma lista ya actualizada. */
    const refreshZone = () => {
      refreshArea();
      requestPois(ENDPOINT_REFRESH, ERROR_REFRESH);
    };

    /* Mover el mapa ya no consulta Overpass: relee la base para la zona nueva. */
    const settleMove = debounce(() => {
      refreshArea();
      /* Cuenta los movimientos cerrados (inercia incluida): el E2E espera este numero para
         panear dos veces seguidas sin pisar la animacion anterior. */
      const { dataset } = map.getContainer();
      dataset.moves = (Number(dataset.moves) || 0) + 1;
      if (!zoneMoved) return;
      zoneMoved = false;
      if (area.value) opening = null;
      readStored();
    }, 120);
    const onMapMoved = () => {
      if (!ownMove) zoneMoved = true;
      settleMove();
    };
    const onUserMove = () => {
      ownMove = false;
    };

    /* Encuadrar necesita el tamaño real del mapa, que llega después de crearlo. */
    const frameOpening = () => {
      const { x, y } = map.getSize();
      if (!opening || !x || !y) return;
      const { south, west, north, east } = opening.bounds;
      map.fitBounds([[south, west], [north, east]],
        { padding: [24, 24], maxZoom: LOADED_MAX_ZOOM, animate: false });
    };

    /* Cambiar de tipo es otra lista: se relee (de la base) y el filtro viejo deja de tener
       sentido sobre puntos que ya no estan. */
    watch(selected, () => {
      search.value = '';
      refreshView();
      readStored();
    });

    onMounted(() => {
      map = createMap('map', zone);
      layer = createPoiLayer(map, selectMarker);
      map.on('dragstart zoomstart keydown', onUserMove);
      map.on('moveend zoomend', onMapMoved);
      /* Un mapa mas grande muestra mas zona, aunque el ultimo movimiento haya sido propio. */
      map.on('resize', () => {
        frameOpening();
        onUserMove();
        onMapMoved();
      });
      /* Mismo camino que un movimiento: si el mapa todavia mide 0 no hay area y no se pide
         nada; el invalidateSize de arriba dispara el moveend que sí la tiene. */
      frameOpening();
      onMapMoved();
      setInterval(() => {
        now.value = Date.now();
      }, CLOCK_TICK_MS);
    });

    return {
      queries,
      selected,
      pois,
      search,
      filtered,
      statusText,
      loadedAgo,
      neverLoaded,
      loadLabel,
      zoneLoaded,
      error,
      loading,
      refreshing,
      loaded,
      canLoad,
      keyOf,
      refreshZone,
      formUrl,
      savedUrl,
      selectedPoi,
      selectPoi,
      closePreview,
      tab,
      mapStatus,
      announcement,
      maxPlaces,
      placesLabel,
      chosen,
      selectable,
      allChosen,
      someChosen,
      hiddenChosen,
      selectionNote,
      clearNotes,
      toggleAll,
      canCreate,
      needsForm,
      creating,
      createOne,
      createChosen,
      createResult,
      createError,
      list,
      preview,
      previewTitle,
      createButton,
      resultNote,
      readableHours,
      orDash,
      coordinatesOf,
      categoryColor,
      categoryLabel
    };
  }
}).mount('#place-import-app');
