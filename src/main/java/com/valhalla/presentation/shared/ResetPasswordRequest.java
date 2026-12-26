package com.valhalla.presentation.shared;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * [AUT] La contraseña que se elige desde el link del correo. El mínimo (8) es el mismo del registro
 * y del cambio desde el perfil. La confirmación y el máximo se revisan en el controller.
 */
public class ResetPasswordRequest {

  @NotBlank(message = "Ingresá la contraseña nueva")
  // Una vacía ya tiene su mensaje arriba: con @Size se verían los dos.
  @Pattern(
    regexp = "(?s)\\s*|.{8,}",
    message = "La contraseña nueva debe tener al menos 8 caracteres"
  )
  private String newPassword;

  @NotBlank(message = "Repetí la contraseña nueva")
  private String confirmPassword;

  public String getNewPassword() {
    return newPassword;
  }

  public void setNewPassword(String newPassword) {
    this.newPassword = newPassword;
  }

  public String getConfirmPassword() {
    return confirmPassword;
  }

  public void setConfirmPassword(String confirmPassword) {
    this.confirmPassword = confirmPassword;
  }
}
