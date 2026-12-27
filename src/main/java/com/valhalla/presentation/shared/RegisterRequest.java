package com.valhalla.presentation.shared;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Self-service registration input: email, password and the required first/last name, plus a
 * confirm-password field whose match against {@code password} is checked in the controller.
 */
public class RegisterRequest {

  @NotBlank(message = "{auth.register.first-name.required}")
  private String firstName;

  @NotBlank(message = "{auth.register.last-name.required}")
  private String lastName;

  @NotBlank(message = "{auth.register.email.required}")
  @Email(message = "{auth.register.email.invalid}")
  private String email;

  @NotBlank(message = "{auth.register.password.required}")
  // Una vacía ya tiene su mensaje arriba: con @Size se verían los dos.
  @Pattern(regexp = "(?s)\\s*|.{8,}", message = "{auth.register.password.short}")
  private String password;

  @NotBlank(message = "{auth.register.repeat-password.required}")
  private String confirmPassword;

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
