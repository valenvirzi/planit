/**
 * El nombre de cada categoría, en un solo lugar: la API manda el enum
 * (PlaceCategory) y ninguna vista tiene que mostrarlo crudo ni repetir esta tabla.
 */
import labels from '../texts/categories.js';

/** La etiqueta de la categoría; una que no está en la tabla cae en "Otro". */
export const categoryLabel = (category) => labels[category] || labels.OTHER;
