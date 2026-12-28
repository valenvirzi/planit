import { texts } from '../lib/language.js';

/* Textos de la bandeja de notificaciones al marcar o borrar sin recargar. */
export default texts({
  readError: {
    es: 'No se pudo marcar como leída. Intentá de nuevo.',
    en: 'Couldn’t mark it as read. Try again.'
  },
  groupReadError: {
    es: 'No se pudo marcar el grupo como leído. Cerralo y volvé a abrirlo.',
    en: 'Couldn’t mark the group as read. Close and open it again.'
  },
  readAllError: {
    es: 'No se pudieron marcar como leídas. Intentá de nuevo.',
    en: 'Couldn’t mark them as read. Try again.'
  },
  deleteError: {
    es: 'No se pudo eliminar. Intentá de nuevo.',
    en: 'Couldn’t delete it. Try again.'
  },
  deleteReadError: {
    es: 'No se pudieron borrar las leídas. Intentá de nuevo.',
    en: 'Couldn’t delete read notifications. Try again.'
  },

  bellUnread: {
    es: (name, n) => `${name}, ${n} sin leer`,
    en: (name, n) => `${name}, ${n} unread`
  },
  menuUnread: {
    es: (name, n) => `${name}, ${n} ${n === 1 ? 'notificación' : 'notificaciones'} sin leer`,
    en: (name, n) => `${name}, ${n} unread ${n === 1 ? 'notification' : 'notifications'}`
  },
  unreadSummary: {
    es: (n) => `${n} sin leer`,
    en: (n) => `${n} unread`
  },
  allRead: { es: 'Todo al día', en: 'All caught up' }
});
