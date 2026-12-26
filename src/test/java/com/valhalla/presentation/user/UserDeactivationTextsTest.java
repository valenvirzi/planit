package com.valhalla.presentation.user;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;

/** [LOG] AC-18: lo que se le dice al admin antes y después de desactivar una cuenta. */
class UserDeactivationTextsTest {

  @Test
  void sinPlanesPublicosHablaSoloDeLaCuenta() {
    assertThat(
      UserDeactivationTexts.warning(0),
      is(
        "Se cierran sus sesiones y no puede volver a ingresar mientras la cuenta siga desactivada."
      )
    );
    assertThat(UserDeactivationTexts.done(0), is("Usuario desactivado. Se cerraron sus sesiones."));
  }

  @Test
  void conUnPlanPublicoVaEnSingular() {
    assertThat(
      UserDeactivationTexts.warning(1),
      is(
        "Se cierran sus sesiones y su plan público deja de aparecer en el listado. Quien tenga el" +
        " link lo sigue viendo."
      )
    );
    assertThat(
      UserDeactivationTexts.done(1),
      is(
        "Usuario desactivado. Se cerraron sus sesiones y su plan público ya no aparece en el listado."
      )
    );
  }

  @Test
  void conVariosDiceCuantos() {
    assertThat(
      UserDeactivationTexts.warning(3),
      is(
        "Se cierran sus sesiones y sus 3 planes públicos dejan de aparecer en el listado. Quien" +
        " tenga el link los sigue viendo."
      )
    );
    assertThat(
      UserDeactivationTexts.done(3),
      is(
        "Usuario desactivado. Se cerraron sus sesiones y sus 3 planes públicos ya no aparecen en el" +
        " listado."
      )
    );
  }
}
