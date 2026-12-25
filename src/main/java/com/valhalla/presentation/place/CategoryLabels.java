package com.valhalla.presentation.place;

import com.valhalla.domain.place.PlaceCategory;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * [DIS] El nombre en castellano de cada categoría para lo que se renderiza en el servidor (vistas
 * y hoja impresa). Los templates lo llaman como {@code @categoryLabels.of(...)}: ninguna vista
 * muestra el enum crudo. Es el par de lib/category-labels.js; si cambia uno, cambia el otro.
 */
@Component("categoryLabels")
public class CategoryLabels {

  private static final Map<PlaceCategory, String> LABELS = Map.ofEntries(
    Map.entry(PlaceCategory.RESTAURANT, "Restaurante"),
    Map.entry(PlaceCategory.BAR, "Bar"),
    Map.entry(PlaceCategory.CAFE, "Café"),
    Map.entry(PlaceCategory.MUSEUM, "Museo"),
    Map.entry(PlaceCategory.PARK, "Parque"),
    Map.entry(PlaceCategory.SHOPPING, "Compras"),
    Map.entry(PlaceCategory.NIGHTLIFE, "Vida nocturna"),
    Map.entry(PlaceCategory.CULTURE, "Cultura"),
    Map.entry(PlaceCategory.SPORT, "Deporte"),
    Map.entry(PlaceCategory.OTHER, "Otro")
  );

  /** La etiqueta de la categoría; sin categoría cae en "Otro", igual que en el JS. */
  public static String labelOf(PlaceCategory category) {
    return category == null ? LABELS.get(PlaceCategory.OTHER) : LABELS.get(category);
  }

  /** Acepta el enum o su nombre: los modelos de vista serializan la categoría como texto. */
  public String of(Object category) {
    return labelOf(parse(category));
  }

  /** El token de brand.css que pinta la categoría, listo para un {@code style}. */
  public String colorStyle(Object category) {
    PlaceCategory parsed = parse(category);
    String token = (parsed == null ? PlaceCategory.OTHER : parsed).name().toLowerCase(Locale.ROOT);
    return "--category-color: var(--category-" + token + ")";
  }

  private static PlaceCategory parse(Object category) {
    return category == null ? null : PlaceCategory.fromCode(category.toString()).orElse(null);
  }
}
