package com.valhalla.presentation.user;

import com.valhalla.language.Texts;

/** Qué implica desactivar una cuenta: antes de hacerlo, para confirmar, y después. */
final class UserDeactivationTexts {

  private UserDeactivationTexts() {}

  /** El texto de la confirmación. {@code listedPlans} son los planes que salen de los listados. */
  static String warning(long listedPlans) {
    if (listedPlans == 0) {
      return Texts.get("admin.users.deactivate.warning.none");
    }
    return Texts.get("admin.users.deactivate.warning.plans", listedPlans);
  }

  /** El aviso de que ya está hecho. */
  static String done(long listedPlans) {
    if (listedPlans == 0) {
      return Texts.get("admin.users.deactivate.done.none");
    }
    return Texts.get("admin.users.deactivate.done.plans", listedPlans);
  }
}
