package com.valhalla.domain.plan;

import com.valhalla.language.Texts;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

/** Estimated spending per person for the entire itinerary, in the currency of the plan's city. */
@Embeddable
public class PlanBudget {

  @Column(name = "budget_min", precision = 12, scale = 2)
  private BigDecimal minimum;

  @Column(name = "budget_max", precision = 12, scale = 2)
  private BigDecimal maximum;

  @Column(name = "budget_notes", length = 500)
  private String notes;

  @Column(name = "budget_people")
  private Integer people;

  public PlanBudget() {}

  public PlanBudget(BigDecimal minimum, BigDecimal maximum, String notes) {
    if ((minimum == null) != (maximum == null)) {
      throw new IllegalArgumentException(Texts.get("budget.error.both-bounds"));
    }
    if (minimum != null) {
      validateAmount(minimum);
      validateAmount(maximum);
      if (maximum.compareTo(minimum) < 0) {
        throw new IllegalArgumentException(Texts.get("budget.error.max-below-min"));
      }
    }
    this.minimum = minimum;
    this.maximum = maximum;
    this.notes = normalizeNotes(notes);
  }

  public PlanBudget(BigDecimal minimum, BigDecimal maximum, String notes, Integer people) {
    this(minimum, maximum, notes);
    this.people = people;
  }

  private static String normalizeNotes(String notes) {
    if (notes != null && notes.length() > 500) {
      throw new IllegalArgumentException(Texts.get("budget.error.notes-too-long"));
    }
    return notes == null ? notes : notes.strip();
  }

  private static void validateAmount(BigDecimal amount) {
    if (
      amount.signum() < 0 ||
      amount.compareTo(new BigDecimal("9999999999.99")) > 0 ||
      amount.scale() > 2
    ) {
      throw new IllegalArgumentException(Texts.get("budget.error.invalid-amount"));
    }
  }

  public BigDecimal getMinimum() {
    return minimum;
  }

  public BigDecimal getMaximum() {
    return maximum;
  }

  /** Lo que escribio una persona: el texto de un plan sorpresa viejo no es una nota. */
  public String getNotes() {
    return oldSurpriseStyle() == null ? notes : null;
  }

  /** El estilo que un plan sorpresa viejo todavia guarda en las notas, o {@code null}. */
  SurpriseStyle oldSurpriseStyle() {
    return SurpriseStyle.fromOldNotes(notes);
  }

  void dropOldSurpriseNotes() {
    notes = getNotes();
  }

  public Integer getPeople() {
    return people;
  }

  public boolean isEstimated() {
    return minimum != null && maximum != null;
  }

  public boolean isRange() {
    return isEstimated() && minimum.compareTo(maximum) != 0;
  }
}
