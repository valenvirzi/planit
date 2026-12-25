package com.valhalla.presentation.plan;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

import com.valhalla.domain.place.Place;
import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.planplace.PlanPlace;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** [DIS] La portada sale de lo que propone el plan; el id solo desempata. */
public class PlanCoversTest {

  private static final String CITY = cover(1);
  private static final String PARK = cover(2);
  private static final String MUSEUM = cover(3);
  private static final String CAFE = cover(4);
  private static final String NIGHT = cover(5);
  private static final String ROAD = cover(6);

  @ParameterizedTest
  @CsvSource(
    {
      "RESTAURANT,4",
      "CAFE,4",
      "BAR,5",
      "NIGHTLIFE,5",
      "MUSEUM,3",
      "CULTURE,3",
      "PARK,2",
      "SPORT,2",
      "SHOPPING,1",
    }
  )
  public void aPlanOfOneCategoryAlwaysGetsItsCover(PlaceCategory category, int expected) {
    assertThat(coversOver50Ids(category), is(Set.of(cover(expected))));
  }

  @Test
  public void theCoverIsTheOneThatRepresentsMoreStops() {
    assertThat(
      coversOver50Ids(PlaceCategory.CAFE, PlaceCategory.PARK, PlaceCategory.PARK),
      is(Set.of(PARK))
    );
    // Museo y teatro comparten portada: juntos le ganan a cada una de las otras paradas.
    assertThat(
      coversOver50Ids(
        PlaceCategory.BAR,
        PlaceCategory.MUSEUM,
        PlaceCategory.PARK,
        PlaceCategory.CULTURE
      ),
      is(Set.of(MUSEUM))
    );
  }

  @Test
  public void theIdOnlyBreaksTies() {
    assertThat(
      coversOver50Ids(PlaceCategory.PARK, PlaceCategory.BAR),
      containsInAnyOrder(PARK, NIGHT)
    );
  }

  @Test
  public void withoutARecognizableCategoryTheCoverIsOneOfTheNeutralOnes() {
    assertThat(coversOver50Ids(), containsInAnyOrder(CITY, ROAD));
    assertThat(coversOver50Ids(PlaceCategory.OTHER, null), containsInAnyOrder(CITY, ROAD));
    assertThat(
      coversOver50Ids(PlaceCategory.OTHER, PlaceCategory.OTHER, PlaceCategory.CAFE),
      is(Set.of(CAFE))
    );
  }

  @Test
  public void theSamePlanAlwaysGetsTheSameCover() {
    UUID id = new UUID(7, 7);
    assertThat(
      PlanCovers.coverFor(id, List.of(PlaceCategory.PARK, PlaceCategory.BAR)),
      is(PlanCovers.coverFor(id, List.of(PlaceCategory.BAR, PlaceCategory.PARK)))
    );
  }

  /** [SEC] Lo que ve quien no es parte de un plan privado no puede contar que lugares tiene. */
  @Test
  public void theSharedCoverOfAPrivatePlanDoesNotDependOnItsPlaces() {
    Plan plan = planWith(PlaceCategory.BAR);
    plan.setIsPublic(false);

    assertThat(new PlanCovers().of(plan), is(NIGHT));
    assertThat(PlanCovers.sharedCoverFor(plan), is(PlanCovers.coverFor(plan.getId(), List.of())));
    assertThat(PlanCovers.sharedCoverFor(plan), is(not(NIGHT)));

    plan.setIsPublic(true);
    assertThat(PlanCovers.sharedCoverFor(plan), is(NIGHT));
  }

  private static Set<String> coversOver50Ids(PlaceCategory... stops) {
    return IntStream
      .range(0, 50)
      .mapToObj(index -> PlanCovers.coverFor(new UUID(0, index), Arrays.asList(stops)))
      .collect(Collectors.toSet());
  }

  private static Plan planWith(PlaceCategory category) {
    Place place = new Place();
    place.setCategory(category);
    PlanPlace stop = new PlanPlace();
    stop.setPlace(place);
    Plan plan = new Plan();
    plan.setId(new UUID(0, 1));
    plan.addPlanPlace(stop);
    return plan;
  }

  private static String cover(int number) {
    return "/images/plans/cover-" + number + ".svg";
  }
}
