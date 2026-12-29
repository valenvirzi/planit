package com.valhalla.domain.plan;

import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.language.Texts;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Estilo elegido en "Sorprendeme": de que categorias salen las paradas. */
public enum SurpriseStyle {
  GASTRONOMIA(
    "surprise.style.label.gastronomia",
    List.of(
      PlaceCategory.RESTAURANT,
      PlaceCategory.CAFE,
      PlaceCategory.BAR,
      PlaceCategory.NIGHTLIFE
    )
  ),
  CULTURA(
    "surprise.style.label.cultura",
    List.of(PlaceCategory.MUSEUM, PlaceCategory.CULTURE, PlaceCategory.SHOPPING)
  ),
  AIRE_LIBRE(
    "surprise.style.label.aire-libre",
    List.of(PlaceCategory.PARK, PlaceCategory.OTHER, PlaceCategory.SPORT)
  ),
  MIXTO("surprise.style.label.mixto", List.of(PlaceCategory.values()));

  /**
   * Los planes sorpresa anteriores a la columna {@code surprise_style} guardaban el estilo en las
   * notas del presupuesto con este texto exacto. Es el unico lugar que conoce ese formato: una nota
   * que solo se le parece la escribio una persona.
   */
  private static final Pattern OLD_NOTES = Pattern.compile(
    "Sorprendeme: estilo (gastronomia|cultura|aire_libre|mixto), " +
    "presupuesto \\$\\d+(\\.\\d{1,2})? por persona"
  );

  private final String labelKey;
  private final List<PlaceCategory> categories;

  SurpriseStyle(String labelKey, List<PlaceCategory> categories) {
    this.labelKey = labelKey;
    this.categories = categories;
  }

  /** El estilo que manda el formulario; sin estilo, o con uno desconocido, vale cualquier lugar. */
  public static SurpriseStyle of(String value) {
    for (SurpriseStyle style : values()) {
      if (style.name().equalsIgnoreCase(value)) {
        return style;
      }
    }
    return MIXTO;
  }

  /** El estilo escrito en las notas de un plan sorpresa viejo, o {@code null} si son notas. */
  static SurpriseStyle fromOldNotes(String notes) {
    Matcher matcher = OLD_NOTES.matcher(notes == null ? "" : notes);
    return matcher.matches() ? of(matcher.group(1)) : null;
  }

  public String getLabel() {
    return Texts.get(labelKey);
  }

  /** La descripcion con la que nace un plan de este estilo. */
  public String getDescription() {
    return Texts.get("surprise.plan-description", getLabel());
  }

  public boolean includes(PlaceCategory category) {
    return category != null && categories.contains(category);
  }
}
