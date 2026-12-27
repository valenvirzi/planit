/**
 * El editor del perfil propio: el selector de avatar (components/avatar-picker.html) y la pregunta
 * antes de salir con cambios sin guardar.
 *
 * El valor que viaja es el campo oculto. El campo visible es solo para una URL propia: elegir una
 * opcion de la galeria lo vacia, y escribir en el pisa la seleccion.
 */

import { keepForm } from '../lib/kept-form.js';

const form = document.getElementById('profile-form');
const avatar = document.getElementById('avatarUrl');
const customUrl = document.getElementById('avatarUrlText');
const preview = document.getElementById('avatar-preview-img');
const choices = form.querySelectorAll('.avatar-choice');

/* Una foto que no carga se oculta sola (onerror en la vista): la siguiente se vuelve a mostrar. */
const showPreview = (value) => {
  const renderable = value.startsWith('https://') || value.startsWith('/images/avatars/');
  if (renderable) preview.src = value;
  else preview.removeAttribute('src');
  preview.hidden = !renderable;
};

const choose = (value) => {
  avatar.value = value;
  choices.forEach((choice) =>
    choice.setAttribute('aria-pressed', String(choice.dataset.avatarValue === value)));
  showPreview(value);
};

choices.forEach((choice) => choice.addEventListener('click', () => {
  customUrl.value = '';
  choose(choice.dataset.avatarValue);
}));
customUrl.addEventListener('input', () => choose(customUrl.value));

/* Se compara con lo guardado y no con lo que trajo la pagina: un form que vuelve con errores
   tambien tiene cambios sin guardar. */
const fields = [document.getElementById('firstName'), document.getElementById('lastName'), avatar];
const isDirty = () => fields.some((field) => field.value !== (field.dataset.saved ?? ''));

let saving = false;
form.addEventListener('submit', () => { saving = true; });
window.addEventListener('beforeunload', (event) => {
  if (!saving && isDirty()) event.preventDefault();
  saving = false;
});

/* El campo oculto no se guarda solo: lo que se repone es la eleccion, y con ella la vista previa. */
keepForm(form, {
  save: () => avatar.value,
  restore: (value) => {
    if (value === avatar.value) return false;
    customUrl.value = [...choices].some((choice) => choice.dataset.avatarValue === value) ? '' : value;
    choose(value);
    return true;
  }
});
