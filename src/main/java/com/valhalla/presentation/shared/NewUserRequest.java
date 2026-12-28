package com.valhalla.presentation.shared;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class NewUserRequest {

  @NotBlank(message = "{auth.new-user.first-name.required}")
  private String firstName;

  @NotBlank(message = "{auth.new-user.last-name.required}")
  private String lastName;

  @NotBlank(message = "{auth.new-user.email.required}")
  @Email(message = "{auth.new-user.email.invalid}")
  private String email;

  @NotBlank(message = "{auth.new-user.password.required}")
  @Size(min = 8, message = "{auth.register.password.short}")
  private String password;

  public NewUserRequest() {}

  public NewUserRequest(String firstName, String lastName, String email, String password) {
    this.firstName = firstName;
    this.lastName = lastName;
    this.email = email;
    this.password = password;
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

  public String getPassword() {
    return password;
  }

  public void setPassword(String password) {
    this.password = password;
  }
}
