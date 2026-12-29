package com.valhalla.domain.plan;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.CityPrices;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** La eleccion es al azar: lo que se repite prueba lo que vale para cualquier orden. */
class SurpriseStopsTest {

  private static final CityPrices PRICES = City.BUENOS_AIRES.getPrices();

  private final Place restaurant = place(PlaceCategory.RESTAURANT); // 12000
  private final Place otherRestaurant = place(PlaceCategory.RESTAURANT);
  private final Place bar = place(PlaceCategory.BAR); // 8000
  private final Place cafe = place(PlaceCategory.CAFE); // 4000
  private final Place park = place(PlaceCategory.PARK); // gratis

  @Test
  void losCandidatosSonDeLaCiudadDelPlan() {
    Place inRome = place(PlaceCategory.RESTAURANT);
    inRome.setCity(City.ROME);

    assertThat(
      SurpriseStops.candidates(SurpriseStyle.MIXTO, City.ROME, List.of(restaurant, inRome)),
      contains(inRome)
    );
  }

  @Test
  void losCandidatosSonLosDelEstilo() {
    Place withoutCategory = place(null);

    assertThat(
      SurpriseStops.candidates(
        SurpriseStyle.GASTRONOMIA,
        City.BUENOS_AIRES,
        List.of(restaurant, park, withoutCategory, cafe)
      ),
      contains(restaurant, cafe)
    );
  }

  @RepeatedTest(20)
  void variaDeCategoriaAntesDeRepetir() {
    List<Place> picked = SurpriseStops.pick(
      List.of(restaurant, otherRestaurant, bar, cafe),
      new BigDecimal("90000"),
      PRICES
    );

    assertThat(picked, hasSize(3));
    assertThat(picked.stream().map(Place::getCategory).distinct().toList(), hasSize(3));
  }

  @RepeatedTest(20)
  void eligeHastaTresAunqueHayaMasCategorias() {
    assertThat(
      SurpriseStops.pick(List.of(restaurant, bar, cafe, park), new BigDecimal("90000"), PRICES),
      hasSize(3)
    );
  }

  @Test
  void repiteCategoriaSiNoHayOtra() {
    assertThat(
      SurpriseStops.pick(List.of(restaurant, otherRestaurant), new BigDecimal("24000"), PRICES),
      containsInAnyOrder(restaurant, otherRestaurant)
    );
  }

  @Test
  void nuncaSePasaDelPresupuesto() {
    assertThat(
      SurpriseStops.pick(List.of(restaurant, otherRestaurant), new BigDecimal("23999"), PRICES),
      hasSize(1)
    );
    assertThat(
      SurpriseStops.pick(List.of(restaurant, cafe), new BigDecimal("4000"), PRICES),
      contains(cafe)
    );
    assertThat(SurpriseStops.pick(List.of(cafe, park), BigDecimal.ZERO, PRICES), contains(park));
  }

  @Test
  void siNoEntraNingunoNoEligeNada() {
    assertThat(SurpriseStops.pick(List.of(restaurant), BigDecimal.ZERO, PRICES), empty());
    assertThat(SurpriseStops.pick(List.of(), null, PRICES), empty());
  }

  @Test
  void sinPresupuestoNoHayTope() {
    assertThat(
      SurpriseStops.pick(List.of(restaurant, otherRestaurant, bar), null, PRICES),
      containsInAnyOrder(restaurant, otherRestaurant, bar)
    );
  }

  private static Place place(PlaceCategory category) {
    Place place = new Place();
    place.setId(UUID.randomUUID());
    place.setCategory(category);
    return place;
  }
}
