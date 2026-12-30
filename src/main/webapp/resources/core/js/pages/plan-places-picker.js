/**
 * Picker de lugares del ABM de planes: el mapa del catalogo guardado (tabla places) con los
 * filtros de categoria y nombre del importador. Muestra solo lo que esta dentro de la zona
 * visible del mapa y deja afuera lo que el plan ya tiene.
 *
 * Dos modos, decididos por el data-mode del root:
 * - edit: "Agregar al plan" postea el form del fragmento (POST /admin/plans/{id}/places/add).
 * - create: el alta es un wizard sin Vue (pages/plan-create.js). El picker avisa con el evento
 *   plan-places:add y recibe el draft completo en plan-places:changed para no ofrecer lo ya
 *   elegido.
 *
 * Los datos salen de /api/places (el catalogo que ya usa /explore); el recorte por zona es local.
 * `Vue` es global del script que la página carga antes. El mapa y la busqueda sin acentos viven en lib/map-picker.js.
 */
import { apiFetch } from '../lib/api.js';
import { categoryColor } from '../lib/category-colors.js';
import { categoryLabel } from '../lib/category-labels.js';
import {
  coordinatesOf,
  createMap,
  drawPoiMarkers,
  hasCoordinates,
  normalizeName,
  orDash
} from '../lib/map-picker.js';
import { readableHours } from '../lib/opening-hours.js';
import t from '../texts/plan-form.js';

const { createApp, ref, computed, watch, nextTick, onMounted } = Vue;

const ENDPOINT_PLACES = '/api/places';
const EVENT_ADD = 'plan-places:add';
const EVENT_CHANGED = 'plan-places:changed';

const CITY_ZOOM = 13;

/* Un degenerate (getBounds con esquinas coincidentes) pasa mientras el mapa mide 0: no hay zona
   hasta que Leaflet vea un tamaño real. Mismo criterio que el importador. */
const boundsOf = (map) => {
  const bounds = map.getBounds();
  if (bounds.getNorth() <= bounds.getSouth() || bounds.getEast() <= bounds.getWest()) return null;
  return {
    south: bounds.getSouth(),
    west: bounds.getWest(),
    north: bounds.getNorth(),
    east: bounds.getEast()
  };
};

const insideBox = (place, box) =>
  !!box &&
  hasCoordinates(place) &&
  place.latitude >= box.south &&
  place.latitude <= box.north &&
  place.longitude >= box.west &&
  place.longitude <= box.east;

const centerOf = ({ dataset }) => [Number(dataset.latitude), Number(dataset.longitude)];

const parseIds = (raw) => (raw ? raw.split(',').filter((id) => id.trim() !== '') : []);

createApp({
  setup() {
    const root = document.getElementById('plan-places-picker');
    const isEdit = root.dataset.mode === 'edit';

    const places = ref([]);
    const loading = ref(true);
    const error = ref('');
    const search = ref('');
    /* Categorias elegidas; lista vacia = todas. */
    const chosen = ref([]);
    /* Lugares ya en el plan (edit) o en el draft (create): no se ofrecen. */
    const excluded = ref(parseIds(root.dataset.excluded));
    const selected = ref(null);
    /* Zona visible como bordes numericos; null hasta que el mapa mide algo. */
    const area = ref(null);
    const addPlaceId = ref(null);
    const addForm = ref(null);

    let map = null;
    let markers = [];

    const categories = computed(() =>
      [...new Set(places.value.map((place) => place.category))].sort()
    );

    /* Lugares que coinciden con la zona y los filtros, incluyendo los que ya están en el plan. */
    const matchingInArea = computed(() => {
      const term = normalizeName(search.value.trim());
      return places.value.filter(
        (place) =>
          insideBox(place, area.value) &&
          (chosen.value.length === 0 || chosen.value.includes(place.category)) &&
          (!term || normalizeName(place.name).includes(term))
      );
    });

    /* Lo que el usuario puede elegir ahora: dentro de la zona, con el filtro, sin lo ya agregado. */
    const results = computed(() =>
      matchingInArea.value.filter((place) => !excluded.value.includes(String(place.id)))
    );

    const statusText = computed(() => {
      if (loading.value) return t.pickerLoading;
      if (!area.value) return t.pickerMoveMap;
      if (results.value.length === 0) {
        return matchingInArea.value.length > 0 ? t.pickerAllAdded : t.pickerEmpty;
      }
      return t.pickerCount(results.value.length);
    });

    const isChosen = (category) => chosen.value.includes(category);

    const toggleCategory = (category) => {
      chosen.value = isChosen(category)
        ? chosen.value.filter((item) => item !== category)
        : [...chosen.value, category];
    };

    const drawMarkers = () => {
      markers = drawPoiMarkers(map, markers, results.value, selectPlace);
    };

    watch(results, drawMarkers);

    /* Si el elegido deja de estar en la lista (zona, filtro o alta) el panel se cierra. */
    watch(results, () => {
      if (selected.value && !results.value.includes(selected.value)) selected.value = null;
    });

    function selectPlace(place) {
      selected.value = place;
    }

    const closePreview = () => {
      selected.value = null;
    };

    const addPlace = async (place) => {
      if (!isEdit) {
        window.dispatchEvent(new CustomEvent(EVENT_ADD, { detail: place }));
        selected.value = null;
        return;
      }
      addPlaceId.value = place.id;
      await nextTick();
      // requestSubmit y no submit: la pagina de edicion escucha el envio para conservar lo que
      // quedo sin guardar en los otros forms.
      addForm.value.requestSubmit();
    };

    const refreshArea = () => {
      area.value = boundsOf(map);
    };

    const loadPlaces = async () => {
      try {
        const response = await apiFetch(ENDPOINT_PLACES);
        places.value = await response.json();
      } catch (loadError) {
        console.error(loadError);
        error.value = loadError.status === 401 ? loadError.message : t.pickerLoadError;
      } finally {
        loading.value = false;
      }
    };

    onMounted(() => {
      map = createMap('plan-places-map', { center: centerOf(root), zoom: CITY_ZOOM });
      /* 'resize' cubre el mapa que nace oculto: al mostrarse el paso 2 cambia el tamaño sin
         mover el centro, y ese cambio no dispara moveend. */
      map.on('moveend zoomend resize', refreshArea);
      refreshArea();
      loadPlaces();
      /* En el alta, elegir otra ciudad en el paso 1 lleva el mapa a ella. */
      if (!isEdit) {
        document.getElementById('city').addEventListener('change', ({ target }) =>
          map.setView(centerOf(target.selectedOptions[0]), CITY_ZOOM, { animate: false }));
      }
      /* El draft del alta cambia desde el wizard: el picker deja de ofrecer lo ya elegido. */
      window.addEventListener(EVENT_CHANGED, (event) => {
        excluded.value = event.detail.map(String);
      });
    });

    return {
      isEdit,
      results,
      categories,
      categoryLabel,
      chosen,
      isChosen,
      toggleCategory,
      search,
      statusText,
      error,
      selected,
      selectPlace,
      closePreview,
      addPlace,
      addPlaceId,
      addForm,
      categoryColor,
      coordinatesOf,
      readableHours,
      orDash
    };
  }
}).mount('#plan-places-picker');
