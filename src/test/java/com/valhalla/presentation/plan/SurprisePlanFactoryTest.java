package com.valhalla.presentation.plan;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.plan.Plan;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SurprisePlanFactoryTest {

  /** Con 50 no alcanza en pesos y sobra en euros. */
  @Test
  void build_usaLosLugaresYLosPreciosDeLaCiudad() {
    SurpriseRequest form = new SurpriseRequest();
    form.setBudget(new BigDecimal("50"));
    form.setDate(LocalDate.of(2026, 12, 20));
    form.setStyle("gastronomia");
    form.setPeople(2);
    Place roman = place("Trattoria", PlaceCategory.RESTAURANT);
    roman.setCity(City.ROME);
    List<Place> places = List.of(place("Parrilla", PlaceCategory.RESTAURANT), roman);

    Plan plan = SurprisePlanFactory.build(form, City.ROME, places);

    assertThat(plan.getCity(), is(City.ROME));
    assertThat(plan.getPlanPlaces().size(), is(1));
    assertThat(plan.getPlanPlaces().get(0).getPlace(), is(roman));
    IllegalArgumentException tooLow = assertThrows(
      IllegalArgumentException.class,
      () -> SurprisePlanFactory.build(form, City.BUENOS_AIRES, places)
    );
    assertThat(tooLow.getMessage(), containsString("Con ARS 50 no te alcanza"));
    assertThat(tooLow.getMessage(), containsString("ARS 12000"));
  }

  @Test
  void build_conPresupuestoMinimoYAireLibreCubreRamasDeSeleccion() {
    SurpriseRequest form = new SurpriseRequest();
    form.setBudget(BigDecimal.ZERO);
    form.setDate(LocalDate.of(2026, 12, 20));
    form.setStyle("aire_libre");
    form.setPeople(0);

    List<Place> places = new ArrayList<>();
    // Un lugar gratuito asegura mínimo 0 y fuerza availableBudget negativo -> usa budget.
    places.add(place("Parque", PlaceCategory.PARK));
    places.add(place("Otro", PlaceCategory.OTHER));

    Plan plan = SurprisePlanFactory.build(form, City.BUENOS_AIRES, places);

    assertThat(plan.getPlanPlaces().isEmpty(), is(false));
    assertThat(plan.getBudget().isEstimated(), is(true));
    // people 0 no agrega texto de personas.
    assertThat(plan.getDescription().contains("personas"), is(false));
  }

  @Test
  void build_conPresupuestoAjustadoDejaEspacioParaCompletar() {
    SurpriseRequest form = new SurpriseRequest();
    // Restaurante 12000, cafe 4000, bar 8000: con 16000 pueden entrar 2 (12k+4k) y fillRemaining corre.
    form.setBudget(new BigDecimal("16000"));
    form.setDate(LocalDate.of(2026, 12, 20));
    form.setStyle("gastronomia");
    form.setPeople(2);

    Plan plan = SurprisePlanFactory.build(form, City.BUENOS_AIRES, placesGastro());

    assertThat(plan.getPlanPlaces().size(), greaterThanOrEqualTo(1));
    assertThat(plan.getBudget().getPeople(), is(2));
  }

  @Test
  void build_mixtoAltoVaríaYSigueDentroDelPresupuesto() {
    SurpriseRequest form = new SurpriseRequest();
    form.setBudget(new BigDecimal("50000"));
    form.setDate(LocalDate.of(2026, 12, 20));
    form.setStyle("mixto");
    form.setPeople(1);

    Plan plan = SurprisePlanFactory.build(form, City.BUENOS_AIRES, placesAll());

    assertThat(plan.getPlanPlaces().size(), greaterThanOrEqualTo(1));
    java.math.BigDecimal total = java.math.BigDecimal.ZERO;
    for (com.valhalla.domain.planplace.PlanPlace pp : plan.getPlanPlaces()) {
      total = total.add(City.BUENOS_AIRES.getPrices().of(pp.getPlace().getCategory()));
    }
    assertThat(total.compareTo(new BigDecimal("50000")) <= 0, is(true));
  }

  @Test
  void build_completaParadasEnFillRemainingCuandoHayMismaCategoria() {
    SurpriseRequest form = new SurpriseRequest();
    form.setBudget(new BigDecimal("24000"));
    form.setDate(LocalDate.of(2026, 12, 20));
    form.setStyle("gastronomia");

    // Misma categoría: first pass toma 1, fillRemaining puede agregar el segundo.
    List<Place> places = List.of(
      place("R1", PlaceCategory.RESTAURANT),
      place("R2", PlaceCategory.RESTAURANT)
    );

    Plan plan = SurprisePlanFactory.build(form, City.BUENOS_AIRES, places);

    assertThat(plan.getPlanPlaces().size(), is(2));
  }

  private static List<Place> placesGastro() {
    return List.of(
      place("Parrilla", PlaceCategory.RESTAURANT),
      place("Cafe", PlaceCategory.CAFE),
      place("Bar", PlaceCategory.BAR),
      place("Boliche", PlaceCategory.NIGHTLIFE)
    );
  }

  private static List<Place> placesAll() {
    return List.of(
      place("R", PlaceCategory.RESTAURANT),
      place("C", PlaceCategory.CAFE),
      place("B", PlaceCategory.BAR),
      place("M", PlaceCategory.MUSEUM),
      place("P", PlaceCategory.PARK),
      place("S", PlaceCategory.SHOPPING),
      place("K", PlaceCategory.CULTURE),
      place("N", PlaceCategory.NIGHTLIFE),
      place("O", PlaceCategory.OTHER),
      place("SP", PlaceCategory.SPORT)
    );
  }

  private static Place place(String name, PlaceCategory category) {
    Place place = new Place();
    place.setId(UUID.randomUUID());
    place.setName(name);
    place.setCategory(category);
    return place;
  }
}
