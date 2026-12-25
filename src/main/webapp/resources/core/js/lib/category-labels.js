/**
 * El nombre en castellano de cada categoría, en un solo lugar: la API manda el enum
 * (PlaceCategory) y ninguna vista tiene que mostrarlo crudo ni repetir esta tabla.
 */
const CATEGORY_LABELS = {
  RESTAURANT: 'Restaurante',
  BAR: 'Bar',
  CAFE: 'Café',
  MUSEUM: 'Museo',
  PARK: 'Parque',
  SHOPPING: 'Compras',
  NIGHTLIFE: 'Vida nocturna',
  CULTURE: 'Cultura',
  SPORT: 'Deporte',
  OTHER: 'Otro'
};

/** La etiqueta de la categoría; una que no está en la tabla cae en "Otro". */
export const categoryLabel = (category) => CATEGORY_LABELS[category] || CATEGORY_LABELS.OTHER;
