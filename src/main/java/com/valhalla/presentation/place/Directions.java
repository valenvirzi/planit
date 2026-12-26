package com.valhalla.presentation.place;

import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

/**
 * [MAPS] El link de "Cómo llegar" en lo que se renderiza en el servidor. Los templates lo llaman
 * como {@code @directions.url(...)}. Es el par de {@code directionsUrl} en lib/places-map.js; si
 * cambia uno, cambia el otro.
 */
@Component("directions")
public class Directions {

  private static final String MAPS_URL = "https://www.google.com/maps/dir/?api=1&destination=";

  /**
   * El destino es la dirección escrita y no la coordenada, que en el catálogo no siempre coincide
   * con ella; el nombre va adelante para que una dirección vaga ("Palermo") se resuelva. Un lugar
   * sin dirección va a sus coordenadas.
   *
   * @return la URL, o {@code null} si el lugar no tiene ni una cosa ni la otra
   */
  public String url(String name, String address, Double latitude, Double longitude) {
    if (address != null && !address.isBlank()) {
      return to(((name == null ? "" : name) + " " + address).trim());
    }
    return latitude == null || longitude == null ? null : to(latitude + "," + longitude);
  }

  private static String to(String destination) {
    return MAPS_URL + UriUtils.encode(destination, StandardCharsets.UTF_8);
  }
}
