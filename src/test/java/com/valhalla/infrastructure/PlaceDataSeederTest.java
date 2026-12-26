package com.valhalla.infrastructure;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceRepository;
import com.valhalla.domain.plan.PlanScheduleCalculator;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ClassPathResource;

/**
 * Unit tests of {@link PlaceDataSeeder} against a mocked repository (U-05..U-09, AC-07/AC-02).
 *
 * <p>El catalogo es fijo: 12 lugares (los 10 originales intactos + Obelisco y Monumental, que
 * cubren OTHER y SPORT) y ninguno setea imageUrl, asi que /explore cae al placeholder por
 * defecto.
 */
public class PlaceDataSeederTest {

  private static final int SEEDED_TOTAL = 12;

  /** Los 10 lugares originales: nombre -> categoria, tal como estaban antes de 12-DATA. */
  private static final Map<String, PlaceCategory> ORIGINAL_PLACES = Map.ofEntries(
    Map.entry("El Sanjuanino", PlaceCategory.RESTAURANT),
    Map.entry("La Viruta", PlaceCategory.NIGHTLIFE),
    Map.entry("MALBA", PlaceCategory.MUSEUM),
    Map.entry("Plaza Serrano", PlaceCategory.SHOPPING),
    Map.entry("Cafe Tortoni", PlaceCategory.CAFE),
    Map.entry("Parque Tres de Febrero", PlaceCategory.PARK),
    Map.entry("El Ateneo Grand Splendid", PlaceCategory.CULTURE),
    Map.entry("Cerveceria General San Martin", PlaceCategory.BAR),
    Map.entry("Planetario Galileo Galilei", PlaceCategory.CULTURE),
    Map.entry("Parrilla Don Julio", PlaceCategory.RESTAURANT)
  );

  private PlaceRepository placeRepositoryMock;
  private PlaceDataSeeder seeder;

  @BeforeEach
  public void init() {
    this.placeRepositoryMock = mock(PlaceRepository.class);
    this.seeder = new PlaceDataSeeder(this.placeRepositoryMock);
    when(this.placeRepositoryMock.count()).thenReturn(0L);
  }

  @Test
  public void elCatalogoEstaVacioNoSiembraNada() {
    // given: la base ya tiene lugares (corrida previa)
    when(this.placeRepositoryMock.count()).thenReturn(5L);

    // when
    this.seeder.ensureSeeded();

    // then
    verify(this.placeRepositoryMock, never()).save(any(Place.class));
  }

  @Test
  public void siembraElDatasetCompletoDeDoceLugares() {
    // when
    this.seeder.ensureSeeded();

    // then
    verify(this.placeRepositoryMock, times(SEEDED_TOTAL)).save(any(Place.class));
    List<Place> saved = savedPlaces();
    assertThat(saved, hasSize(SEEDED_TOTAL));
    assertThat(saved, everyItem(notNullValue()));
  }

  @Test
  public void cadaCategoriaTieneAlMenosUnLugar() {
    // when
    this.seeder.ensureSeeded();

    // then: las 10 categorias de PlaceCategory aparecen al menos una vez
    List<PlaceCategory> categories = savedPlaces().stream().map(Place::getCategory).toList();
    for (PlaceCategory category : PlaceCategory.values()) {
      assertThat(categories.contains(category), is(true));
    }
  }

  @Test
  public void losDiezLugaresOriginalesSiguenConSuNombreYCategoria() {
    // when
    this.seeder.ensureSeeded();

    // then
    Map<String, Place> byName = savedPlaces()
      .stream()
      .collect(Collectors.toMap(Place::getName, Function.identity()));
    // U-08: los 10 originales siguen presentes (subset, no el set completo: el catalogo tiene 12)
    for (Map.Entry<String, PlaceCategory> original : ORIGINAL_PLACES.entrySet()) {
      Place place = byName.get(original.getKey());
      assertThat("falta " + original.getKey(), place, is(notNullValue()));
      assertThat(place.getCategory(), is(equalTo(original.getValue())));
    }
  }

  @Test
  public void ningunLugarDelCatalogoSeteaImageUrl() {
    // when
    this.seeder.ensureSeeded();

    // then: todos null, el placeholder es el default (U-09)
    for (Place place : savedPlaces()) {
      assertThat(place.getImageUrl(), is(nullValue()));
    }
  }

  @Test
  public void cadaLugarSembradoNaceConLaDuracionTipicaDeSuCategoria() {
    // when
    this.seeder.ensureSeeded();

    // then: el oraculo es la misma calculadora, no un numero escrito a mano
    for (Place place : savedPlaces()) {
      assertThat(
        "duracion de " + place.getName(),
        place.getDefaultDurationMinutes(),
        is(equalTo(PlanScheduleCalculator.defaultDurationMinutes(place.getCategory())))
      );
    }
  }

