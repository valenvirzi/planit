package com.valhalla.presentation.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.MapPoi;
import com.valhalla.domain.place.MapPoiRepository;
import com.valhalla.domain.place.OsmPoi;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.domain.place.PoiStatus;
import com.valhalla.presentation.place.PoiCatalog.Outcome;
import com.valhalla.presentation.place.PoiCatalog.Result;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

/** Qué pasa con cada punto elegido en el importador. */
public class PoiCatalogTest {

  private static final String KEY = "osm:node/1";
  private static final UUID PLACE_ID = UUID.fromString("0192f0a1-0000-7000-8000-000000000001");

  private MapPoiRepository mapPoiRepository;
  private PlaceService placeService;
  private PoiCatalog catalog;

  @BeforeEach
  public void setUp() {
    this.mapPoiRepository = mock(MapPoiRepository.class);
    this.placeService = mock(PlaceService.class);
    LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
    validator.afterPropertiesSet();
    this.catalog = new PoiCatalog(mapPoiRepository, placeService, validator);
    when(placeService.savedPlaceIds(anyCollection())).thenReturn(Map.of());
  }

  @Test
  public void shouldCreateThePlaceWithTheStoredData() {
    storedPois(poi("Parrilla del Puerto", -34.6037));
    when(placeService.createIfNew(any())).thenReturn(Optional.of(savedPlace()));

    List<Result> results = catalog.createPlaces(List.of(KEY));

    assertThat(results, contains(new Result(KEY, Outcome.CREATED, PLACE_ID)));
    ArgumentCaptor<EditPlaceRequest> request = ArgumentCaptor.forClass(EditPlaceRequest.class);
    verify(placeService).createIfNew(request.capture());
    EditPlaceRequest sent = request.getValue();
    assertThat(sent.getName(), is("Parrilla del Puerto"));
    assertThat(sent.getCategory(), is(PlaceCategory.RESTAURANT));
    assertThat(sent.getAddress(), is("Av. Corrientes 1234"));
    assertThat(sent.getLatitude(), is(-34.6037));
    assertThat(sent.getLongitude(), is(-58.3816));
    assertThat(sent.getOpeningHours(), is("Mo-Su 12:00-23:00"));
    assertThat(sent.getPhone(), is("+54 11 4444-5555"));
    assertThat(sent.getWebsite(), is("https://parrilla.example.com"));
    assertThat(sent.getExternalId(), is(KEY));
    assertThat("la del punto", sent.getCity(), is(City.BUENOS_AIRES));
  }

  @Test
  public void shouldCreateOnePlaceForARepeatedKey() {
    storedPois(poi("Parrilla del Puerto", -34.6037));
    when(placeService.createIfNew(any())).thenReturn(Optional.of(savedPlace()));

    List<Result> results = catalog.createPlaces(List.of(KEY, KEY));

    assertThat(results, contains(new Result(KEY, Outcome.CREATED, PLACE_ID)));
    verify(placeService).createIfNew(any());
  }

  @Test
  public void shouldLeaveAPointThatIsAlreadyAPlaceUntouched() {
    storedPois(poi("Parrilla del Puerto", -34.6037));
    when(placeService.savedPlaceIds(anyCollection())).thenReturn(Map.of(KEY, PLACE_ID));

    assertThat(
      catalog.createPlaces(List.of(KEY)),
      contains(new Result(KEY, Outcome.EXISTING, PLACE_ID))
    );
    verify(placeService, never()).createIfNew(any());
  }

