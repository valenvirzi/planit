package com.valhalla.infrastructure.sample;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.valhalla.domain.place.City;
import com.valhalla.domain.place.PhotoCredit;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.plan.PlanScheduleCalculator;
import com.valhalla.domain.plan.TransportMode;
import java.io.IOException;
import java.io.InputStream;
import java.time.DayOfWeek;
import java.util.List;
import org.springframework.core.io.ClassPathResource;

/**
 * Los lugares y los planes de muestra de una ciudad, como están escritos en
 * {@code sample-data/<ciudad>.json}.
 */
record SampleCity(List<SamplePlace> places, List<SamplePlan> plans) {
  /** Un texto en los dos idiomas de PlanIt. */
  record Bilingual(String es, String en) {}

  /** De dónde salió la foto. El archivo se llama como el lugar. */
  record Photo(String author, String license, String licenseUrl, String sourceUrl) {}

  record SamplePlace(
    String id,
    Bilingual name,
    PlaceCategory category,
    String address,
    double latitude,
    double longitude,
    Bilingual description,
    Photo photo
  ) {
    Place toPlace(City city) {
      Place place = new Place();
      place.setName(name.es());
      place.setDescription(description.es());
      place.translate(name.en(), description.en());
      place.setCategory(category);
      place.setDefaultDurationMinutes(PlanScheduleCalculator.defaultDurationMinutes(category));
      place.setCity(city);
      place.setAddress(address);
      place.setLatitude(latitude);
      place.setLongitude(longitude);
      if (photo != null) {
        place.setImageUrl("/images/places/%s/%s.webp".formatted(city.getSlug(), id));
        place.setPhotoCredit(
          new PhotoCredit(photo.author(), photo.license(), photo.licenseUrl(), photo.sourceUrl())
        );
      }
      return place;
    }
  }

  /**
   * @param weekday el día que le toca: hay ferias que son de fin de semana y museos que cierran
   * @param people quién lo publica y, detrás, quiénes van; sin nadie, lo publica PlanIt
   * @param ratings las estrellas que le pusieron los que van, en ese orden
   */
  record SamplePlan(
    Bilingual name,
    Bilingual description,
    DayOfWeek weekday,
    String startTime,
    TransportMode transportMode,
    List<String> stops,
    List<String> people,
    List<Integer> ratings
  ) {}

  /** Un archivo roto o ausente no arranca: con la mitad de una ciudad nadie se daría cuenta. */
  static SampleCity of(City city) {
    String file = "sample-data/%s.json".formatted(city.getSlug());
    try (InputStream content = new ClassPathResource(file).getInputStream()) {
      return new ObjectMapper().readValue(content, SampleCity.class);
    } catch (IOException e) {
      throw new IllegalStateException("Unreadable sample data: " + file, e);
    }
  }
}
