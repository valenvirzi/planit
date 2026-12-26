package com.valhalla.domain.place;

import java.util.Collection;
import java.util.List;

public interface MapPoiRepository {
  /**
   * Todos los POIs guardados de ese tag cuya posicion cae en la caja, sin mirar el estado: el
   * importador necesita ver tambien los {@code REMOVED} para reactivarlos, y filtrar los activos es
   * una decision de la capa que lee.
   */
  List<MapPoi> findInBox(String tagKey, String tagValue, BoundingBox box);

  /** Los guardados con esas claves, tambien sin mirar el estado; una desconocida no aparece. */
  List<MapPoi> findBySourceKeys(Collection<String> sourceKeys);

  /** Donde hay puntos activos dentro de esa caja: un area por tag, y ninguna si no hay puntos. */
  List<LoadedArea> findLoadedAreas(BoundingBox within);

  void saveAll(List<MapPoi> pois);
}
