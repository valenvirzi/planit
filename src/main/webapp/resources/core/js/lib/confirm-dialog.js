/**
 * Pregunta antes de enviar un form cuya accion no tiene vuelta. El markup y el contrato del form
 * (data-confirm-*) estan en components/confirm-dialog.html.
 *
 * El foco arranca en "Cancelar" (autofocus) y Escape cancela; al cerrar, el <dialog> nativo lo
 * devuelve al boton de la fila. Si la pregunta admite un motivo, el foco arranca en ese campo: queda
 * antes que los botones y ahi Enter no confirma nada.
 */

const dialog = document.getElementById('confirm-dialog');
const title = document.getElementById('confirm-dialog-title');
const message = document.getElementById('confirm-dialog-message');
const reasonField = document.getElementById('confirm-dialog-reason-field');
const reasonLabel = document.getElementById('confirm-dialog-reason-label');
const reasonHint = document.getElementById('confirm-dialog-reason-hint');
const reason = document.getElementById('confirm-dialog-reason');
const accept = document.getElementById('confirm-dialog-accept');
const cancel = document.getElementById('confirm-dialog-cancel');

let asking = null;

document.addEventListener('submit', (event) => {
  const { confirmTitle, confirmMessage, confirmAction, confirmReason, confirmReasonHint } =
    event.target.dataset;
  if (!confirmTitle) return;
  event.preventDefault();
  asking = event.target;
  title.textContent = confirmTitle;
  message.textContent = confirmMessage;
  accept.textContent = confirmAction;
  reasonField.hidden = !confirmReason;
  reasonLabel.textContent = confirmReason ?? '';
  reasonHint.textContent = confirmReasonHint ?? '';
  reason.value = '';
  dialog.showModal();
  if (confirmReason) reason.focus();
});

cancel.addEventListener('click', () => dialog.close());

/* form.submit() no vuelve a disparar el evento: el form sale sin preguntar otra vez. Una vista que
   resuelve la acción sin recargar escucha `confirmed` y lo cancela, como haría con un submit. */
accept.addEventListener('click', () => {
  dialog.close();
  if (asking.dataset.confirmReason) asking.elements.reason.value = reason.value;
  const confirmed = new CustomEvent('confirmed', { bubbles: true, cancelable: true });
  if (asking.dispatchEvent(confirmed)) asking.submit();
});
