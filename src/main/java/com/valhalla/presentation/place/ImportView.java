package com.valhalla.presentation.place;

import com.valhalla.domain.place.City;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lo que se estaba mirando en "Importar del mapa" ({@code latitud,longitud,zoom,tipo,ciudad}), para que el
 * form que se abre desde ahí devuelva a la misma zona al guardar o cancelar. Lo escribe y lo lee
 * {@code pages/place-import.js}; de este lado solo importa la ciudad.
 */
final class ImportView {

  static final String PARAM = "importView";

  private static final String IMPORTER = "/admin/places/import?view=";
  private static final Pattern VIEW = Pattern.compile(
    "-?\\d{1,2}\\.\\d{1,6},-?\\d{1,3}\\.\\d{1,6},\\d{1,2},[a-z_]{1,30}(?:,([a-z-]{1,20}))?"
  );

  private ImportView() {}

  /** Dirección del importador en esa zona, o {@code null} si no se vino de ahí. */
  static String page(String view) {
    return view != null && VIEW.matcher(view).matches() ? IMPORTER + view : null;
  }

  /** La ciudad que se estaba cargando; vacío si la zona no la dice. */
  static Optional<City> city(String view) {
    Matcher matcher = VIEW.matcher(view == null ? "" : view);
    return matcher.matches() ? City.ofSlug(matcher.group(1)) : Optional.empty();
  }
}
