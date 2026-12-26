/**
 * El plan que alguien está armando en el wizard de /explore, guardado mientras lo escribe. Vive en
 * sessionStorage: es de esta pestaña y de la cuenta que lo escribió. Cerrar sesión lo borra
 * (kept-form.js, que está en todas las páginas).
 */
const KEY = 'planit-plan-draft';

/** Si quedó guardado: sin storage, o sin lugar, lo cargado vive solo en la página. */
export function savePlanDraft(owner, draft) {
  if (!owner) return false;
  try {
    sessionStorage.setItem(KEY, JSON.stringify({ owner, ...draft }));
    return true;
  } catch {
    return false;
  }
}

/** El borrador de esta cuenta, o `null`. El de otra se borra: quien entró ahora no es quien lo escribió. */
export function loadPlanDraft(owner) {
  try {
    const kept = JSON.parse(sessionStorage.getItem(KEY));
    if (!kept) return null;
    if (kept.owner === owner) return kept;
  } catch {
    // Sin storage, o con algo ilegible: vale lo mismo que no tener borrador.
  }
  forgetPlanDraft();
  return null;
}

export function forgetPlanDraft() {
  try { sessionStorage.removeItem(KEY); } catch { /* sin storage */ }
}

/* Con getRandomValues y no randomUUID, que no existe cuando la página no llega por HTTPS. */
export function newDraftId() {
  return [...crypto.getRandomValues(new Uint8Array(16))]
    .map((byte) => byte.toString(16).padStart(2, '0'))
    .join('')
    .replace(/^(.{8})(.{4})(.{4})(.{4})/, '$1-$2-$3-$4-');
}
