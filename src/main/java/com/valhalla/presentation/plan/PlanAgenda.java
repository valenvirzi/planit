package com.valhalla.presentation.plan;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.user.User;
import com.valhalla.language.Texts;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Mis planes en el orden en que importan: lo que viene, del más cercano al más lejano; lo que no
 * tiene fecha, y lo que ya pasó, del más reciente al más viejo. Los planes propios y los que
 * organiza otra persona van juntos, porque la pregunta es qué viene ahora.
 */
public record PlanAgenda(List<Card> upcoming, List<Card> undated, List<Card> past) {
  private static final Comparator<Plan> BY_DATE = Comparator.comparing(
    Plan::getEventDate,
    Comparator.nullsLast(Comparator.<LocalDate>naturalOrder())
  );
  private static final Comparator<Plan> BY_TIME = Comparator.comparing(
    Plan::getEventTime,
    Comparator.nullsLast(Comparator.<LocalTime>naturalOrder())
  );
  private static final Comparator<Plan> BY_NAME = Comparator.comparing(
    Plan::getName,
    String.CASE_INSENSITIVE_ORDER
  );
  private static final Comparator<Plan> SOONEST_FIRST = BY_DATE
    .thenComparing(BY_TIME)
    .thenComparing(BY_NAME);
  private static final Comparator<Plan> LATEST_FIRST = BY_DATE
    .thenComparing(BY_TIME)
    .reversed()
    .thenComparing(BY_NAME);

  /**
   * Un plan de la lista.
   *
   * @param plan el plan
   * @param owned si lo creó quien mira: solo esos se comparten y se eliminan desde la lista
   */
  public record Card(Plan plan, boolean owned) {
    /** Quién organiza un plan ajeno. Sin nombre registrado no se muestra el correo. */
    public String participation() {
      User organizer = plan.getAdministrator();
      String name = organizer == null
        ? ""
        : (orEmpty(organizer.getFirstName()) + " " + orEmpty(organizer.getLastName())).trim();
      return name.isEmpty()
        ? Texts.get("my-plans.card.participating")
        : Texts.get("my-plans.card.organized-by", name);
    }

    private static String orEmpty(String value) {
      return value == null ? "" : value;
    }
  }

  static PlanAgenda of(List<Plan> own, List<Plan> participating, Predicate<Plan> isPast) {
    List<Card> cards = Stream
      .concat(
        own.stream().map(plan -> new Card(plan, true)),
        participating.stream().map(plan -> new Card(plan, false))
      )
      .toList();
    Predicate<Plan> undated = plan -> plan.getEventDate() == null;
    return new PlanAgenda(
      pick(cards, isPast.negate().and(undated.negate()), SOONEST_FIRST),
      pick(cards, isPast.negate().and(undated), BY_NAME),
      pick(cards, isPast, LATEST_FIRST)
    );
  }

  public boolean isEmpty() {
    return upcoming.isEmpty() && undated.isEmpty() && past.isEmpty();
  }

  private static List<Card> pick(List<Card> cards, Predicate<Plan> group, Comparator<Plan> order) {
    return cards
      .stream()
      .filter(card -> group.test(card.plan()))
      .sorted(Comparator.comparing(Card::plan, order))
      .toList();
  }
}
