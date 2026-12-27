/**
 * Alta y edicion de un lugar (pages/admin/place-form.html): los campos llegan por data-*, el mapa
 * escribe la latitud y la longitud, y un punto imposible se avisa al lado del campo antes de
 * enviar. La regla la decide el servidor (EditPlaceRequest); aca se repite para no esperar la
 * vuelta. `Vue` y `L` son globales de los scripts que la página carga antes.
 */
import { createMap } from '../lib/map-picker.js';

const { createApp, ref, reactive, watch, onMounted } = Vue;

const BUENOS_AIRES = [-34.6037, -58.3816];
const CITY_ZOOM = 13;
const PLACE_ZOOM = 16;
/* Mientras se escribe "-34.6", el "-3" del medio ya es un punto valido y lejano. */
const TYPING_PAUSE_MS = 400;

const NOT_A_NUMBER = 'Ingresá un número válido.';
const COORDINATES = {
  latitude: {
    limit: 90,
    missing: 'Escribí la latitud o marcá el punto en el mapa.',
    range: 'La latitud va de -90 a 90.'
  },
  longitude: {
    limit: 180,
    missing: 'Escribí la longitud o marcá el punto en el mapa.',
    range: 'La longitud va de -180 a 180.'
  }
};

/* Con coma o con punto decimal, igual que CoordinateEditor en el servidor. */
const toNumber = (text) => Number(text.trim().replace(',', '.'));

const problemOf = (key, text) => {
  if (text.trim() === '') return COORDINATES[key].missing;
  const value = toNumber(text);
  if (!Number.isFinite(value)) return NOT_A_NUMBER;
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
    const outsideArea = ref(false);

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

    const checkArea = () => {
      const [lat, lng] = point() || [];
      outsideArea.value = lat !== undefined && (
        lat < Number(data.south) || lat > Number(data.north) ||
        lng < Number(data.west) || lng > Number(data.east));
    };
    checkArea();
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
      const start = point();
      const map = createMap('place-map', {
        center: start || BUENOS_AIRES,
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
    });

    return {
      name: field('name'), category: field('category'), description: field('description'),
      address: field('address'), imageUrl: field('imageUrl'), openingHours: field('openingHours'),
      phone: field('phone'), website: field('website'), error: field('error'),
      defaultDurationMinutes: field('defaultDurationMinutes'),
      latitude: position.latitude, longitude: position.longitude,
      errors, outsideArea, loading, form, submit
    };
  }
}).mount('#place-form-app');
