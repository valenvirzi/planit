package com.valhalla.presentation.place;

import com.valhalla.domain.place.City;
import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceService;
import com.valhalla.presentation.city.CityLabels;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

/**
 * De quién es cada foto del catálogo. La ficha y el detalle lo dicen al lado de la foto; en una lista,
 * donde va en miniatura, no entra.
 */
@Controller
public class PhotoCreditsController {

  private final PlaceService placeService;
  private final CityLabels cityLabels;

  public PhotoCreditsController(PlaceService placeService, CityLabels cityLabels) {
    this.placeService = placeService;
    this.cityLabels = cityLabels;
  }

  @GetMapping("/photo-credits")
  public ModelAndView credits() {
    List<Place> credited = placeService
      .getAllPlaces()
      .stream()
      .filter(place -> place.getPhotoCredit() != null)
      .toList();
    Map<City, List<Place>> placesByCity = new LinkedHashMap<>();
    for (City city : cityLabels.sorted()) {
      List<Place> places = credited.stream().filter(place -> place.getCity() == city).toList();
      if (!places.isEmpty()) {
        placesByCity.put(city, places);
      }
    }
    return new ModelAndView("pages/places/photo-credits", Map.of("placesByCity", placesByCity));
  }
}
