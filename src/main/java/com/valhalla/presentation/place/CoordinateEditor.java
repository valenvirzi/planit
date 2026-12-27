package com.valhalla.presentation.place;

import java.beans.PropertyEditorSupport;

/**
 * Lee una coordenada tal como la escribe una persona: con punto o con coma decimal, que es la que
 * se usa en Argentina. Vacio es {@code null} y lo reclama la validacion del form; lo que no es un
 * numero finito es un error de conversion, y el campo muestra el {@code typeMismatch} de
 * {@code i18n/forms_es.properties}.
 */
class CoordinateEditor extends PropertyEditorSupport {

  @Override
  public void setAsText(String text) {
    if (text.isBlank()) {
      setValue(null);
      return;
    }
    double coordinate = Double.parseDouble(text.trim().replace(',', '.'));
    if (!Double.isFinite(coordinate)) {
      throw new IllegalArgumentException("Coordinate is not a finite number: " + text);
    }
    setValue(coordinate);
  }
}
