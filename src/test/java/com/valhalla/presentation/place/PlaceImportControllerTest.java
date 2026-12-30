package com.valhalla.presentation.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.valhalla.domain.place.OverpassClient;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.infrastructure.place.PoiIngestService;
import com.valhalla.presentation.city.CityLabels;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;

public class PlaceImportControllerTest {

  /** Como JSON y no como la pagina de error: el importador lee HTML como una sesion vencida. */
  @Test
  public void shouldAnswerASentenceWhenThePlacesCannotBeCreated() {
    PoiCatalog poiCatalog = mock(PoiCatalog.class);
    when(poiCatalog.createPlaces(anyCollection()))
      .thenThrow(new DataAccessResourceFailureException("no database"));
    PlaceImportController controller = new PlaceImportController(
      mock(OverpassClient.class),
      mock(PoiIngestService.class),
      mock(PlaceService.class),
      poiCatalog,
      new CityLabels(),
      15
    );
    LinkedMultiValueMap<String, String> params = new LinkedMultiValueMap<>();
    params.put("key", List.of("osm:node/1"));

    ResponseEntity<Object> response = controller.createPlaces(params);

    assertThat(response.getStatusCode(), is(HttpStatus.INTERNAL_SERVER_ERROR));
    assertThat(
      response.getBody(),
      is(Map.of("error", "No se pudieron crear los lugares. Probá de nuevo."))
    );
  }
}
