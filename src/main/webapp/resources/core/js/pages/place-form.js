/**
 * Alta y edicion de un lugar (pages/admin/place-form.html): los campos llegan por data-*, el mapa
 * escribe la latitud y la longitud, y un punto imposible se avisa al lado del campo antes de
 * enviar. La regla la decide el servidor (EditPlaceRequest); aca se repite para no esperar la
 * vuelta. `Vue` y `L` son globales de los scripts que la página carga antes.
 */
import { createMap } from '../lib/map-picker.js';
import t from '../texts/places.js';

const { createApp, ref, reactive, watch, onMounted } = Vue;

const CITY_ZOOM = 13;
const PLACE_ZOOM = 16;
/* Mientras se escribe "-34.6", el "-3" del medio ya es un punto valido y lejano. */
const TYPING_PAUSE_MS = 400;

const COORDINATES = {
  latitude: {
    limit: 90,
    missing: t.latitudeMissing,
    range: t.latitudeRange
  },
  longitude: {
    limit: 180,
    missing: t.longitudeMissing,
    range: t.longitudeRange
  }
};

/* Con coma o con punto decimal, igual que CoordinateEditor en el servidor. */
const toNumber = (text) => Number(text.trim().replace(',', '.'));

const problemOf = (key, text) => {
  if (text.trim() === '') return COORDINATES[key].missing;
  const value = toNumber(text);
  if (!Number.isFinite(value)) return t.notANumber;
  return Math.abs(value) > COORDINATES[key].limit ? COORDINATES[key].range : '';
};

createApp({
  setup() {
    const data = document.getElementById('place-form-app').dataset;
    const field = (key) => ref(data[key] || '');
    const loading = ref(false);
    const form = ref(null);
    const position = { latitude: field('latitude'), longitude: field('longitude') };
    const errors = reactive({ latitude: '', longitude: '' });
    const city = field('city');
    /* El nombre de la ciudad elegida, si el punto queda fuera de ella. */
    const outsideArea = ref('');

    const check = (key) => {
      errors[key] = problemOf(key, position[key].value);
    };

    /* Lo que ya venia cargado se revisa al abrir; lo que se escribe, al enviar. Al salir del campo
       no: el mensaje corre el boton mientras se lo aprieta y el click se pierde. */
    Object.keys(position).forEach((key) => {
      if (position[key].value) check(key);
      errors[key] = data[key + 'Error'] || errors[key];
    });

    const point = () => {
      const { latitude, longitude } = position;
      if (problemOf('latitude', latitude.value) || problemOf('longitude', longitude.value)) return null;
      return [toNumber(latitude.value), toNumber(longitude.value)];
    };

    /* La opción elegida trae los bordes y el centro de su ciudad. */
    const cityOption = () => document.querySelector(`#city option[value="${city.value}"]`);

    const checkArea = () => {
      const [lat, lng] = point() || [];
      const { dataset: area, textContent: name } = cityOption();
      const outside = lat !== undefined && (
        lat < Number(area.south) || lat > Number(area.north) ||
        lng < Number(area.west) || lng > Number(area.east));
      outsideArea.value = outside ? name : '';
    };
    let typing = null;
    watch([position.latitude, position.longitude], () => {
      clearTimeout(typing);
      typing = setTimeout(checkArea, TYPING_PAUSE_MS);
    });

    const submit = () => {
      if (loading.value) return;
      Object.keys(position).forEach(check);
      const rejected = Object.keys(position).find((key) => errors[key]);
      if (rejected) {
        document.getElementById(rejected).focus();
        return;
      }
      loading.value = true;
      form.value.submit();
    };

    // De una sola direccion: el mapa escribe lat/long; tipearlas no mueve el marcador.
    onMounted(() => {
      checkArea();
      const cityCenter = () => {
        const { centerLatitude, centerLongitude } = cityOption().dataset;
        return [Number(centerLatitude), Number(centerLongitude)];
      };
      const start = point();
      const map = createMap('place-map', {
        center: start || cityCenter(),
        zoom: start ? PLACE_ZOOM : CITY_ZOOM
      });
      let marker = null;
      const dropPin = (place) => {
        if (marker) {
          marker.setLatLng(place);
          return;
        }
        marker = L.marker(place, { draggable: true }).addTo(map);
        marker.on('dragend', () => movePin(marker.getLatLng()));
      };
      const movePin = (place) => {
        // El mapa da la vuelta al mundo y sigue contando: wrap() devuelve la longitud a su rango.
        const { lat, lng } = place.wrap();
        position.latitude.value = lat.toFixed(6);
        position.longitude.value = lng.toFixed(6);
        errors.latitude = '';
        errors.longitude = '';
        dropPin(place);
      };
      // El pin del pre-llenado se planta sin tocar los inputs: el valor tipeado o el query
      // param se muestran tal cual llegaron.
      if (start) dropPin(start);
      map.on('click', (event) => movePin(event.latlng));
      watch(city, () => {
        checkArea();
        if (!marker) map.setView(cityCenter(), CITY_ZOOM);
      });
    });

    return {
      t, city, name: field('name'), category: field('category'), description: field('description'),
      address: field('address'), imageUrl: field('imageUrl'), openingHours: field('openingHours'),
      phone: field('phone'), website: field('website'), error: field('error'),
      defaultDurationMinutes: field('defaultDurationMinutes'),
      latitude: position.latitude, longitude: position.longitude,
      errors, outsideArea, loading, form, submit
    };
  }
}).mount('#place-form-app');
