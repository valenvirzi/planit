package com.valhalla.presentation.place;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import org.junit.jupiter.api.Test;

public class DirectionsTest {

  private static final String MAPS = "https://www.google.com/maps/dir/?api=1&destination=";

  private final Directions directions = new Directions();

  @Test
  public void shouldGoToTheNameAndTheAddressAndNotToTheCoordinates() {
    assertThat(
      directions.url("El Sanjuanino", "Av. del Libertador 1234", -34.5895, -58.4095),
      is(equalTo(MAPS + "El%20Sanjuanino%20Av.%20del%20Libertador%201234"))
    );
  }

  @Test
  public void shouldUseTheCoordinatesOfAPlaceWithoutAddress() {
    assertThat(
      directions.url("Reserva Ecológica", " ", -34.6, -58.35),
      is(equalTo(MAPS + "-34.6%2C-58.35"))
    );
    assertThat(
      directions.url("Reserva Ecológica", null, -34.6, -58.35),
      is(equalTo(MAPS + "-34.6%2C-58.35"))
    );
  }

  @Test
  public void shouldNotLinkAPlaceWithoutAddressNorCoordinates() {
    assertThat(directions.url("Algún lado", null, null, null), is(nullValue()));
    assertThat(directions.url("Algún lado", "", -34.6, null), is(nullValue()));
  }

  @Test
  public void shouldKeepTheWholeDestinationInsideTheParameter() {
    assertThat(
      directions.url("Bar \"A&B\" #1 <script>", "Calle 1+2", null, null),
      is(equalTo(MAPS + "Bar%20%22A%26B%22%20%231%20%3Cscript%3E%20Calle%201%2B2"))
    );
  }

  @Test
  public void shouldAcceptAnAddressWithoutName() {
    assertThat(directions.url(null, "Calle 1", null, null), is(equalTo(MAPS + "Calle%201")));
  }
}
