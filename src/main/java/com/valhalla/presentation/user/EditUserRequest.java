package com.valhalla.presentation.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class EditUserRequest {

  @NotBlank(message = "{admin.user-form.first-name.required}")
  private String firstName;

  @NotBlank(message = "{admin.user-form.last-name.required}")
  private String lastName;

  @NotBlank(message = "{admin.user-form.email.required}")
  @Email(message = "{admin.user-form.email.invalid}")
  private String email;

  // El vacío ya lo avisa @NotBlank: esta regla lo deja pasar para no repetir el mensaje.
  @NotBlank(message = "{admin.user-form.role.required}")
  @Pattern(regexp = "\\s*|.{2,}", message = "{admin.user-form.role.short}")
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
