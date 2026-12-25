package com.valhalla.presentation.shared;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Self-service registration input: email, password and the required first/last name, plus a
 * confirm-password field whose match against {@code password} is checked in the controller.
 */
public class RegisterRequest {

  @NotBlank(message = "Ingresá tu nombre")
  private String firstName;

  @NotBlank(message = "Ingresá tu apellido")
  private String lastName;

  @NotBlank(message = "Ingresá tu correo")
  @Email(message = "Ingresá un correo válido")
  private String email;

  @NotBlank(message = "Ingresá una contraseña")
  @Size(min = 6, message = "La contraseña debe tener al menos 6 caracteres")
  private String password;

  @NotBlank(message = "Repetí la contraseña")
  private String confirmPassword;

  /** [PROF] Avatar opcional al registrarse (AC-23): https://... o /images/avatars/... (AC-25). */
  private String avatarUrl;

  public RegisterRequest() {}

  public RegisterRequest(String email, String password) {
    this.email = email;
    this.password = password;
  }

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getPassword() {
    return password;
  }

  public void setPassword(String password) {
    this.password = password;
  }

  public String getConfirmPassword() {
    return confirmPassword;
  }

  public String getAvatarUrl() {
    return avatarUrl;
  }

  public void setAvatarUrl(String avatarUrl) {
    this.avatarUrl = avatarUrl;
  }

  public void setConfirmPassword(String confirmPassword) {
    this.confirmPassword = confirmPassword;
  }

  public String getFirstName() {
    return firstName;
  }

  public void setFirstName(String firstName) {
    this.firstName = firstName;
  }

  public String getLastName() {
    return lastName;
  }

  public void setLastName(String lastName) {
    this.lastName = lastName;
  }
}
