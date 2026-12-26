/**
 * [NOTIF] La bandeja sin recargar: marcar, abrir un grupo, borrar y cambiar de página.
 *
 * Borrar pregunta antes, una fila o un grupo: no hay forma de traer de vuelta lo borrado.
 *
 * Cada form de la bandeja lleva `data-in-place` con su acción y sin JavaScript postea como
 * cualquier form. Marcar toca solo la fila; borrar pide de nuevo el fragmento de la página, porque
 * entra una fila de la siguiente y un grupo puede cambiar de nombre o dejar de serlo.
 */
import { apiFetch, fetchFragment } from '../lib/api.js';

const API = '/api/notifications';
const ACTIONS = {
  'read': {
    send: (ids) => apiFetch(`${API}/read?ids=${ids}`, { method: 'POST' }),
    error: 'No se pudo marcar como leída. Intentá de nuevo.',
    groupError: 'No se pudo marcar el grupo como leído. Cerralo y volvé a abrirlo.'
  },
  'read-all': {
    send: () => apiFetch(`${API}/read-all`, { method: 'POST' }),
    error: 'No se pudieron marcar como leídas. Intentá de nuevo.'
  },
  'delete': {
    send: (ids) => apiFetch(`${API}?ids=${ids}`, { method: 'DELETE' }),
    error: 'No se pudo eliminar. Intentá de nuevo.',
    refresh: true
  },
  'delete-read': {
    send: () => apiFetch(`${API}/read`, { method: 'DELETE' }),
    error: 'No se pudieron borrar las leídas. Intentá de nuevo.',
    refresh: true
  }
};

const section = document.getElementById('notifications-section');
const title = document.getElementById('notifications-title');
const summary = document.getElementById('notifications-summary');
const dialog = document.getElementById('confirm-dialog');

const feed = () => document.getElementById('notifications-feed');
const rowsIn = (root) => [...root.querySelectorAll('[data-notification-id]')];
const rowOf = (id) => section.querySelector(`[data-notification-id="${id}"]`);
const idOf = (row) => row.dataset.notificationId;

/* De a una: dos borrados seguidos no pueden pintar la bandeja en el orden equivocado. */
let last = Promise.resolve();
const inOrder = (task) => { last = last.then(task); };

function focusOn(target) {
  if (!target.matches('summary')) target.tabIndex = -1;
  target.focus();
}

function countLabel(badge, unread) {
  const [name] = badge.getAttribute('aria-label').split(',');
  if (unread === 0) return name;
  // La campana ya se llama "Notificaciones"; el botón del menú tiene que decir de qué habla.
  const noun = badge.id === 'navbar-notifications' ? '' : ` ${unread === 1 ? 'notificación' : 'notificaciones'}`;
  return `${name}, ${unread}${noun} sin leer`;
}

function paintCounts({ unread, read }) {
  document.querySelectorAll('[data-notifications-count]').forEach((badge) => {
    badge.dataset.notificationsCount = unread;
    badge.setAttribute('aria-label', countLabel(badge, unread));
  });
  const inMenu = document.getElementById('menu-notifications-count');
  if (inMenu) {
    inMenu.textContent = unread;
    inMenu.hidden = unread === 0;
  }
  summary.textContent = unread > 0 ? `${unread} sin leer` : 'Todo al día';
  summary.classList.toggle('text-primary', unread > 0);
  summary.classList.toggle('font-medium', unread > 0);
  summary.classList.toggle('text-gray-600', unread === 0);
  document.querySelector('[data-in-place="read-all"]').hidden = unread === 0;
  document.querySelector('[data-in-place="delete-read"]').hidden = read === 0;
}

/* Un grupo se marca entero, así que alcanza con pintar la tarjeta. */
function paintRead(ids) {
  ids.map(rowOf).filter(Boolean).forEach((row) => {
    row.dataset.read = 'true';
    const tile = row.closest('.notification-row');
    tile.classList.replace('notification-row--unread', 'notification-row--read');
    tile.querySelectorAll('.notification-dot, [data-in-place="read"]').forEach((node) => node.remove());
  });
}

/* Los ids desde la fila con foco hacia abajo y después hacia arriba: el primero que siga estando
   en la bandeja nueva es la fila más cercana. */
