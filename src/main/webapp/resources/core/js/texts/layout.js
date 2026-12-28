import { texts } from '../lib/language.js';

/* Lo que corre en todas las páginas: avisos, tema, Guardados, formularios guardados y los errores de la API. */
export default texts({
  closeNotice: { es: 'Cerrar aviso', en: 'Close notice' },
  undo: { es: 'Deshacer', en: 'Undo' },

  passwordChanged: { es: 'Contraseña actualizada.', en: 'Password updated.' },
  settingsSaved: { es: 'Configuración guardada.', en: 'Settings saved.' },
  formRestored: { es: 'Recuperamos lo que habías escrito.', en: 'We restored what you typed.' },

  darkTheme: { es: 'Tema oscuro', en: 'Dark theme' },
  lightTheme: { es: 'Tema claro', en: 'Light theme' },

  bookmarkRemoved: { es: 'Plan quitado de Guardados.', en: 'Plan removed from Saved.' },
  bookmarkFailed: {
    es: 'No se pudo actualizar Guardados. Intentá de nuevo.',
    en: 'Couldn’t update Saved. Try again.'
  },
  bookmarkGone: {
    es: 'No se pudo guardar: el plan ya no está disponible.',
    en: 'Couldn’t save it: the plan is no longer available.'
  },

  offline: { es: 'Sin conexión. Probá de nuevo.', en: 'You’re offline. Try again.' },
  signInAgain: { es: 'Iniciá sesión de nuevo', en: 'Sign in again' },
  sessionExpired: {
    es: (signIn) => `Tu sesión venció. ${signIn}.`,
    en: (signIn) => `Your session expired. ${signIn}.`
  },
  requestFailed: {
    es: (status) => `La operación falló (${status}).`,
    en: (status) => `The request failed (${status}).`
  }
});
