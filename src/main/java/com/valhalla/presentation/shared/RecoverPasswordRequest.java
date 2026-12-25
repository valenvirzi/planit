package com.valhalla.presentation.shared;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Password recovery input: the format is checked before anything is sent (08-AUT, AC-07). */
public class RecoverPasswordRequest {

  @NotBlank(message = "Ingresá tu correo")
  @Email(message = "Ingresá un correo válido")
  private String email;

  public RecoverPasswordRequest() {}

  public RecoverPasswordRequest(String email) {
    this.email = email;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }
}