function nearestFirst(focused) {
  const rows = rowsIn(feed());
  const own = focused.closest('[data-notification-id]') ?? focused.closest('.notification-row');
  const at = rows.findIndex((row) => own?.contains(row));
  return at < 0 ? [] : [...rows.slice(at), ...rows.slice(0, at).reverse()].map(idOf);
}

async function loadFeed(page) {
  const html = await fetchFragment(`${window.location.pathname}?page=${page}&partial=1`);
  const next = new DOMParser().parseFromString(html, 'text/html').getElementById('notifications-feed');
  // La sesión venció: la respuesta es la pantalla de login.
  if (!next) throw new Error('La respuesta no trae la bandeja.');

  // La pregunta abierta es sobre un grupo de esta bandeja: se reemplaza después de contestarla.
  if (dialog.open) await new Promise((done) => dialog.addEventListener('close', done, { once: true }));

  const focused = feed().contains(document.activeElement) ? document.activeElement : null;
  const candidates = focused ? nearestFirst(focused) : [];
  const open = [...feed().querySelectorAll('details[open]')].flatMap(rowsIn).map(idOf);
  feed().replaceWith(next);
  open.forEach((id) => rowOf(id)?.closest('details')?.setAttribute('open', ''));
  history.replaceState(null, '', `?page=${next.dataset.page}`);

  if (!focused) return;
  const nearest = candidates.map(rowOf).find(Boolean);
  const group = nearest?.closest('details:not([open])');
  focusOn(group ? group.querySelector('summary') : nearest ?? title);
}

async function perform(form) {
  if (form.getAttribute('aria-busy') === 'true') return;
  const action = ACTIONS[form.dataset.inPlace];
  const row = form.closest('[data-notification-id]');
  const ids = (row ? [row] : rowsIn(form.closest('.notification-row') ?? feed())).map(idOf);
  const button = form.querySelector('button');
  form.setAttribute('aria-busy', 'true');
  button?.setAttribute('aria-disabled', 'true');

  inOrder(async () => {
    try {
      const counts = await (await action.send(ids)).json();
      const hadFocus = form.contains(document.activeElement);
      paintCounts(counts);
      if (action.refresh) await loadFeed(feed().dataset.page).catch(() => window.location.reload());
      else paintRead(ids);
      // El botón usado ya no está: el foco sigue en su fila, o en el título si era de la cabecera.
      if (hadFocus && form.hidden) focusOn(title);
      else if (hadFocus && !action.refresh) focusOn(row);
    } catch (failure) {
      const error = (!row && action.groupError) || action.error;
      window.planitToast(failure.status === 401 ? failure.message : error);
    } finally {
      form.removeAttribute('aria-busy');
      button?.removeAttribute('aria-disabled');
    }
  });
}

/* La pregunta por una fila dice cuál: el mismo texto que se lee en ella, un renglón por oración. */
function describeRow({ target: form }) {
  const row = form.closest('[data-notification-id]');
  if (!row || !form.dataset.confirmTitle) return;
  const lines = row.querySelector('p').innerText.trim().split(/\s*\n\s*/);
  form.dataset.confirmMessage = lines.map((line) => line.replace(/\.?$/, '.')).join(' ');
}
section.addEventListener('submit', describeRow, true);

function onSubmit(event) {
  const form = event.target;
  if (!form.matches('[data-in-place]')) return;
  // Lo que pregunta antes llega después, como `confirmed` (lib/confirm-dialog.js).
  if (event.type === 'submit' && form.dataset.confirmTitle) return;
  event.preventDefault();
  perform(form);
}
document.addEventListener('submit', onSubmit);
document.addEventListener('confirmed', onSubmit);

/* Abrir un grupo lo marca, se abra como se abra. `toggle` no burbujea: se escucha al bajar. */
function readIfOpen(details) {
  const form = details.open && details.querySelector('[data-in-place="read"]');
  if (form) perform(form);
}
section.addEventListener('toggle', (event) => readIfOpen(event.target), true);
section.querySelectorAll('details').forEach(readIfOpen);

section.addEventListener('click', (event) => {
  const link = event.target.closest('#notifications-prev, #notifications-next');
  if (!link) return;
  event.preventDefault();
  inOrder(async () => {
    try {
      await loadFeed(new URL(link.href).searchParams.get('page'));
      feed().scrollIntoView({ behavior: 'smooth', block: 'start' });
    } catch {
      window.location.href = link.href;
    }
  });
});
