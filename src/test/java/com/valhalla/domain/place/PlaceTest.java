package com.valhalla.domain.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class PlaceTest {

  @Test
  public void shouldStoreTheImageUrl() {
    Place place = new Place();

    place.setImageUrl("https://example.test/place.jpg");

    assertThat(place.getImageUrl(), is(equalTo("https://example.test/place.jpg")));
  }

  @Test
  public void shouldStoreTheDefaultDurationMinutes() {
    Place place = new Place();

    place.setDefaultDurationMinutes(45);

    assertThat(place.getDefaultDurationMinutes(), is(equalTo(45)));
  }

  /** Ni un seeder ni un importador futuro arman un lugar en un punto que no existe. */
  @ParameterizedTest
  @ValueSource(doubles = { 90.1, -90.1, Double.NaN, Double.POSITIVE_INFINITY })
  public void shouldRejectALatitudeOutsideTheWorld(double latitude) {
    Place place = new Place();

    assertThrows(IllegalArgumentException.class, () -> place.setLatitude(latitude));
  }

  @ParameterizedTest
  @ValueSource(doubles = { 180.1, -180.1, Double.NaN, Double.NEGATIVE_INFINITY })
  public void shouldRejectALongitudeOutsideTheWorld(double longitude) {
    Place place = new Place();

    assertThrows(IllegalArgumentException.class, () -> place.setLongitude(longitude));
  }

  @Test
  public void shouldAcceptTheLimitsAndAPlaceWithoutLocation() {
    Place place = new Place();

    place.setLatitude(-90.0);
    place.setLongitude(180.0);
    assertThat(place.getLatitude(), is(-90.0));
    assertThat(place.getLongitude(), is(180.0));

    place.setLatitude(null);
    place.setLongitude(null);
    assertThat(place.getLatitude(), is(nullValue()));
    assertThat(place.getLongitude(), is(nullValue()));
  }
}
