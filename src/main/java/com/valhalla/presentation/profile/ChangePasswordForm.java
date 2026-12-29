package com.valhalla.presentation.profile;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Input del cambio self-service de contrasena. {@code @Size(min = 8)} es el mismo
 * minimo del registro y de la recuperacion. La coincidencia de la confirmacion es validacion
 * cross-field: anotada en el getter y remarcada para {@code th:errors}.
 */
public class ChangePasswordForm {

  @NotBlank(message = "{profile.password.current.required}")
  private String currentPassword;

  @NotBlank(message = "{profile.password.new.required}")
  @Size(min = 8, message = "{profile.password.new.short}")
  private String newPassword;

  @NotBlank(message = "{profile.password.confirm.required}")
  private String confirmPassword;

  public ChangePasswordForm() {}

  public String getCurrentPassword() {
    return currentPassword;
  }

  public void setCurrentPassword(String currentPassword) {
    this.currentPassword = currentPassword;
  }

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

  @AssertTrue(message = "{profile.password.mismatch}")
  public boolean isPasswordsMatch() {
    if (newPassword == null || confirmPassword == null) {
      return false;
    }
    return newPassword.equals(confirmPassword);
  }
}
