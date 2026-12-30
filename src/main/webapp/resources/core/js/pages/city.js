/**
 * "Usar mi ubicación": elige la ciudad más cercana. La cuenta se hace acá para que las coordenadas no
 * salgan del navegador; lo único que llega al servidor es el link de la ciudad, como si se la hubiera
 * tocado en la lista. El permiso se pide recién al apretar el botón.
 */
import { distanceKm } from '../lib/plan-schedule.js';
import t from '../texts/city.js';

const button = document.querySelector('[data-locate]');
const status = document.querySelector('[data-locate-status]');
const cities = [...document.querySelectorAll('[data-city]')];

const PERMISSION_DENIED = 1;
const OPTIONS = { timeout: 10000, maximumAge: 600000 };

const pointOf = ({ dataset }) =>
  ({ latitude: Number(dataset.latitude), longitude: Number(dataset.longitude) });

const nearestTo = (point) => cities
  .map((link) => ({ link, distance: distanceKm(point, pointOf(link)) }))
  .reduce((best, city) => (city.distance < best.distance ? city : best))
  .link;

function stay({ code } = {}) {
  button.disabled = false;
  const explain = code === PERMISSION_DENIED ? t.denied : t.failed;
  status.textContent = explain(button.dataset.current);
  button.focus();
}

button.addEventListener('click', () => {
  if (!navigator.geolocation) {
    stay();
    return;
  }
  button.disabled = true;
  status.textContent = t.locating;
  navigator.geolocation.getCurrentPosition(
    ({ coords }) => window.location.assign(nearestTo(coords).href),
    stay,
    OPTIONS
  );
});

button.closest('[data-locate-box]').hidden = false;
