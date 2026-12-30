package com.valhalla.presentation.place;

import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.language.Texts;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * El nombre de cada categoría para lo que se renderiza en el servidor (vistas
 * y hoja impresa). Los templates lo llaman como {@code @categoryLabels.of(...)}: ninguna vista
 * muestra el enum crudo. Es el par de lib/category-labels.js, que tiene los suyos: si cambia uno, cambia el otro.
 */
@Component("categoryLabels")
public class CategoryLabels {

  /** La etiqueta de la categoría; sin categoría cae en "Otro", igual que en el JS. */
  public static String labelOf(PlaceCategory category) {
    return Texts.get("common.category." + codeOf(category));
  }

  /** Acepta el enum o su nombre: los modelos de vista serializan la categoría como texto. */
  public String of(Object category) {
    return labelOf(parse(category));
  }

  /** El token de brand.css que pinta la categoría, listo para un {@code style}. */
  public String colorStyle(Object category) {
    return "--category-color: var(--category-" + codeOf(parse(category)) + ")";
  }

  /** El dibujo de lo que es un lugar, para el que no tiene foto. */
  public String illustrationOf(Object category) {
    return "/images/categories/" + codeOf(parse(category)) + ".svg";
  }

  private static String codeOf(PlaceCategory category) {
    return (category == null ? PlaceCategory.OTHER : category).name().toLowerCase(Locale.ROOT);
  }

  private static PlaceCategory parse(Object category) {
    return category == null ? null : PlaceCategory.fromCode(category.toString()).orElse(null);
  }
}
