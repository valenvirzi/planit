/**
 * [STD] AC-22 en Mis planes: compartir un plan privado dice antes qué va a necesitar quien reciba el
 * link. share-plan.js avisa con el evento `share-plan`; acá se cancela y se comparte desde el clic
 * en el diálogo, que es el gesto que piden el menú del sistema y el portapapeles.
 */
import { submitOnce } from '../lib/submit-once.js';

const dialog = document.getElementById('private-share-dialog');
const accept = document.getElementById('private-share-accept');
let share = null;

accept.textContent = navigator.share ? 'Compartir igual' : 'Copiar igual';

document.addEventListener('share-plan', (event) => {
  if (!('privatePlan' in event.target.dataset)) return;
  event.preventDefault();
  share = event.detail.share;
  dialog.showModal();
});

// Se cierra antes de compartir: detrás del diálogo nada se puede seleccionar para copiar.
accept.addEventListener('click', () => {
  dialog.close();
  share();
});

document.getElementById('private-share-cancel').addEventListener('click', () => dialog.close());

submitOnce();
