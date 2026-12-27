/**
 * "Cambiar tema" sin salir de la página. El script del <head> (layouts/base.html) ya lo aplicó y dejó
 * el valor en el form; acá se guarda en la cuenta en lugar de enviarlo. Sin este módulo, el form
 * hace lo mismo recargando.
 *
 * El tema sin guardar vive también en sessionStorage: si se cambia de página antes de que el
 * servidor conteste, la siguiente ya abre con él (lo lee el <head>) y termina de guardarlo.
 */
import { apiFetch } from './lib/api.js';
import t from './texts/layout.js';

const UNSAVED = 'planit-theme-unsaved';
const NAMES = { dark: t.darkTheme, light: t.lightTheme };

const form = document.getElementById('navbar-theme-form');
let unsaved = null;
let saving = false;

const keep = (theme) => {
  unsaved = theme;
  try {
    if (theme) sessionStorage.setItem(UNSAVED, theme);
    else sessionStorage.removeItem(UNSAVED);
  } catch { /* sin storage */ }
};

/* Un pedido por vez: con varios clics seguidos, el que queda guardado es siempre el último. */
async function save() {
  if (saving) return;
  saving = true;
  let leaving = false;
  const leave = () => { leaving = true; };
  window.addEventListener('beforeunload', leave);
  try {
    while (unsaved) {
      const theme = unsaved;
      await apiFetch(form.action + '?' + new URLSearchParams({ theme }), { method: 'PUT' });
      if (unsaved === theme) keep(null);
    }
  } catch {
    // Irse corta el pedido: lo termina la página siguiente. Cualquier otra falla la resuelve el
    // form de siempre, que muestra lo que haya que mostrar.
    if (!leaving) {
      form.elements.theme.value = unsaved;
      keep(null);
      form.submit();
    }
  } finally {
    window.removeEventListener('beforeunload', leave);
    saving = false;
  }
}

if (form) {
  form.addEventListener('submit', (event) => {
    event.preventDefault();
    const theme = form.elements.theme.value;
    form.querySelector('[role="status"]').textContent = NAMES[theme];
    keep(theme);
    save();
  });
  try { unsaved = sessionStorage.getItem(UNSAVED); } catch { /* sin storage */ }
  if (unsaved in NAMES) save();
  else keep(null);
} else {
  // Sin sesión no hay cuenta donde guardarlo.
  keep(null);
}
