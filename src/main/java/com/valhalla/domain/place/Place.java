package com.valhalla.domain.place;

import com.valhalla.domain.plan.UuidVersion7Generator;
import com.valhalla.language.TranslatableText;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "places")
public class Place extends TranslatableText { // NOPMD — intencional: 13 campos vs maxfields=10; los 5 extra (openingHours, phone, website, externalId, defaultDurationMinutes) son columnas opcionales, un getter/setter cada una, sin comportamiento.

  private static final double MAX_LATITUDE = 90;
  private static final double MAX_LONGITUDE = 180;

  @Id
  @UuidGenerator(algorithm = UuidVersion7Generator.class)
  private UUID id;

  @NotNull(message = "Category is required")
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private PlaceCategory category;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  @ColumnDefault(City.ORIGINAL_COLUMN_DEFAULT)
  private City city = City.ORIGINAL;

  // Duracion tipica de la visita, en minutos. El planificador la usa cuando la parada del
  // itinerario no define una duracion propia.
  @Column(name = "default_duration_minutes")
  private Integer defaultDurationMinutes;

  private String address;

  @Column(name = "image_url")
  private String imageUrl;

  /** Null si la foto no pide que se diga de quién es. */
  @Embedded
  private PhotoCredit photoCredit;

  // Pueden faltar en una fila vieja, y entonces el lugar no se dibuja en el mapa. El rango lo
  // cuidan los setters y no una anotacion: Hibernate valida la fila entera en cada update, y
  // PlanScheduleBackfill reescribe lugares viejos al arrancar.
  private Double latitude;
  private Double longitude;

  // Opcionales (nullable), como address: el importador de OpenStreetMap las trae y el ABM
  // las edita. Sin @Lob por la razon documentada en TranslatableText.
  @Column(name = "opening_hours")
  private String openingHours;

  private String phone;

  private String website;

  // Identidad del POI de origen tal como la arma el importador ("osm:<tipo>/<id>"). Con ella el
  // alta reconoce el mismo punto elegido dos veces; en un lugar hecho a mano queda null. Unique:
  // una fila por POI importado.
  @Column(name = "external_id", unique = true, length = 255)
  private String externalId;

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  @Override
  @NotBlank(message = "Name is required")
  public String getName() {
    return super.getName();
  }

  public PlaceCategory getCategory() {
    return category;
  }

  public void setCategory(PlaceCategory category) {
    this.category = category;
  }

  public City getCity() {
    return city;
  }

  public void setCity(City city) {
    this.city = city;
  }

  public Integer getDefaultDurationMinutes() {
    return defaultDurationMinutes;
  }

  public void setDefaultDurationMinutes(Integer defaultDurationMinutes) {
    this.defaultDurationMinutes = defaultDurationMinutes;
  }

  public String getAddress() {
    return address;
  }

  public void setAddress(String address) {
    this.address = address;
  }

  public String getImageUrl() {
    return imageUrl;
  }

  /** Otra foto es de otra persona: el crédito de la anterior no la acompaña. */
  public void setImageUrl(String imageUrl) {
    if (!Objects.equals(imageUrl, this.imageUrl)) {
      setPhotoCredit(null);
    }
    this.imageUrl = imageUrl;
  }

  public PhotoCredit getPhotoCredit() {
    return photoCredit;
  }

  public void setPhotoCredit(PhotoCredit photoCredit) {
    this.photoCredit = photoCredit;
  }

  public Double getLatitude() {
    return latitude;
  }

  public void setLatitude(Double latitude) {
    this.latitude = requireWithin(MAX_LATITUDE, latitude);
  }

  public Double getLongitude() {
    return longitude;
  }

  public void setLongitude(Double longitude) {
    this.longitude = requireWithin(MAX_LONGITUDE, longitude);
  }

  public String getOpeningHours() {
    return openingHours;
  }

  public void setOpeningHours(String openingHours) {
    this.openingHours = openingHours;
  }

  public String getPhone() {
    return phone;
  }

  public void setPhone(String phone) {
    this.phone = phone;
  }

  public String getWebsite() {
    return website;
  }

  public void setWebsite(String website) {
    this.website = website;
  }

  public String getExternalId() {
    return externalId;
  }

  public void setExternalId(String externalId) {
    this.externalId = externalId;
  }

  /** Escrito en positivo para rechazar tambien NaN, que no es menor ni mayor que nada. */
  private static Double requireWithin(double limit, Double coordinate) {
    if (coordinate == null || Math.abs(coordinate) <= limit) {
      return coordinate;
    }
    throw new IllegalArgumentException("Coordinate out of range: " + coordinate);
  }
}
