package com.valhalla.domain.paging;

import java.util.List;

/**
 * Una página de resultados de una búsqueda, con lo necesario para contarlos y moverse entre páginas.
 *
 * @param items elementos de esta página
 * @param number número de página, desde 1
 * @param size elementos por página
 * @param matches cuántos cumplen los filtros, en todas las páginas
 * @param total cuántos hay sin filtrar
 */
public record ResultPage<T>(List<T> items, int number, int size, long matches, long total) {
  /** Cantidad de páginas; sin resultados hay una, vacía. */
  public long pages() {
    return Math.max(1, (matches + size - 1) / size);
  }

  /** Posición del primer elemento de la página entre todos los resultados, desde 1. */
  public long first() {
    return (long) (number - 1) * size + 1;
  }

  /** Posición del último elemento de la página entre todos los resultados. */
  public long last() {
    return first() + items.size() - 1;
  }
}
