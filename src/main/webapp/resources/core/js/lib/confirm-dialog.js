/**
 * Pregunta antes de enviar un form cuya accion no tiene vuelta. El markup y el contrato del form
 * (data-confirm-*) estan en components/confirm-dialog.html.
 *
 * El foco arranca en "Cancelar" (autofocus) y Escape cancela; al cerrar, el <dialog> nativo lo
 * devuelve al boton de la fila.
 */

const dialog = document.getElementById('confirm-dialog');
const title = document.getElementById('confirm-dialog-title');
const message = document.getElementById('confirm-dialog-message');
const accept = document.getElementById('confirm-dialog-accept');
const cancel = document.getElementById('confirm-dialog-cancel');

let asking = null;

document.addEventListener('submit', (event) => {
  const { confirmTitle, confirmMessage, confirmAction } = event.target.dataset;
  if (!confirmTitle) return;
  event.preventDefault();
  asking = event.target;
  title.textContent = confirmTitle;
  message.textContent = confirmMessage;
  accept.textContent = confirmAction;
  dialog.showModal();
});

cancel.addEventListener('click', () => dialog.close());

/* form.submit() no vuelve a disparar el evento: el form sale sin preguntar otra vez. */
accept.addEventListener('click', () => {
  dialog.close();
  asking.submit();
});
