package com.valhalla.presentation.plan;

import com.valhalla.domain.place.City;
import com.valhalla.domain.plan.TransportMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;

public class PlanRequest { // NOPMD — intentional: 11 fields vs maxfields=10; it is the wizard form, one field per control

  @NotBlank(message = "{plan-form.validation.name.required}")
  @Size(max = 255, message = "{plan-form.validation.name.too-long}")
  private String name;

  @Size(max = 2048, message = "{plan-form.validation.description.too-long}")
  private String description;

  // La fecha es la base del itinerario: sin ella no hay jornada donde ubicar las paradas, asi
  // que el plan no se puede crear.
  @NotNull(message = "{plan-form.validation.date.required}")
  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
  private LocalDate eventDate;

  @DateTimeFormat(pattern = "HH:mm")
  private LocalTime eventTime;

  // Ventana de cada jornada y modo de traslado con los que el planificador arma el horario.
  @DateTimeFormat(pattern = "HH:mm")
  private LocalTime dayEndTime;

  private TransportMode transportMode;

  private Boolean isPublic;

  // La que muestra el formulario: el plan queda en ella aunque se cambie de ciudad en otra pestaña.
  private City city;

  // El borrador del wizard: la página lo repite si reintenta un alta sin respuesta.
  private UUID draftId;

  @jakarta.validation.Valid
  private com.valhalla.domain.plan.PlanSettings settings =
    new com.valhalla.domain.plan.PlanSettings();

  public com.valhalla.domain.plan.PlanSettings getSettings() {
    return settings;
  }

  public void setSettings(com.valhalla.domain.plan.PlanSettings settings) {
    this.settings = settings;
  }

  private List<@Valid PlanPlaceRequest> places = new ArrayList<>();

  public PlanRequest() {}

  public PlanRequest(String name, String description, LocalDate eventDate, Boolean isPublic) {
    this.name = name;
    this.description = description;
    this.eventDate = eventDate;
    this.isPublic = isPublic;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public LocalDate getEventDate() {
    return eventDate;
  }

  public void setEventDate(LocalDate eventDate) {
    this.eventDate = eventDate;
  }

  public LocalTime getEventTime() {
    return eventTime;
  }

  public void setEventTime(LocalTime eventTime) {
    this.eventTime = eventTime;
  }

  public LocalTime getDayEndTime() {
    return dayEndTime;
  }

  public void setDayEndTime(LocalTime dayEndTime) {
    this.dayEndTime = dayEndTime;
  }

  public TransportMode getTransportMode() {
    return transportMode;
  }

  public void setTransportMode(TransportMode transportMode) {
    this.transportMode = transportMode;
  }

  public Boolean getIsPublic() {
    return isPublic;
  }

  public void setIsPublic(Boolean isPublic) {
    this.isPublic = isPublic;
  }

  public City getCity() {
    return city;
  }

  public void setCity(City city) {
    this.city = city;
  }

  public UUID getDraftId() {
    return draftId;
  }

  public void setDraftId(UUID draftId) {
    this.draftId = draftId;
  }

  public List<PlanPlaceRequest> getPlaces() {
    return places;
  }

  public void setPlaces(List<PlanPlaceRequest> places) {
    this.places = places;
  }
}
