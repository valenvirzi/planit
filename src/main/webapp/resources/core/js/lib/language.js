/** El idioma en que el servidor dibujó esta página: los textos de los scripts van en el mismo. */
const language = document.documentElement.lang === 'es' ? 'es' : 'en';

/** Para `Intl`, `toLocaleString` y `localeCompare`: los formatos en español son los de la Argentina. */
export const locale = language === 'es' ? 'es-AR' : 'en';

/**
 * De `{ clave: { es, en } }` a `{ clave }`, ya en el idioma de la página. Cada valor es un texto, o una
 * función si lleva datos: `{ es: (n) => `${n} lugares`, en: (n) => `${n} places` }`.
 */
export const texts = (pairs) =>
  Object.fromEntries(Object.entries(pairs).map(([key, pair]) => [key, pair[language]]));
