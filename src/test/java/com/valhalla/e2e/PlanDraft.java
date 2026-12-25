package com.valhalla.e2e;

import java.time.LocalDate;

/**
 * A plan a test needs to exist before it starts, for {@link Arrange#createPlan}. The defaults are
 * the ones of the create wizard: private, one stop, 10:00 and on foot.
 *
 * @param stops how many places to take from the catalog, in catalog order and without repeating
 */
record PlanDraft(
  String name,
  String description,
  String date,
  String startTime,
  String transportMode,
  boolean isPublic,
  int stops
) {
  private static final int DEFAULT_DAYS_AHEAD = 30;

  static PlanDraft named(String name) {
    String date = LocalDate.now().plusDays(DEFAULT_DAYS_AHEAD).toString();
    return new PlanDraft(name, "Plan de prueba", date, "10:00", "WALK", false, 1);
  }

  PlanDraft describedAs(String text) {
    return new PlanDraft(name, text, date, startTime, transportMode, isPublic, stops);
  }

  PlanDraft on(String isoDate) {
    return new PlanDraft(name, description, isoDate, startTime, transportMode, isPublic, stops);
  }

  PlanDraft startingAt(String time) {
    return new PlanDraft(name, description, date, time, transportMode, isPublic, stops);
  }

  PlanDraft by(String mode) {
    return new PlanDraft(name, description, date, startTime, mode, isPublic, stops);
  }

  PlanDraft published() {
    return new PlanDraft(name, description, date, startTime, transportMode, true, stops);
  }

  PlanDraft withStops(int count) {
    return new PlanDraft(name, description, date, startTime, transportMode, isPublic, count);
  }
}
