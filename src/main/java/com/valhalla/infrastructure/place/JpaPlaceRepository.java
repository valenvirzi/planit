package com.valhalla.infrastructure.place;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.infrastructure.paging.Folded;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaPlaceRepository extends JpaRepository<Place, UUID> {
  List<Place> findByCategory(PlaceCategory category);

  List<Place> findByNameContainingIgnoreCase(String name);

  List<Place> findByCategoryAndNameContainingIgnoreCase(PlaceCategory category, String name);

  Optional<Place> findByExternalId(String externalId);

  List<Place> findByExternalIdIn(Collection<String> externalIds);

  /** Listado del panel: por nombre o dirección, sin acentos. Una categoría nula no filtra. */
  @Query(
    "select p from Place p " +
    "where (:category is null or p.category = :category) " +
    "and (" +
    Folded.OPEN +
    "p.name" +
    Folded.CLOSE +
    " like concat('%', :text, '%') escape '!' " +
    "or " +
    Folded.OPEN +
    "coalesce(p.address, '')" +
    Folded.CLOSE +
    " like concat('%', :text, '%') escape '!') " +
    "order by " +
    Folded.OPEN +
    "p.name" +
    Folded.CLOSE +
    ", p.id"
  )
  Page<Place> search(
    @Param("text") String normalizedText,
    @Param("category") PlaceCategory category,
    Pageable page
  );
}
