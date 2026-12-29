package com.valhalla.presentation.profile;

import jakarta.validation.constraints.NotBlank;

/**
 * Edicion del perfil propio. El id del usuario viaja por la sesion, NUNCA por este form: el
 * controller toma el usuario del principal y este DTO solo lleva lo que edita la
 * gente - nombres y avatar. avatarUrl es opcional y su formato lo valida el controller:
 * https://... o /images/avatars/...
 */
public class ProfileForm {

  @NotBlank(message = "{profile.edit.first-name.required}")
  private String firstName;

  @NotBlank(message = "{profile.edit.last-name.required}")
  private String lastName;

  private String avatarUrl;

  public ProfileForm() {}

  public ProfileForm(String firstName, String lastName, String avatarUrl) {
    this.firstName = firstName;
    this.lastName = lastName;
    this.avatarUrl = avatarUrl;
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

  public String getAvatarUrl() {
    return avatarUrl;
  }

  public void setAvatarUrl(String avatarUrl) {
    this.avatarUrl = avatarUrl;
  }
}
