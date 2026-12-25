/**
 * [MARK] Toggle de "Guardados" para las vistas server-rendered.
 *
 * El fragmento components/bookmark-button.html sigue siendo un form POST: sin JavaScript el
 * navegador guarda o quita y recarga. Este modulo intercepta ese submit y usa el endpoint REST
 * (POST/DELETE /api/plans/{id}/bookmarks), que responde 204: no hay recarga y el icono, el
 * aria-pressed y las clases se actualizan en el lugar.
 *
 * Quitar no pregunta: se hace en el momento y el aviso ofrece "Deshacer". En Guardados del perfil
 * (data-bookmark-card) la tarjeta se va de la lista y "Deshacer" la devuelve a su lugar.
 */
import { ApiError, apiFetch } from './lib/api.js';

const REMOVED = 'Plan quitado de Guardados.';
const GENERIC_ERROR = 'No se pudo actualizar Guardados. Intentá de nuevo.';
const GONE_ERROR = 'No se pudo guardar: el plan ya no está disponible.';

function labelFor(bookmarked) {
  return bookmarked ? 'Quitar de Guardados' : 'Guardar en Guardados';
}

function messageFor(error) {
  if (error.status === 401) return error.message;
  if (error.status === 404) return GONE_ERROR;
  return GENERIC_ERROR;
}

function hideAlert() {
  document.getElementById('bookmark-alert')?.classList.add('hidden');
}

function showAlert(message) {
  const alert = document.getElementById('bookmark-alert');
  const text = document.getElementById('bookmark-alert-message');
  if (!alert || !text) return;
  text.textContent = message;
  alert.classList.remove('hidden');
}

/** Pinta el estado final en el boton y deja el form coherente si el JS se desactiva despues. */
function paint(button, bookmarked) {
  const planId = button.dataset.planId;
  const label = labelFor(bookmarked);

  button.dataset.bookmarked = String(bookmarked);
  // El color sale de .cover-action[aria-pressed] en brand.css.
  button.setAttribute('aria-pressed', String(bookmarked));
  button.setAttribute('aria-label', label);
  button.setAttribute('title', label);
  button
    .querySelector('[data-bookmark-icon="filled"]')
    ?.classList.toggle('hidden', !bookmarked);
  button
    .querySelector('[data-bookmark-icon="outline"]')
    ?.classList.toggle('hidden', bookmarked);

  const srOnly = button.querySelector('.sr-only');
  if (srOnly) srOnly.textContent = label;

  const form = button.closest('form');
  if (!form || !planId) return;
  form.action = bookmarked
    ? `/bookmarks/${planId}/remove`
    : `/bookmarks/${planId}`;
}

/** Las tarjetas muestran cuantas personas guardaron el plan; con cero no hay cifra. */
function addToCount(button, delta) {
  if (!button.closest('.plan-card')) return;
  const current = button.querySelector('[data-bookmark-count]');
  const total = Number(current?.textContent ?? 0) + delta;
  if (total <= 0) {
    current?.remove();
    return;
  }
  const count = current ?? document.createElement('span');
  count.textContent = String(total);
  if (current) return;
  count.dataset.bookmarkCount = 'true';
  count.className = 'text-xs font-semibold tabular-nums';
  button.querySelector('.sr-only').before(count);
}

async function save(planId, saving) {
  const response = await apiFetch(`/api/plans/${planId}/bookmarks`, {
    method: saving ? 'POST' : 'DELETE'
  });
  if (response.status !== 204) {
    throw new ApiError(`La operación falló (${response.status}).`, response.status);
  }
}

function isBusy(button) {
  return button.getAttribute('aria-busy') === 'true';
}

function fail(error) {
  showAlert(messageFor(error));
  if (error.status === 401) {
    window.setTimeout(() => window.location.assign('/auth/login'), 1200);
  }
}

async function toggle(button) {
  const planId = button.dataset.planId;
  if (!planId) return;

  const removing = button.dataset.bookmarked === 'true';

  // Optimista: el estado se pinta antes de la respuesta. Mientras tanto el boton no atiende otro
  // click, para no mandar dos POST/DELETE contradictorios; `disabled` ademas le sacaria el foco.
  hideAlert();
  button.setAttribute('aria-busy', 'true');
  paint(button, !removing);
  addToCount(button, removing ? -1 : 1);

  try {
    await save(planId, !removing);
    if (removing) {
      window.planitToast(REMOVED, {
        label: 'Deshacer',
        run: () => {
          button.focus();
          if (button.dataset.bookmarked === 'false' && !isBusy(button)) toggle(button);
        },
        onClose: () => button.focus()
      });
    }
  } catch (error) {
    // El estado optimista no se sostiene: se vuelve al anterior y el toast explica por que.
    paint(button, removing);
    addToCount(button, removing ? 1 : -1);
    fail(error);
  } finally {
    button.removeAttribute('aria-busy');
  }
}

/** Muestra u oculta la tarjeta; el estado vacio aparece cuando no queda ninguna a la vista. */
function showCard(card, visible) {
  card.hidden = !visible;
  document.querySelector('[data-bookmarks-empty]').hidden =
    card.parentElement.querySelector('.plan-card:not([hidden])') !== null;
}

async function removeCard(form) {
  const card = form.closest('.plan-card');
  const button = form.querySelector('button');
  const planId = form.dataset.bookmarkCard;
  const focusTitle = () => document.querySelector('#bookmarks h2').focus();

  // Optimista, como el toggle. "Deshacer" espera a que la baja termine: si no, podria llegar antes.
  hideAlert();
  showCard(card, false);
  const removal = save(planId, false);
  const undo = window.planitToast(REMOVED, {
    label: 'Deshacer',
    run: async () => {
      button.setAttribute('aria-busy', 'true');
      showCard(card, true);
      button.focus();
      // Si la baja fallo ya se aviso abajo, y volver a guardar no cambia nada.
      await removal.catch(() => {});
      try {
        await save(planId, true);
      } catch (error) {
        showCard(card, false);
        focusTitle();
        fail(error);
      } finally {
        button.removeAttribute('aria-busy');
      }
    },
    onClose: focusTitle
  });
  // El boton que tenia el foco se fue con la tarjeta.
  undo.focus();

  try {
    await removal;
  } catch (error) {
    undo.closest('.planit-toast')?.remove();
    showCard(card, true);
    button.focus();
    fail(error);
  }
}

function onSubmit(event) {
  const form = event.target;
  if (!(form instanceof HTMLFormElement)) return;

  if (form.dataset.bookmarkCard) {
    event.preventDefault();
    if (!isBusy(form.querySelector('button'))) removeCard(form);
    return;
  }

  const button = form.querySelector('[data-bookmark-toggle]');
  if (!button) return;

  event.preventDefault();
  if (!isBusy(button)) toggle(button);
}

document.addEventListener('submit', onSubmit);
document.addEventListener('click', (event) => {
  if (event.target.closest('[data-bookmark-alert-close]')) hideAlert();
});
