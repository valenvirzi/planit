package com.valhalla.domain.exception;

public class VisitDurationOutOfRangeException extends IllegalArgumentException {

  private static final long serialVersionUID = 1L;

  public VisitDurationOutOfRangeException() {
    super("La duración de una visita va de 5 minutos a 24 horas (1440 minutos).");
  }
}
