package com.valhalla.domain.place;

/**
 * Donde hay puntos guardados de un tag: los bordes que los contienen a todos. No es una {@link
 * BoundingBox} porque un solo punto da una caja sin superficie.
 */
public record LoadedArea(
  String tagKey,
  String tagValue,
  double south,
  double west,
  double north,
  double east
) {}
