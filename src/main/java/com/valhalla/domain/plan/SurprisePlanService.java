package com.valhalla.domain.plan;

import java.util.UUID;

/** [SURPRISE] "Otra sugerencia": otras paradas para un plan sorpresa que ya existe. */
@FunctionalInterface
public interface SurprisePlanService {
  /** Que paso al pedir otra sugerencia. Solo las dos primeras cambian el plan. */
  enum Suggestion {
    CHANGED,
    /** Quedaron menos paradas que antes: sin repetir lugares no entraban mas. */
    CHANGED_WITH_FEWER_STOPS,
    NO_OTHER_PLACES,
    /** Hay paradas agregadas, notas u horarios de una persona y quien lo pidio no lo sabia. */
    WOULD_LOSE_EDITS,
  }

  /**
   * Cambia las paradas por otras del mismo estilo que entren en el presupuesto, sin repetir ninguna
   * de las actuales. El resto del plan queda igual.
   *
   * @param discardEdits si quien lo pide acepto perder lo cargado a mano en las paradas
   * @throws com.valhalla.domain.exception.PlanNotFoundException si el plan no existe, no es un plan
   *     sorpresa o {@code userEmail} no lo puede editar
   * @throws com.valhalla.domain.exception.PlanBannedException si lo expulsaron del plan
   */
  Suggestion suggestOtherStops(UUID id, boolean discardEdits, String userEmail);
}