  /**
   * U-45: el pin cae donde dice la direccion. Los puntos de referencia son los de OpenStreetMap
   * (objeto entre parentesis, consultados el 2026-12-26), no los del seeder. Tolerancia: 100 m para
   * una direccion, 300 m para un parque o un estadio, que ocupan varias cuadras.
   */
  @ParameterizedTest(name = "{0}")
  @CsvSource(
    delimiter = '|',
    value = {
      "El Sanjuanino                 | Posadas 1515                       | -34.5872658 | -58.3873858 | 100", // node 3430950457
      "MALBA                         | Av. Figueroa Alcorta 3415          | -34.5768817 | -58.4033919 | 100", // way 23621021
      "Plaza Serrano                 | Serrano y Honduras, Palermo        | -34.5887550 | -58.4301669 | 100", // way 28075876
      "Cafe Tortoni                  | Av. de Mayo 825                    | -34.6086934 | -58.3781432 | 100", // node 340141702
      "Parque Tres de Febrero        | Av. Iraola y Av. Pedro Montt, Palermo | -34.5729188 | -58.4157043 | 300", // cruce de way 220822283 y 22697709
      "El Ateneo Grand Splendid      | Av. Santa Fe 1860                  | -34.5959828 | -58.3942623 | 100", // node 341120136
      "Cerveceria General San Martin | Av. Corrientes 1475                | -34.6039496 | -58.3875538 | 100", // altura sobre way 265352925
      "Planetario Galileo Galilei    | Av. Sarmiento y Belisario Roldán   | -34.5696486 | -58.4117210 | 100", // way 1224777740
      "Obelisco de Buenos Aires      | Av. 9 de Julio y Corrientes        | -34.6037093 | -58.3816296 | 100", // way 1332861812
      "Estadio Monumental            | Av. Figueroa Alcorta 7597          | -34.5452932 | -58.4497385 | 300", // relation 1646999
    }
  )
  public void cadaPinEstaEnSuDireccion(
    String name,
    String address,
    double latitude,
    double longitude,
    double toleranceMeters
  ) {
    this.seeder.ensureSeeded();

    Place place = named(name, savedPlaces());
    assertThat(place.getAddress(), is(equalTo(address)));
    assertThat(metersBetween(place, latitude, longitude), is(lessThanOrEqualTo(toleranceMeters)));
  }

  /** U-46: los dos lugares que estan en el recorte de Palermo del repo se miden contra el. */
  @ParameterizedTest(name = "{0}")
  @CsvSource({ "La Viruta, La Viruta Tango", "Parrilla Don Julio, Don Julio" })
  public void losLugaresDelRecorteDePalermoCoincidenConEl(String name, String poiName)
    throws IOException {
    this.seeder.ensureSeeded();

    JsonNode poi = snapshotPoi(poiName);
    assertThat(
      metersBetween(
        named(name, savedPlaces()),
        poi.get("latitude").asDouble(),
        poi.get("longitude").asDouble()
      ),
      is(lessThanOrEqualTo(100.0))
    );
  }

  /** U-47: una base sembrada antes recibe la direccion y el punto buenos, y nada mas cambia. */
  @Test
  public void unCatalogoSembradoAntesQuedaIgualQueUnoNuevo() {
    // given: lo que dejaba la version anterior del seeder, con un telefono cargado desde el ABM
    List<Place> existing = formerCatalogue();
    existing.forEach(place -> place.setPhone("4000-0000"));
    givenExistingCatalogue(existing);

    // when
    this.seeder.ensureSeeded();

    // then: solo se guardan las filas corregidas, cada una con los datos del catalogo de hoy
    verify(this.placeRepositoryMock, times(existing.size())).save(any(Place.class));
    assertThat(existing, everyItem(hasProperty("phone", equalTo("4000-0000"))));
    Map<String, Place> fresh = freshCatalogue();
    for (Place place : existing) {
      Place expected = fresh.get(place.getName());
      if (expected != null) {
        assertThat(place.getAddress(), is(equalTo(expected.getAddress())));
        assertThat(place.getLatitude(), is(equalTo(expected.getLatitude())));
        assertThat(place.getLongitude(), is(equalTo(expected.getLongitude())));
      }
    }
    // Los dos bares del plan de muestra compartian el punto del Obelisco.
    assertThat(named("Bar Ideal", existing).getAddress(), is("Suipacha 384"));
    assertThat(
      metersBetween(named("Bar Ideal", existing), -34.6038927, -58.3797262), // way 667631388
      is(lessThanOrEqualTo(100.0))
    );
    assertThat(named("Confiteria del Molino", existing).getAddress(), is("Av. Rivadavia 1801"));
    assertThat(
      metersBetween(named("Confiteria del Molino", existing), -34.6090673, -58.3921708), // node 2710029946
      is(lessThanOrEqualTo(100.0))
    );
  }

  /** U-48: el segundo arranque no encuentra nada que corregir. */
  @Test
  public void corregirDosVecesNoEscribeNadaLaSegunda() {
    List<Place> existing = formerCatalogue();
    givenExistingCatalogue(existing);
    this.seeder.ensureSeeded();
    clearInvocations(this.placeRepositoryMock);

    new PlaceDataSeeder(this.placeRepositoryMock).ensureSeeded();

    verify(this.placeRepositoryMock, never()).save(any(Place.class));
  }

