package com.valhalla.domain.exception;

/**
 * [PABM] El plan existe pero está desactivado, y quien lo pide no es parte. Para todo lo que no abre
 * una página es lo mismo que si no existiera.
 */
public class PlanUnavailableException extends PlanNotFoundException {

  /* serialVersionUID for class serialization, required by PMD for exceptions */
  private static final long serialVersionUID = 1L;
}
