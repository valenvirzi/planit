/**
 * Edicion de un plan en el admin (pages/admin/plan-form.html). La pagina tiene un form por seccion
 * y por parada, y cada guardado la recarga entera: este modulo lleva lo que quedo sin guardar en
 * los otros forms a la pagina que vuelve, y avisa antes de salir.
 *
 * Un form participa con `id` (el mismo en cada carga) y `data-draft` (como se lo nombra). Lo que
 * cambio se decide contra el valor que mando el servidor, asi que deshacer un cambio lo borra de
 * la cuenta. `data-unsaved` marca al form que volvio rechazado: ahi el servidor ya mando lo
 * tipeado, y todo sigue sin guardar.
 */
import { el } from '../lib/dom.js';
import t from '../texts/plan-form.js';

const page = document.getElementById('plan-edit');
const notice = document.getElementById('plan-edit-unsaved');
const forms = page ? [...page.querySelectorAll('form[data-draft]')] : [];
const storageKey = page ? 'planit:plan-edit:' + page.dataset.planId : '';

const lines = (text) => text.replace(/\r\n?/g, '\n');

const valueOf = (control) => (control.type === 'checkbox' ? control.checked : lines(control.value));

const savedValueOf = (control) => {
  if (control.type === 'checkbox') return control.defaultChecked;
  if (control.tagName !== 'SELECT') return lines(control.defaultValue);
  const options = [...control.options];
  return (options.find((option) => option.defaultSelected) || options[0]).value;
};

const fieldsOf = (form) =>
  [...form.elements].filter((control) => control.name && !['hidden', 'submit'].includes(control.type));

const isRejected = (form) => form.dataset.unsaved !== undefined;

/* El motivo solo viaja con el plan destildado: con "Activo" puesto el servidor lo ignora. Lo escrito
   sigue en el campo, por si se vuelve a destildar. */
const isIgnored = (control) =>
  control.name === 'deactivationReason' && control.form.elements.active.checked;

const changedFieldsOf = (form) =>
  fieldsOf(form).filter((control) => !isIgnored(control) &&
    (isRejected(form) || valueOf(control) !== savedValueOf(control)));

const isDirty = (form) => changedFieldsOf(form).length > 0;

/* ---- De una carga a la siguiente ---- */

/* Devuelve si se pudo guardar: sin sessionStorage, el aviso del navegador ocupa su lugar. */
const keepDrafts = (dirtyForms) => {
  const drafts = dirtyForms.map((form) => [
    form.id,
    Object.fromEntries(changedFieldsOf(form).map((control) => [control.name, valueOf(control)]))
  ]);
  try {
    if (drafts.length === 0) sessionStorage.removeItem(storageKey);
    else sessionStorage.setItem(storageKey, JSON.stringify(Object.fromEntries(drafts)));
    return true;
  } catch (storageError) {
    console.error(storageError);
    return drafts.length === 0;
  }
};

const takeDrafts = () => {
  try {
    const stored = sessionStorage.getItem(storageKey);
    sessionStorage.removeItem(storageKey);
    return JSON.parse(stored) || {};
  } catch (storageError) {
    console.error(storageError);
    return {};
  }
};

/* Solo los campos cambiados: el resto se queda con lo que el guardado haya recalculado. Una parada
   o una persona que ya no esta en el plan no tiene form, y su borrador se va con ella. */
const restoreDrafts = () => {
  const drafts = takeDrafts();
  const restored = forms.filter((form) => drafts[form.id]);
  restored.forEach((form) => {
    fieldsOf(form)
      .filter((control) => control.name in drafts[form.id])
      .forEach((control) => {
        const value = drafts[form.id][control.name];
        if (control.type === 'checkbox') control.checked = value;
        else control.value = value;
        /* El traslado de la última parada no se muestra, salvo que quede algo sin guardar en él. */
        control.closest('[hidden]')?.removeAttribute('hidden');
      });
  });
  return restored.length > 0;
};

/* ---- Lo que se ve ---- */

let shown = '';

const showUnsaved = (withNotice) => {
  const dirtyForms = forms.filter(isDirty);
  forms.forEach((form) => {
    form.querySelector('[data-draft-badge]').hidden = !dirtyForms.includes(form);
  });
  if (!withNotice) return;
  const ids = dirtyForms.map((form) => form.id).join();
  if (ids === shown) return;
  shown = ids;
  notice.hidden = dirtyForms.length === 0;
  notice.replaceChildren(
    el('p', { class: 'font-semibold', text: t.unsavedIntro }),
    el('ul', { class: 'mt-1 flex flex-wrap gap-x-4' }, dirtyForms.map((form) =>
      el('li', { class: 'min-w-0' }, el('a', {
        class: 'link inline-flex min-h-11 items-center break-words',
        href: '#' + form.id,
        text: form.dataset.draft
      }))))
  );
};

if (page) {
  const restored = restoreDrafts();
  showUnsaved(restored);
  ['input', 'change'].forEach((type) =>
    page.addEventListener(type, () => showUnsaved(restored)));

  let saving = false;
  const leaveFrom = (sent) => {
    saving = keepDrafts(forms.filter((form) => form !== sent && isDirty(form)));
  };
  /* Lo que pregunta antes (lib/confirm-dialog.js) sale recién cuando llega como `confirmed`. */
  page.addEventListener('submit', (event) => {
    if (!event.target.dataset.confirmTitle) leaveFrom(event.target);
  });
  page.addEventListener('confirmed', (event) => leaveFrom(event.target));

  window.addEventListener('beforeunload', (event) => {
    if (!saving && forms.some(isDirty)) event.preventDefault();
    saving = false;
  });
  /* "Atras" del navegador vuelve a poner lo tipeado despues de que corrio el modulo. */
  window.addEventListener('pageshow', () => showUnsaved(restored));
}
