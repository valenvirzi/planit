package com.valhalla.presentation.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class EditUserRequest {

  @NotBlank(message = "El nombre es obligatorio")
  private String firstName;

  @NotBlank(message = "El apellido es obligatorio")
  private String lastName;

  @NotBlank(message = "El correo es obligatorio")
  @Email(message = "El correo no es válido")
  private String email;

  // El vacío ya lo avisa @NotBlank: esta regla lo deja pasar para no repetir el mensaje.
  @NotBlank(message = "El rol es obligatorio")
  @Pattern(regexp = "\\s*|.{2,}", message = "El rol debe tener al menos 2 caracteres")
  private String role;

  public EditUserRequest() {}

  public EditUserRequest(String email, String role, String firstName, String lastName) {
    this.email = email;
    this.role = role;
    this.firstName = firstName;
    this.lastName = lastName;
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

  public String getEmail() {
    return email;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public String getRole() {
    return role;
  }

  public void setRole(String role) {
    this.role = role;
  }
}
