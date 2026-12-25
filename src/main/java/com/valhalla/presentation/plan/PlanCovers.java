package com.valhalla.presentation.plan;

import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * [DIS] La portada generica de un plan para los templates, que no pueden llamar a un metodo
 * estatico: {@code @planCovers.of(plan.id)}. La eleccion sigue siendo la de {@link PlanFeedCards},
 * asi un plan tiene la misma foto en Mis planes y en el feed.
 */
@Component("planCovers")
public class PlanCovers {

  /** Ruta de la portada, relativa al contexto. */
  public String of(UUID planId) {
    return PlanFeedCards.coverFor(planId);
  }
}
