/**
 * Lo escrito en una página que guarda sin recargar, para cuando la sesión vence y hay que salir a
 * entrar de nuevo. Las mismas reglas que kept-form.js, y el mismo lugar: es de esta pestaña, de la
 * cuenta que lo escribió y de lo último que quedó sin guardar, y cerrar sesión lo borra.
 */
const KEY = 'planit-kept-form';

/* El '#' lo distingue de un form que se envía a la misma dirección. */
const actionOf = (path) => path + '#';

export function keepDrafts(path, owner, drafts) {
  const entry = { action: actionOf(path), owner, values: [], extra: drafts, rejected: true };
  try { sessionStorage.setItem(KEY, JSON.stringify(entry)); } catch { /* sin storage */ }
}

/** Lo que había quedado de esta página, una sola vez; `null` si no hay nada o es de otra cuenta. */
export function takeDrafts(path, owner) {
  try {
    const entry = JSON.parse(sessionStorage.getItem(KEY));
    if (entry?.action !== actionOf(path)) return null;
    sessionStorage.removeItem(KEY);
    return entry.owner === owner ? entry.extra : null;
  } catch {
    return null;
  }
}
