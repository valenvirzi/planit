import { texts } from '../lib/language.js';

/* La página donde se elige la ciudad. */
export default texts({
  locating: { es: 'Buscando la ciudad más cercana…', en: 'Finding the nearest city…' },
  denied: {
    es: (city) => `El navegador no nos dejó ver tu ubicación. Seguís en ${city}: podés elegir otra de la lista.`,
    en: (city) => `Your browser didn’t share your location. You’re still in ${city}: you can choose another one from the list.`
  },
  failed: {
    es: (city) => `No pudimos encontrar tu ubicación. Seguís en ${city}: podés elegir otra de la lista.`,
    en: (city) => `We couldn’t find your location. You’re still in ${city}: you can choose another one from the list.`
  }
});
