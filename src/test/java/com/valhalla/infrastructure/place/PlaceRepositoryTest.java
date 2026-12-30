package com.valhalla.infrastructure.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.integration.JpaIntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@JpaIntegrationTest
@Transactional
public class PlaceRepositoryTest {

  @Autowired
  private PlaceRepository placeRepository;

  @PersistenceContext
  private EntityManager entityManager;

  @Test
  public void shouldFindSeededPlaces() {
    List<Place> places = placeRepository.findAll();

    assertThat(places.size(), is(equalTo((int) placeRepository.count())));
    assertThat(places.size(), is(greaterThanOrEqualTo(City.values().length)));
  }

  @Test
  public void shouldFindOnlyPlacesInRequestedCategory() {
    List<Place> places = placeRepository.findByCategory(PlaceCategory.RESTAURANT);

    assertThat(places.size(), is(greaterThanOrEqualTo(1)));
    assertThat(places, everyItem(notNullValue()));
    assertThat(
      places.stream().allMatch(place -> PlaceCategory.RESTAURANT == place.getCategory()),
      is(true)
    );
  }

  @Test
  public void shouldFindPlacesWithPartialCaseInsensitiveName() {
    List<Place> places = placeRepository.findByNameContainingIgnoreCase("don jul");

    assertThat(places.size(), is(equalTo(1)));
    assertThat(places.getFirst().getName(), is(equalTo("Don Julio")));
  }

  @Test
  public void shouldFindPlacesMatchingCategoryAndPartialCaseInsensitiveName() {
    List<Place> places = placeRepository.findByCategoryAndNameContainingIgnoreCase(
      PlaceCategory.RESTAURANT,
      "don jul"
    );

    assertThat(places.size(), is(equalTo(1)));
    assertThat(places.getFirst().getName(), is(equalTo("Don Julio")));
  }

  @Test
  public void shouldFindAPlaceByItsExternalId() {
    Place place = new Place();
    place.setName("Importado de OSM");
    place.setCategory(PlaceCategory.CAFE);
    place.setExternalId("osm:node/9001");
    placeRepository.save(place);

    Optional<Place> found = placeRepository.findByExternalId("osm:node/9001");

    assertThat(found.isPresent(), is(true));
    assertThat(found.orElseThrow().getName(), is(equalTo("Importado de OSM")));
  }

  @Test
  public void shouldReturnEmptyForAnIdentityThatWasNeverImported() {
    assertThat(placeRepository.findByExternalId("osm:node/404").isPresent(), is(false));
  }

  @Test
  public void shouldFindThePlacesOfAGivenSetOfIdentities() {
    placeRepository.save(imported("Importado Uno", "osm:node/7001"));
    placeRepository.save(imported("Importado Dos", "osm:way/7002"));

    List<Place> found = placeRepository.findByExternalIdIn(
      List.of("osm:node/7001", "osm:way/7002", "osm:node/70404")
    );

    assertThat(found, hasSize(2));
    assertThat(
      found.stream().map(Place::getExternalId).toList(),
      containsInAnyOrder("osm:node/7001", "osm:way/7002")
    );
  }

  @Test
  public void shouldReturnNothingForAnEmptySetOfIdentities() {
    assertThat(placeRepository.findByExternalIdIn(List.of()), is(empty()));
  }

  private static Place imported(String name, String externalId) {
    Place place = new Place();
    place.setName(name);
    place.setCategory(PlaceCategory.CAFE);
    place.setExternalId(externalId);
    return place;
  }

  /** Al arrancar se reescriben lugares viejos: una fila de antes de la regla no puede frenarlo. */
  @Test
  public void shouldStillUpdateAStoredRowWhoseCoordinatesAreOutOfRange() {
    Place place = imported("Fila vieja", "osm:node/77");
    placeRepository.save(place);
    entityManager.flush();
    entityManager
      .createQuery("UPDATE Place p SET p.longitude = 200 WHERE p.id = :id")
      .setParameter("id", place.getId())
      .executeUpdate();
    entityManager.clear();

    Place stored = placeRepository.findById(place.getId()).orElseThrow();
    stored.setDefaultDurationMinutes(45);
    placeRepository.save(stored);
    entityManager.flush();

    assertThat(stored.getLongitude(), is(200.0));
  }
}
