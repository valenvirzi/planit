/**
 * Las reglas de una contraseña nueva, revisadas antes de enviar. El servidor las revisa igual, pero al
 * volver las contraseñas llegan vacías y hay que escribir todo otra vez.
 *
 * El form lleva data-password-form. Un campo con data-min-length y data-too-short pide ese largo; uno
 * con data-matches (el name del otro) y data-mismatch tiene que repetirlo. El mensaje va en el
 * elemento `${id}-error`, que está siempre y al que el campo apunta con aria-describedby.
 */

const form = document.querySelector('form[data-password-form]');
const button = form.querySelector('[type="submit"]');
const fields = [...form.querySelectorAll('[data-min-length], [data-matches]')];
const errorOf = (field) => document.getElementById(`${field.id}-error`);

const problemWith = (field) => {
  const { minLength, tooShort, matches, mismatch } = field.dataset;
  if (minLength && field.value.length < Number(minLength)) return tooShort;
  if (matches && field.value !== form.elements[matches].value) return mismatch;
  return '';
};

const show = (field, problem) => {
  errorOf(field).textContent = problem;
  errorOf(field).hidden = !problem;
  field.setAttribute('aria-invalid', String(Boolean(problem)));
};

form.addEventListener('submit', (event) => {
  fields.forEach((field) => show(field, problemWith(field)));
  const wrong = fields.find(problemWith);
  if (wrong) {
    event.preventDefault();
    wrong.focus();
    return;
  }
  // Un segundo envío chocaría con el primero y taparía que salió bien.
  button.disabled = true;
});
window.addEventListener('pageshow', () => { button.disabled = false; });

/* Se corrige en cuanto se arregla, sin avisar de un error nuevo mientras se escribe. */
form.addEventListener('input', () => {
  fields.forEach((field) => { if (!errorOf(field).hidden && !problemWith(field)) show(field, ''); });
});
