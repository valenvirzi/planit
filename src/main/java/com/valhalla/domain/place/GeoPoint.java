package com.valhalla.domain.place;

/**
 * Un punto del mapa.
 *
 * @param latitude grados al norte del ecuador, negativos al sur
 * @param longitude grados al este de Greenwich, negativos al oeste
 */
public record GeoPoint(double latitude, double longitude) {}