  /** El otro pedido llegó primero: antes de escribir, o entre la búsqueda y el commit. */
  @Test
  public void shouldReportThePlaceThatAnotherRequestCreatedMeanwhile() {
    storedPois(poi("Parrilla del Puerto", -34.6037));
    when(placeService.savedPlaceIds(anyCollection()))
      .thenReturn(Map.of())
      .thenReturn(Map.of(KEY, PLACE_ID));
    when(placeService.createIfNew(any())).thenReturn(Optional.empty());

    assertThat(
      catalog.createPlaces(List.of(KEY)),
      contains(new Result(KEY, Outcome.EXISTING, PLACE_ID))
    );

    when(placeService.savedPlaceIds(anyCollection()))
      .thenReturn(Map.of())
      .thenReturn(Map.of(KEY, PLACE_ID));
    when(placeService.createIfNew(any())).thenThrow(new DataIntegrityViolationException("unique"));

    assertThat(
      catalog.createPlaces(List.of(KEY)),
      contains(new Result(KEY, Outcome.EXISTING, PLACE_ID))
    );
  }

  @Test
  public void shouldKeepGoingWhenOnePlaceCannotBeSaved() {
    MapPoi second = poi("Segunda", -34.61);
    second.setSourceKey("osm:node/2");
    storedPois(poi("Parrilla del Puerto", -34.6037), second);
    when(placeService.createIfNew(any()))
      .thenThrow(new DataIntegrityViolationException("too long"))
      .thenReturn(Optional.of(savedPlace()));

    assertThat(
      catalog.createPlaces(List.of(KEY, "osm:node/2")),
      contains(
        new Result(KEY, Outcome.FAILED, null),
        new Result("osm:node/2", Outcome.CREATED, PLACE_ID)
      )
    );
  }

  @Test
  public void shouldNotSaveAPointWithoutWhatTheCatalogueRequires() {
    MapPoi withoutName = poi("  ", -34.6037);
    MapPoi withoutLatitude = poi("Sin punto", null);
    withoutLatitude.setSourceKey("osm:node/2");
    MapPoi outsideEveryCity = poi("Lejos", -32.95);
    outsideEveryCity.setSourceKey("osm:node/3");
    MapPoi withoutIdentity = poi("Sin identidad", -34.6037);
    withoutIdentity.setSourceKey("fallback:Sin identidad@-34.6037,-58.3816");
    storedPois(withoutName, withoutLatitude, outsideEveryCity, withoutIdentity);

    assertThat(
      catalog.createPlaces(
        List.of(KEY, "osm:node/2", "osm:node/3", withoutIdentity.getSourceKey())
      ),
      contains(
        new Result(KEY, Outcome.INCOMPLETE, null),
        new Result("osm:node/2", Outcome.INCOMPLETE, null),
        new Result("osm:node/3", Outcome.INCOMPLETE, null),
        new Result(withoutIdentity.getSourceKey(), Outcome.INCOMPLETE, null)
      )
    );
    verify(placeService, never()).createIfNew(any());
  }

  @Test
  public void shouldReportAKeyThatIsNotAnActiveStoredPoint() {
    MapPoi removed = poi("Cerrado", -34.6037);
    removed.setStatus(PoiStatus.REMOVED);
    storedPois(removed);

    assertThat(
      catalog.createPlaces(List.of(KEY, "osm:node/404")),
      contains(
        new Result(KEY, Outcome.MISSING, null),
        new Result("osm:node/404", Outcome.MISSING, null)
      )
    );
    verify(placeService, never()).createIfNew(any());
  }

  private void storedPois(MapPoi... pois) {
    when(mapPoiRepository.findBySourceKeys(anyCollection())).thenReturn(List.of(pois));
  }

  private static Place savedPlace() {
    Place place = new Place();
    place.setId(PLACE_ID);
    return place;
  }

  private static MapPoi poi(String name, Double latitude) {
    OsmPoi poi = new OsmPoi(
      name,
      "Av. Corrientes 1234",
      latitude,
      -58.3816,
      "Mo-Su 12:00-23:00",
      "+54 11 4444-5555",
      "https://parrilla.example.com",
      "amenity",
      "restaurant",
      "node",
      1L
    );
    return MapPoi.from(poi, PlaceCategory.RESTAURANT, "amenity", "restaurant");
  }
}
