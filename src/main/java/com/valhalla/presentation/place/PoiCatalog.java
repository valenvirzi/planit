package com.valhalla.presentation.place;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.MapPoi;
import com.valhalla.domain.place.MapPoiRepository;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.domain.place.PoiStatus;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.validation.Validator;

/**
 * Pasa puntos guardados del importador al catálogo sin abrir el form. Los datos salen de la fila
 * {@code poi}: del navegador solo llega qué puntos se eligieron.
 *
 * <p>Vive acá y no en infrastructure porque un punto entra con las mismas reglas que el form, que
 * son las de {@link EditPlaceRequest}. Cada lugar se guarda en su propia transacción: uno que falla
 * no se lleva a los demás.
 */
@Component
public class PoiCatalog {

  private static final Logger LOGGER = Logger.getLogger(PoiCatalog.class.getName());

  private final MapPoiRepository mapPoiRepository;
  private final PlaceService placeService;
  private final Validator validator;

  @Autowired
  public PoiCatalog(
    MapPoiRepository mapPoiRepository,
    PlaceService placeService,
    @Qualifier("mvcValidator") Validator validator
  ) {
    this.mapPoiRepository = mapPoiRepository;
    this.placeService = placeService;
    this.validator = validator;
  }

  /** Qué pasó con un punto elegido. */
  public enum Outcome {
    CREATED,
    /** Ya era un lugar: queda como estaba, con lo que el admin haya editado. */
    EXISTING,
    /** Le falta algo que el catálogo exige: se termina en el form. */
    INCOMPLETE,
    /** No es un punto guardado, o Overpass lo dio de baja. */
    MISSING,
    FAILED,
  }

  /**
   * @param placeId el lugar que representa al punto, si lo hay
   */
  public record Result(String key, Outcome outcome, UUID placeId) {}

  /** Un resultado por punto, en el orden en que llegaron; una clave repetida cuenta una vez. */
  public List<Result> createPlaces(Collection<String> keys) {
    Set<String> chosen = new LinkedHashSet<>(keys);
    Map<String, UUID> saved = placeService.savedPlaceIds(chosen);
    Map<String, MapPoi> stored = mapPoiRepository
      .findBySourceKeys(chosen)
      .stream()
      .filter(poi -> poi.getStatus() == PoiStatus.ACTIVE)
      .collect(Collectors.toMap(MapPoi::getSourceKey, Function.identity()));
    return chosen
      .stream()
      .map(key ->
        saved.containsKey(key)
          ? new Result(key, Outcome.EXISTING, saved.get(key))
          : create(key, stored.get(key))
      )
      .toList();
  }

  private Result create(String key, MapPoi poi) {
    if (poi == null) {
      return new Result(key, Outcome.MISSING, null);
    }
    EditPlaceRequest request = requestOf(poi);
    // Sin identidad de OSM el catálogo no podría reconocer el punto la próxima vez, y sin ciudad no
    // se sabría dónde mostrarlo.
    if (
      request.getExternalId() == null ||
      validator.validateObject(request).hasErrors() ||
      request.getCity() == null
    ) {
      return new Result(key, Outcome.INCOMPLETE, null);
    }
    try {
      return placeService
        .createIfNew(request)
        .map(place -> new Result(key, Outcome.CREATED, place.getId()))
        .orElseGet(() -> existingOrFailed(key));
    } catch (RuntimeException exception) {
      if (LOGGER.isLoggable(Level.WARNING)) {
        LOGGER.log(Level.WARNING, "Could not create the place of " + key, exception);
      }
      return existingOrFailed(key);
    }
  }

  /** Otro pedido pudo haberlo creado entre la búsqueda y el guardado. */
  private Result existingOrFailed(String key) {
    UUID placeId = placeService.savedPlaceIds(List.of(key)).get(key);
    return new Result(key, placeId == null ? Outcome.FAILED : Outcome.EXISTING, placeId);
  }

  private static EditPlaceRequest requestOf(MapPoi poi) {
    PoiView view = PoiView.from(poi, null);
    EditPlaceRequest request = new EditPlaceRequest();
    request.setName(view.name());
    request.setCategory(view.category());
    request.setAddress(view.address());
    request.setLatitude(view.latitude());
    request.setLongitude(view.longitude());
    if (view.latitude() != null && view.longitude() != null) {
      request.setCity(City.at(view.latitude(), view.longitude()).orElse(null));
    }
    request.setOpeningHours(view.openingHours());
    request.setPhone(view.phone());
    request.setWebsite(view.website());
    request.setExternalId(view.externalId());
    return request;
  }
}
