package com.valhalla.domain.rating;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Casos de uso de las calificaciones de 1 a 5 sobre planes publicos. */
public interface PlanRatingService {
  /**
   * Crea o reemplaza la calificacion del usuario sobre el plan. Solo planes
   * publicos: privado e inexistente responden igual que un id inexistente.
   */
  PlanRating rate(UUID planId, String email, int score);

  /** Promedio y cantidad de calificaciones de un plan; count 0 con promedio null si no hay. */
  RatingSummary getSummary(UUID planId);

  /** Puntaje propio del usuario sobre el plan, o null si no califico. */
  Integer getMyRating(UUID planId, String email);

  /**
   * Un agregado por plan para las tarjetas del feed: una sola query, sin N+1. Los planes sin
   * calificaciones no aparecen en el mapa.
   */
  Map<UUID, RatingSummary> getSummariesByPlanId();

  /**
   * Los mismos agregados, solo para los planes de la pagina que se pinta. Sin ids no hay
   * consulta.
   */
  Map<UUID, RatingSummary> getSummariesByPlanId(Collection<UUID> planIds);

  /**
   * Todas las calificaciones del usuario para la seccion "Mis calificaciones" de su perfil,
   * mas recientes primero. Cada fila trae el plan, el puntaje propio y si el plan sigue accesible.
   * Un email vacio devuelve una lista vacia: el anonimo no tiene calificaciones.
   */
  List<RatedPlanView> getRatingsByUser(String email);
}
