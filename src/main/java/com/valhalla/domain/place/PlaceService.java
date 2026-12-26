package com.valhalla.domain.place;

import com.valhalla.domain.paging.ResultPage;
import com.valhalla.presentation.place.EditPlaceRequest;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PlaceService {
  List<Place> getAllPlaces();

  Optional<Place> getPlaceById(UUID id);

  List<Place> getPlacesByCategory(PlaceCategory category);

  List<Place> searchPlaces(String query);

  List<Place> searchPlaces(String query, PlaceCategory category);

  /**
   * Una página del listado del panel, filtrada por nombre o dirección sin importar mayúsculas ni
   * acentos. Una categoría nula no filtra y {@code page} empieza en 1.
   */
  ResultPage<Place> search(String query, PlaceCategory category, int page, int size);

  /**
   * Cuales de esos POIs ya son un lugar guardado.
   *
   * <p>Es la consulta que le dice al importador que puntos ya estan dados de alta. Existe para que
   * el sobre no dispare una consulta por punto: la vista puede mostrar hasta 300, y una por punto
   * seria 300 viajes a la base para pintar una sola pantalla.
   *
   * @param externalIds identidades de POI ({@code osm:<tipo>/<id>}); las vacias se ignoran
   * @return identidad a id del lugar guardado, solo para las que existen
   */
  Map<String, UUID> savedPlaceIds(Collection<String> externalIds);

  Place create(EditPlaceRequest request);

  /**
   * Alta que nunca pisa: si la identidad del POI ya es un lugar no toca nada. {@link #create}, en
   * cambio, le escribe encima, que es lo que pide quien guarda el form.
   *
   * @return el lugar nuevo, o vacio si ya existia
   */
  Optional<Place> createIfNew(EditPlaceRequest request);

  Place update(UUID id, EditPlaceRequest request);

  /** En cuántos planes está cada lugar, en una sola consulta; el que no está en ninguno no aparece. */
  Map<UUID, Long> planCounts(Collection<Place> places);

  /** @throws com.valhalla.domain.exception.PlaceInUseException si el lugar está en algún plan */
  void delete(UUID id);
}
