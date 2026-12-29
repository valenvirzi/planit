import { texts } from '../lib/language.js';

/* Compartir un plan o un lugar, y el aviso cuando el plan es privado. */
export default texts({
  copyFailed: {
    es: (url) => `No se pudo copiar el link. Copialo desde acá: ${url}`,
    en: (url) => `Couldn’t copy the link. Copy it from here: ${url}`
  },
  linkCopied: { es: 'Link copiado', en: 'Link copied' },
  shareAnyway: { es: 'Compartir igual', en: 'Share anyway' },
  copyAnyway: { es: 'Copiar igual', en: 'Copy anyway' },
  stillPrivate: {
    es: (detail) => `El plan sigue siendo privado. ${detail}`,
    en: (detail) => `The plan is still private. ${detail}`
  },
  tryAgain: { es: 'Probá de nuevo.', en: 'Try again.' },
  nowPublic: { es: 'El plan ahora es público.', en: 'The plan is now public.' }
});
