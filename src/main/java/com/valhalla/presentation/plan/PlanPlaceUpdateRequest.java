package com.valhalla.presentation.plan;

import jakarta.validation.constraints.Size;

// Strings avoid introducing a JavaTime Jackson module absent from the existing MVC configuration.
// transportModeToNext arrives as the enum name and the controller converts it.
// travelMinutesToNext binds as Integer like durationMinutes: a non-numeric value fails to
// deserialize and the controller's handler answers 400.
// description is the note: absent keeps the stored one, blank clears it. Same limit as on creation.
public record PlanPlaceUpdateRequest(
  String visitDate,
  String visitTime,
  Integer durationMinutes,
  String transportModeToNext,
  Integer travelMinutesToNext,
  @Size(max = 255, message = "La nota de una parada admite hasta 255 caracteres") String description
) {}
