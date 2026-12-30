package com.valhalla.presentation.city;

import com.valhalla.domain.place.BoundingBox;
import com.valhalla.domain.place.City;
import com.valhalla.domain.place.GeoPoint;
import com.valhalla.language.Languages;
import com.valhalla.language.Texts;
import java.text.Collator;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Los nombres de las ciudades en el idioma del pedido. Los templates los piden como {@code @cityLabels}. */
@Component("cityLabels")
public class CityLabels {

  /** "Nueva York" o "New York". */
  public String of(City city) {
    return Texts.get("city.name." + city.getSlug());
  }

  public String countryOf(City city) {
    return Texts.get("city.country." + city.getSlug());
  }

  /** Todas, en el orden alfabético de quien las lee. */
  public List<City> sorted() {
    return Arrays
      .stream(City.values())
      .sorted(Comparator.comparing(this::of, Collator.getInstance(Languages.current())))
      .toList();
  }

  /**
   * Dónde se abre el mapa de una ciudad y hasta dónde llega.
   *
   * @param slug la ciudad, como en una dirección
   * @param name su nombre en el idioma del pedido
   * @param center el centro
   * @param area los bordes
   */
  public record CityMap(String slug, String name, GeoPoint center, BoundingBox area) {}

  /** El mapa de cada una, en el mismo orden que {@link #sorted}. */
  public List<CityMap> maps() {
    return sorted()
      .stream()
      .map(city -> new CityMap(city.getSlug(), of(city), city.getCenter(), city.getArea()))
      .toList();
  }

  /** El nombre de cada una, para los scripts. */
  public Map<City, String> all() {
    Map<City, String> names = new EnumMap<>(City.class);
    for (City city : City.values()) {
      names.put(city, of(city));
    }
    return names;
  }
}
