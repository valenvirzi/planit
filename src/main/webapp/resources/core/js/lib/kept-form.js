/**
 * Lo que se escribió en un form no se pierde si al enviarlo el servidor lo rechaza porque la página
 * quedó vieja o la sesión se cerró: vuelve al mismo form cuando la persona vuelve a él. El contrato,
 * en docs/guide-js.md.
 *
 * Vive en sessionStorage, así que es de esta pestaña y se va con ella. Hay lugar para un solo form, el
 * último que se envió. Nunca guarda contraseñas, archivos ni campos ocultos: ahí viaja el token.
 */
import { forgetPlanDraft } from './plan-draft.js';
import t from '../texts/layout.js';

const KEY = 'planit-kept-form';
const NEVER_KEPT = ['password', 'hidden', 'file', 'submit', 'button', 'reset', 'image'];

/* Sin storage (modo privado, cuota llena) el form se comporta como si el módulo no estuviera. */
const read = () => {
  try { return JSON.parse(sessionStorage.getItem(KEY)); } catch { return null; }
};
const write = (entry) => {
  try { sessionStorage.setItem(KEY, JSON.stringify(entry)); } catch { /* sin storage */ }
};
const forget = () => {
  try { sessionStorage.removeItem(KEY); } catch { /* sin storage */ }
};

/* Por atributo: un campo llamado "action" taparía la propiedad. */
const actionOf = (form) =>
  new URL(form.getAttribute('action') || '', location.href).pathname.replace(/;.*$/, '');
const ownerOf = (form) => form.dataset.keepOwner ?? '';

const isToggle = (field) => ['checkbox', 'radio'].includes(field.type);
const keptFields = (form) =>
  [...form.elements].filter((field) => field.name && !NEVER_KEPT.includes(field.type));

const valuesOf = (form) => keptFields(form).map((field) =>
  ({ name: field.name, value: field.value, checked: isToggle(field) && field.checked }));

/** Repone los valores en orden, para los campos que se repiten. Dice si cambió alguno. */
const putBack = (form, values) => {
  const left = [...values];
  return keptFields(form).filter((field) => {
    const index = left.findIndex(({ name, value }) =>
      name === field.name && (!isToggle(field) || value === field.value));
    if (index < 0) return false;
    const [{ value, checked }] = left.splice(index, 1);
    if (isToggle(field) ? field.checked === checked : field.value === value) return false;
    if (isToggle(field)) field.checked = checked;
    else field.value = value;
    field.dispatchEvent(new Event('input', { bubbles: true }));
    field.dispatchEvent(new Event('change', { bubbles: true }));
    return true;
  }).length > 0;
};

const kept = new Map();

/**
 * Cuida un form: guarda lo escrito al enviarlo y, si la vez anterior lo rechazaron, lo repone ahora.
 * `save` y `restore` son para lo que no está en un campo visible: `save()` devuelve un valor que pase
 * por JSON y `restore(valor)` lo recibe al volver. Si ese valor era el que la página ya muestra,
 * `restore` devuelve `false`: con eso solo no se avisa que algo volvió.
 */
export function keepForm(form, { save, restore } = {}) {
  kept.set(form, save);
  const entry = read();
  if (!entry?.rejected || entry.action !== actionOf(form)) return;
  forget();
  // Otra cuenta en la misma pestaña: lo que escribió la anterior no es suyo.
  if (entry.owner !== ownerOf(form)) return;
  const typed = putBack(form, entry.values);
  const chosen = entry.extra != null && restore?.(entry.extra) !== false;
  if (typed || chosen) window.planitToast?.(t.formRestored);
}

/* En el documento corre después que los listeners del form: si alguno frenó el envío, acá ya se sabe. */
document.addEventListener('submit', (event) => {
  const form = event.target;
  if (event.defaultPrevented) return;
  if (actionOf(form).endsWith('/logout')) {
    forget();
    forgetPlanDraft();
  }
  if (!kept.has(form)) return;
  write({
    action: actionOf(form),
    owner: ownerOf(form),
    values: valuesOf(form),
    extra: kept.get(form)?.() ?? null
  });
});

/* La página que sigue a un envío dice cómo terminó: si no se guardó nada, components/form-rejected ya
   lo dejó marcado y lo escrito espera; cualquier otra lo procesó. */
if (!read()?.rejected) forget();
const note = document.querySelector('[data-kept-form-note]');
if (note) note.hidden = !read()?.rejected;

document.querySelectorAll('form[data-keep-form]').forEach((form) => keepForm(form));
