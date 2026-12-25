package com.valhalla.presentation.plan;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Una parada quitada que vuelve al recorrido.
 *
 * @param placeId lugar de la parada
 * @param position lugar que ocupaba en el recorrido, desde 0
 * @param visit lo que tenia cargado, con la misma forma que la edicion
 */
public record PlanPlaceRestoreRequest(
  @NotNull UUID placeId,
  @NotNull Integer position,
  @NotNull @Valid PlanPlaceUpdateRequest visit
) {}
