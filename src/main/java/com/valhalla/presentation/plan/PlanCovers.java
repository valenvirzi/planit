package com.valhalla.presentation.plan;

import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.plan.Plan;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * [DIS] La portada ilustrada de un plan ({@code /images/plans/cover-N.svg}): la que representa a mas
 * paradas de su itinerario. El id solo desempata, asi que un plan tiene la misma en el feed, en Mis
 * planes, en el perfil y en Guardados.
 *
 * <p>Los templates no pueden llamar a un metodo estatico: usan {@code @planCovers.of(plan)}.
 */
@Component("planCovers")
public class PlanCovers {

  private static final int CITY = 1;
  private static final int PARK = 2;
  private static final int MUSEUM = 3;
  private static final int CAFE = 4;
  private static final int NIGHT = 5;
  private static final int ROAD = 6;

  /** "Otros" no esta: no dice de que se trata la parada. */
  private static final Map<PlaceCategory, Integer> COVER_BY_CATEGORY = Map.of(
    PlaceCategory.RESTAURANT,
    CAFE,
    PlaceCategory.CAFE,
    CAFE,
    PlaceCategory.BAR,
    NIGHT,
    PlaceCategory.NIGHTLIFE,
    NIGHT,
    PlaceCategory.MUSEUM,
    MUSEUM,
    PlaceCategory.CULTURE,
    MUSEUM,
    PlaceCategory.PARK,
    PARK,
    PlaceCategory.SPORT,
    PARK,
    PlaceCategory.SHOPPING,
    CITY
  );

  /** Sin paradas, o con paradas sin categoria propia, ninguna ilustracion dice algo falso. */
  private static final List<Integer> NEUTRAL = List.of(CITY, ROAD);

  /** Ruta de la portada, relativa al contexto. */
  public String of(Plan plan) {
    return coverFor(plan);
  }

  /** Portada para quien puede ver el itinerario. */
  public static String coverFor(Plan plan) {
    return coverFor(
      plan.getId(),
      plan
        .getPlanPlaces()
        .stream()
        .filter(stop -> stop.getPlace() != null)
        .map(stop -> stop.getPlace().getCategory())
        .toList()
    );
  }

  /**
   * Portada para afuera: el preview del link y la solicitud de acceso. La de un plan privado no
   * depende de sus lugares, porque quien la ve no puede ver el itinerario.
   */
  static String sharedCoverFor(Plan plan) {
    return Boolean.TRUE.equals(plan.getIsPublic())
      ? coverFor(plan)
      : coverFor(plan.getId(), List.of());
  }

  /** La portada con mas paradas de su tipo; entre las empatadas elige el id. */
  public static String coverFor(UUID planId, Collection<PlaceCategory> stops) {
    Map<Integer, Integer> stopsByCover = new TreeMap<>();
    for (PlaceCategory category : stops) {
      Integer cover = category == null ? null : COVER_BY_CATEGORY.get(category);
      if (cover != null) {
        stopsByCover.merge(cover, 1, Integer::sum);
      }
    }
    int most = stopsByCover.values().stream().max(Integer::compare).orElse(0);
    List<Integer> candidates = new ArrayList<>(stopsByCover.keySet());
    candidates.removeIf(cover -> stopsByCover.get(cover) < most);
    if (candidates.isEmpty()) {
      candidates = NEUTRAL;
    }
    int cover = candidates.get(Math.floorMod(planId.hashCode(), candidates.size()));
    return "/images/plans/cover-" + cover + ".svg";
  }
}
