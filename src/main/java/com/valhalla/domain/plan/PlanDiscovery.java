package com.valhalla.domain.plan;

import com.valhalla.domain.place.PlaceCategory;
import com.valhalla.domain.rating.RatingSummary;
import com.valhalla.domain.user.UserSearchText;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** [TOP] Ranking de popularidad del feed: funcion pura, sin Spring y sin acceso a datos. */
public final class PlanDiscovery {

  /** Votos virtuales del prior: cuanto pesa el promedio inicial frente a los votos reales. */
  static final double PRIOR_VOTES = 5.0;
  /** Promedio del prior: un plan sin votos arranca aca. */
  static final double PRIOR_MEAN = 3.7;

  /** [PABM] Email del usuario sistema dueno de los planes que se crean desde el admin. */
  public static final String PLANIT_EMAIL = "app@planit.com";

  private static final ZoneId BUENOS_AIRES = ZoneId.of("America/Argentina/Buenos_Aires");

  private PlanDiscovery() {}

  /**
   * El día de hoy donde ocurren los planes. La JVM corre en UTC, que a las nueve de la noche de
   * Buenos Aires ya está en mañana: con ese día, el plan de esta noche figuraría como pasado.
   */
  public static LocalDate today(Clock clock) {
    return dayOf(clock.instant());
  }

  /** El día en que cae un instante donde ocurren los planes. */
  public static LocalDate dayOf(Instant instant) {
    return LocalDate.ofInstant(instant, BUENOS_AIRES);
  }

  /**
   * [PABM] Regla de producto: en "Populares" se destaca a lo sumo un plan de PlanIt, el mejor ubicado
   * de la lista ya ordenada, que pasa al primer lugar. El resto conserva su puesto: en los otros
   * ordenes manda solo lo que eligio la persona y no se destaca ninguno.
   */
  public static List<Plan> highlightOnePlanIt(List<Plan> ranked) {
    Plan highlighted = ranked.stream().filter(PlanDiscovery::isPlanIt).findFirst().orElse(null);
    if (highlighted == null) {
      return ranked;
    }
    List<Plan> result = new ArrayList<>(ranked);
    result.remove(highlighted);
    result.addFirst(highlighted);
    return result;
  }

  /** [PABM] Plan creado por el usuario sistema del admin, reconocido por el email del dueno. */
  public static boolean isPlanIt(Plan plan) {
    return (
      plan != null &&
      plan.getAdministrator() != null &&
      PLANIT_EMAIL.equalsIgnoreCase(plan.getAdministrator().getEmail())
    );
  }

  /** [PPV] Orden del sidebar publico: fecha ascendente con nulos al final, como el feed por fecha. */
  public static Comparator<Plan> publicDateOrder() {
    return eventDateOrder();
  }

  /** [TOP] Promedio bayesiano: el prior pesa menos a medida que el plan junta votos. */
  public static double popularityScore(Double average, Long count) {
    long votes = count == null ? 0L : count;
    double sum = average == null ? 0.0 : average * votes;
    return (PRIOR_VOTES * PRIOR_MEAN + sum) / (PRIOR_VOTES + votes);
  }

  /**
   * Orden de popularidad: calificados antes que sin calificar, despues score descendente,
   * participantes descendentes, fecha ascendente (nulos al final), nombre y id.
   */
  public static Comparator<Plan> popularityOrder(
    Map<UUID, RatingSummary> summaries,
    Map<UUID, Long> participantCounts
  ) {
    return Comparator
      .comparingInt((Plan plan) -> hasRatings(plan, summaries) ? 0 : 1)
      .thenComparing(
        Comparator.comparingDouble((Plan plan) ->
          -popularityScore(average(plan, summaries), votes(plan, summaries))
        )
      )
      .thenComparing(
        Comparator.comparingLong((Plan plan) -> -participants(plan, participantCounts))
      )
      .thenComparing(Plan::getEventDate, Comparator.nullsLast(Comparator.naturalOrder()))
      .thenComparing(plan -> UserSearchText.normalize(plan.getName()))
      .thenComparing(Plan::getId);
  }

