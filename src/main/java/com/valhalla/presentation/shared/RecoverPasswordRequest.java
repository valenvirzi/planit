package com.valhalla.presentation.shared;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Password recovery input: the format is checked before anything is sent. */
public class RecoverPasswordRequest {

  @NotBlank(message = "{auth.register.email.required}")
  @Email(message = "{auth.register.email.invalid}")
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
