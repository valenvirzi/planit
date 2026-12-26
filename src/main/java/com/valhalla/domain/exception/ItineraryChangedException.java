package com.valhalla.domain.exception;

/**
 * El recorrido ya no es el que tenia a la vista quien pidio el cambio: otra persona agrego o quito
 * paradas mientras tanto. Para quien no lo distinga sigue siendo algo del plan que no se encontro.
 */
public class ItineraryChangedException extends PlanNotFoundException {

  private static final long serialVersionUID = 1L;
}