  /**
   * [TOP] Copia ordenada de {@code plans}, con el plan de PlanIt destacado: {@code
   * stream().sorted(...).toList()} nunca reordena la lista que devuelve el repositorio.
   */
  public static List<Plan> orderByPopularity(
    List<Plan> plans,
    Map<UUID, RatingSummary> summaries,
    Map<UUID, Long> participantCounts
  ) {
    return highlightOnePlanIt(
      plans.stream().sorted(popularityOrder(summaries, participantCounts)).toList()
    );
  }

  /**
   * [SEARCH] Copia filtrada y ordenada de {@code plans}: texto, categoria y ventana de fecha se
   * combinan con AND antes de aplicar el orden. {@code today} entra por parametro para no depender
   * del reloj.
   */
  public static List<Plan> discover(
    List<Plan> plans,
    Map<UUID, RatingSummary> summaries,
    Map<UUID, Long> participantCounts,
    PlanDiscoveryQuery query,
    LocalDate today
  ) {
    List<Plan> filtered = filter(plans, query, today);
    return switch (query.sort()) {
      case DATE -> filtered.stream().sorted(eventDateOrder()).toList();
      case NAME -> filtered.stream().sorted(nameOrder()).toList();
      case POPULAR -> orderByPopularity(filtered, summaries, participantCounts);
    };
  }

  /** Filtra sin ordenar, para delegar el ranking popular a persistencia antes de paginar. */
  public static List<Plan> filter(List<Plan> plans, PlanDiscoveryQuery query, LocalDate today) {
    return plans
      .stream()
      .filter(plan -> matchesText(plan, query.text()))
      .filter(plan -> matchesCategory(plan, query.category()))
      .filter(plan -> matchesWhen(plan, query.when(), today))
      .toList();
  }

  private static Comparator<Plan> eventDateOrder() {
    return Comparator
      .comparing(
        (Plan plan) -> plan.getEventDate(),
        Comparator.nullsLast(Comparator.naturalOrder())
      )
      .thenComparing(plan -> UserSearchText.normalize(plan.getName()))
      .thenComparing(Plan::getId);
  }

  private static Comparator<Plan> nameOrder() {
    return Comparator
      .comparing((Plan plan) -> UserSearchText.normalize(plan.getName()))
      .thenComparing(
        (Plan plan) -> plan.getEventDate(),
        Comparator.nullsLast(Comparator.naturalOrder())
      )
      .thenComparing(Plan::getId);
  }

  /** Con la misma normalizacion que la busqueda de personas: "sabado" encuentra "Sábado". */
  private static boolean matchesText(Plan plan, String text) {
    String needle = UserSearchText.normalize(text);
    return (
      needle.isEmpty() ||
      UserSearchText.normalize(plan.getName()).contains(needle) ||
      UserSearchText.normalize(plan.getDescription()).contains(needle)
    );
  }

  private static boolean matchesCategory(Plan plan, PlaceCategory category) {
    return (
      category == null ||
      plan
        .getPlanPlaces()
        .stream()
        .anyMatch(entry -> entry.getPlace() != null && entry.getPlace().getCategory() == category)
    );
  }

  private static boolean matchesWhen(Plan plan, PlanDiscoveryQuery.When when, LocalDate today) {
    return switch (when) {
      case ALL -> true;
      case UPCOMING -> plan.getEventDate() != null && !plan.isPast(today);
      case PAST -> plan.isPast(today);
    };
  }

  private static boolean hasRatings(Plan plan, Map<UUID, RatingSummary> summaries) {
    RatingSummary summary = summaries.get(plan.getId());
    return summary != null && summary.count() != null && summary.count() > 0;
  }

  private static Double average(Plan plan, Map<UUID, RatingSummary> summaries) {
    RatingSummary summary = summaries.get(plan.getId());
    return summary == null ? null : summary.average();
  }

  private static Long votes(Plan plan, Map<UUID, RatingSummary> summaries) {
    RatingSummary summary = summaries.get(plan.getId());
    // `count` es Long: un agregado sin votos puede traer null y el score lo descompondria.
    return summary == null || summary.count() == null ? 0L : summary.count();
  }

  private static long participants(Plan plan, Map<UUID, Long> participantCounts) {
    return participantCounts.getOrDefault(plan.getId(), 0L);
  }
}