  /** U-49: alcanza con que alguien haya tocado el nombre, la direccion o el punto. */
  @Test
  public void unLugarEditadoQuedaComoEsta() {
    Place renamed = named("MALBA", formerCatalogue());
    renamed.setName("Museo MALBA");
    Place readdressed = named("La Viruta", formerCatalogue());
    readdressed.setAddress("Armenia 1366, primer piso");
    Place moved = named("El Sanjuanino", formerCatalogue());
    moved.setLatitude(-34.59);
    Place unlocated = named("Plaza Serrano", formerCatalogue());
    unlocated.setLatitude(null);
    unlocated.setLongitude(null);
    Place unaddressed = named("Cafe Tortoni", formerCatalogue());
    unaddressed.setAddress(null);
    givenExistingCatalogue(List.of(renamed, readdressed, moved, unlocated, unaddressed));

    this.seeder.ensureSeeded();

    verify(this.placeRepositoryMock, never()).save(any(Place.class));
    assertThat(renamed.getLatitude(), is(-34.5833));
    assertThat(readdressed.getLatitude(), is(-34.6025));
    assertThat(moved.getAddress(), is("Av. del Libertador 1234"));
  }

  /** Las filas del catalogo anterior que tenian mal el punto o la direccion. */
  private static List<Place> formerCatalogue() {
    return new ArrayList<>(
      List.of(
        place("El Sanjuanino", "Av. del Libertador 1234", -34.5895, -58.4095),
        place("La Viruta", "Armenia 1366", -34.6025, -58.4185),
        place("MALBA", "Av. Figueroa Alcorta 3415", -34.5833, -58.3928),
        place("Plaza Serrano", "Plaza Cortazar, Palermo", -34.5818, -58.4187),
        place("Cafe Tortoni", "Av. de Mayo 825", -34.6083, -58.3722),
        place("Parque Tres de Febrero", "Palermo", -34.5747, -58.4103),
        place("El Ateneo Grand Splendid", "Av. Santa Fe 1860", -34.5967, -58.3817),
        place("Cerveceria General San Martin", "Av. Corrientes 1475", -34.6033, -58.3817),
        place("Planetario Galileo Galilei", "Av. Sarmiento s/n", -34.5725, -58.4172),
        place("Parrilla Don Julio", "Guatemala 4699", -34.5892, -58.4262),
        place("Obelisco de Buenos Aires", "Av. 9 de Julio y Corrientes", -34.6054, -58.3815),
        place("Bar Ideal", "Buenos Aires", -34.6037, -58.3816),
        place("Confiteria del Molino", "Buenos Aires", -34.6037, -58.3816)
      )
    );
  }

  private static Place place(String name, String address, double latitude, double longitude) {
    Place place = new Place();
    place.setName(name);
    place.setAddress(address);
    place.setLatitude(latitude);
    place.setLongitude(longitude);
    return place;
  }

  private void givenExistingCatalogue(List<Place> places) {
    when(this.placeRepositoryMock.count()).thenReturn((long) places.size());
    when(this.placeRepositoryMock.findAll()).thenReturn(places);
  }

  private static Map<String, Place> freshCatalogue() {
    PlaceRepository empty = mock(PlaceRepository.class);
    new PlaceDataSeeder(empty).ensureSeeded();
    ArgumentCaptor<Place> captor = ArgumentCaptor.forClass(Place.class);
    verify(empty, times(SEEDED_TOTAL)).save(captor.capture());
    return captor
      .getAllValues()
      .stream()
      .collect(Collectors.toMap(Place::getName, Function.identity()));
  }

  private static Place named(String name, List<Place> places) {
    return places.stream().filter(place -> name.equals(place.getName())).findFirst().orElseThrow();
  }

  private static JsonNode snapshotPoi(String name) throws IOException {
    JsonNode snapshot = new ObjectMapper()
      .readTree(new ClassPathResource("place-snapshot/palermo-pois.json").getInputStream());
    for (JsonNode category : snapshot.get("categories")) {
      for (JsonNode poi : category.get("pois")) {
        if (name.equals(poi.get("name").asText())) {
          return poi;
        }
      }
    }
    throw new IllegalStateException("The snapshot has no " + name);
  }

  /** A la escala de una ciudad alcanza con un plano: el error es menor a un metro. */
  private static double metersBetween(Place place, double latitude, double longitude) {
    double metersPerDegree = 111_195;
    double north = (place.getLatitude() - latitude) * metersPerDegree;
    double east =
      (place.getLongitude() - longitude) * metersPerDegree * Math.cos(Math.toRadians(latitude));
    return Math.hypot(north, east);
  }

  private List<Place> savedPlaces() {
    ArgumentCaptor<Place> captor = ArgumentCaptor.forClass(Place.class);
    verify(this.placeRepositoryMock, times(SEEDED_TOTAL)).save(captor.capture());
    return captor.getAllValues();
  }
}
