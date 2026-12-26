package com.valhalla.presentation.plan;

import com.valhalla.domain.exception.ItineraryChangedException;
import com.valhalla.domain.exception.PlanNotFoundException;
import com.valhalla.domain.exception.VisitDurationOutOfRangeException;
import com.valhalla.domain.plan.TransportMode;
import com.valhalla.domain.planplace.PlanPlace;
import com.valhalla.domain.planplace.PlanPlaceService;
import com.valhalla.domain.planplace.PlanPlaceUpdate;
import jakarta.validation.Valid;
import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/plans/{planId}/places")
public class PlanPlaceRestController {

  private final PlanPlaceService service;

  public PlanPlaceRestController(PlanPlaceService service) {
    this.service = service;
  }

  @GetMapping
  public List<ItineraryEntry> getItinerary(@PathVariable UUID planId, Principal principal) {
    String email = principal == null ? null : principal.getName();
    return service
      .getItinerary(planId, email)
      .stream()
      .map(entry -> ItineraryEntry.from(entry, entry.getDescriptionFor(email)))
      .toList();
  }

  @PostMapping
  public ItineraryEntry addPlace(
    @PathVariable UUID planId,
    @RequestParam UUID placeId,
    Principal principal
  ) {
    return ItineraryEntry.from(service.addPlaceToPlan(planId, placeId, principal.getName()));
  }

  @PutMapping("/{id}")
  public ItineraryEntry updatePlanPlace(
    @PathVariable UUID planId,
    @PathVariable UUID id,
    @Valid @RequestBody PlanPlaceUpdateRequest request,
    Principal principal
  ) {
    return ItineraryEntry.from(
      service.updatePlanPlace(planId, id, toUpdate(request), principal.getName())
    );
  }

  /** Deshacer una baja: la parada vuelve entera a su lugar en un solo pedido. */
  @PostMapping("/restore")
  public ItineraryEntry restorePlace(
    @PathVariable UUID planId,
    @Valid @RequestBody PlanPlaceRestoreRequest request,
    Principal principal
  ) {
    return ItineraryEntry.from(
      service.restorePlace(
        planId,
        request.placeId(),
        request.position(),
        toUpdate(request.visit()),
        principal.getName()
      )
    );
  }

  private static PlanPlaceUpdate toUpdate(PlanPlaceUpdateRequest request) {
    return new PlanPlaceUpdate(
      request.durationMinutes(),
      request.visitDate() == null ? null : LocalDate.parse(request.visitDate()),
      request.visitTime() == null ? null : LocalTime.parse(request.visitTime()),
      // [SCH] Un nombre de modo desconocido lanza IllegalArgumentException, que el handler de
      // abajo traduce a 400 como el resto del cuerpo invalido.
      request.transportModeToNext() == null
        ? null
        : TransportMode.valueOf(request.transportModeToNext()),
      request.travelMinutesToNext(),
      request.description()
    );
  }

  @DeleteMapping("/{id}")
  public void removePlace(@PathVariable UUID planId, @PathVariable UUID id, Principal principal) {
    service.removePlaceFromPlan(planId, id, principal.getName());
  }

  @PostMapping("/reorder")
  public void reorderPlaces(
    @PathVariable UUID planId,
    @RequestBody List<UUID> placeIds,
    Principal principal
  ) {
    service.reorderPlaces(planId, placeIds, principal.getName());
  }

  // REST callers get JSON (GlobalExceptionHandler renders a page), without revealing ownership.
  @ExceptionHandler(PlanNotFoundException.class)
  public ResponseEntity<Map<String, String>> notFound() {
    return ResponseEntity
      .status(HttpStatus.NOT_FOUND)
      .body(Map.of("error", "No encontramos ese plan o esa parada. Recargá la página."));
  }

  /** Otra persona agregó o quitó paradas: la página carga el recorrido nuevo con este status. */
  @ExceptionHandler(ItineraryChangedException.class)
  public ResponseEntity<Map<String, String>> itineraryChanged() {
    return ResponseEntity
      .status(HttpStatus.CONFLICT)
      .body(Map.of("error", "El recorrido cambió mientras tanto. Recargá la página."));
  }

  /** El motivo es para quien edita: dice los límites, que el mensaje genérico no puede dar. */
  @ExceptionHandler(VisitDurationOutOfRangeException.class)
  public ResponseEntity<Map<String, String>> durationOutOfRange(
    VisitDurationOutOfRangeException exception
  ) {
    return badRequest(exception.getMessage());
  }

  /** Lo mismo con la nota: el motivo sale de su propia validación. */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<Map<String, String>> invalidField(
    MethodArgumentNotValidException exception
  ) {
    return exception
      .getFieldErrors()
      .stream()
      .filter(error -> error.getField().endsWith("description"))
      .findFirst()
      .map(error -> badRequest(error.getDefaultMessage()))
      .orElseGet(this::invalid);
  }

  @ExceptionHandler(
    {
      IllegalArgumentException.class,
      DateTimeParseException.class,
      org.springframework.http.converter.HttpMessageNotReadableException.class,
    }
  )
  public ResponseEntity<Map<String, String>> invalid() {
    return badRequest("No se pudo guardar el cambio. Revisá los datos.");
  }

  private static ResponseEntity<Map<String, String>> badRequest(String message) {
    return ResponseEntity.badRequest().body(Map.of("error", message));
  }

  // Returning entities would serialize Plan.administrator (including password) and lazy Hibernate proxies.
  public record ItineraryEntry(
    UUID id,
    UUID placeId,
    String name,
    Integer sortOrder,
    String visitDate,
    String visitTime,
    String description,
    String placeDescription,
    String address,
    String category,
    Double latitude,
    Double longitude,
    Integer defaultDurationMinutes,
    Integer durationMinutes,
    String transportModeToNext,
    Integer travelMinutesToNext,
    boolean timePinned
  ) {
    static ItineraryEntry from(PlanPlace entry) {
      return from(entry, entry.getDescription());
    }

    static ItineraryEntry from(PlanPlace entry, String description) {
      return new ItineraryEntry(
        entry.getId(),
        entry.getPlace().getId(),
        entry.getPlace().getName(),
        entry.getSortOrder(),
        entry.getVisitDate() == null ? null : entry.getVisitDate().toString(),
        entry.getVisitTime() == null ? null : entry.getVisitTime().toString(),
        description,
        entry.getPlace().getDescription(),
        entry.getPlace().getAddress(),
        entry.getPlace().getCategory() == null ? null : entry.getPlace().getCategory().name(),
        entry.getPlace().getLatitude(),
        entry.getPlace().getLongitude(),
        entry.getPlace().getDefaultDurationMinutes(),
        entry.getDurationMinutes(),
        entry.getTransportModeToNext() == null ? null : entry.getTransportModeToNext().name(),
        entry.getTravelMinutesToNext(),
        entry.isTimePinned()
      );
    }
  }
}
