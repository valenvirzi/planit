package com.valhalla.presentation.user;

/** [LOG] Qué implica desactivar una cuenta: antes de hacerlo, para confirmar, y después (AC-18). */
final class UserDeactivationTexts {

  private UserDeactivationTexts() {}

  /** El texto de la confirmación. {@code listedPlans} son los planes que salen de los listados. */
  static String warning(long listedPlans) {
    if (listedPlans == 0) {
      return "Se cierran sus sesiones y no puede volver a ingresar mientras la cuenta siga desactivada.";
    }
    return (
      "Se cierran sus sesiones y " +
      (listedPlans == 1
          ? "su plan público deja de aparecer en el listado. Quien tenga el link lo sigue viendo."
          : "sus " +
          listedPlans +
          " planes públicos dejan de aparecer en el listado. Quien tenga el link los sigue viendo.")
    );
  }

  /** El aviso de que ya está hecho. */
  static String done(long listedPlans) {
    if (listedPlans == 0) {
      return "Usuario desactivado. Se cerraron sus sesiones.";
    }
    return (
      "Usuario desactivado. Se cerraron sus sesiones y " +
      (listedPlans == 1
          ? "su plan público ya no aparece en el listado."
          : "sus " + listedPlans + " planes públicos ya no aparecen en el listado.")
    );
  }
}
