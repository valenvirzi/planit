package com.valhalla.domain.user;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Cambios de perfil y de contrasena sobre el agregado User.
 */
public class UserProfileTest {

  private User user;

  @BeforeEach
  public void setUp() {
    user = new User();
    user.setEmail("owner@example.com");
    user.setRole("USER");
    user.setPassword("legacy-encoded-hash");
  }

  @Test
  public void updateProfileCopiesFirstNameAndLastName() {
    user.updateProfile("Ada", "Lovelace", null);
    assertThat(user.getFirstName(), is("Ada"));
    assertThat(user.getLastName(), is("Lovelace"));
  }

  /** El nombre con el que se muestra a una persona; sin ninguno queda vacío. */
  @Test
  public void theFullNameJoinsWhatTheAccountHas() {
    assertThat(fullName("Ada", "Lovelace"), is("Ada Lovelace"));
    assertThat(fullName(" Ada ", " Lovelace "), is("Ada Lovelace"));
    assertThat(fullName("Ada", null), is("Ada"));
    assertThat(fullName("Ada", "  "), is("Ada"));
    assertThat(fullName(null, "Lovelace"), is("Lovelace"));
    assertThat(fullName("  ", "Lovelace"), is("Lovelace"));
    assertThat(fullName(null, null), is(""));
    assertThat(fullName("  ", "  "), is(""));
  }

  private String fullName(String firstName, String lastName) {
    user.setFirstName(firstName);
    user.setLastName(lastName);
    return user.getFullName();
  }

  @Test
  public void updateProfileDoesNotTouchEmailOrRole() {
    user.updateProfile("Ada", "Lovelace", null);
    assertThat(user.getEmail(), is("owner@example.com"));
    assertThat(user.getRole(), is("USER"));
  }

  @Test
  public void changePasswordReencodesWithTheEncoderAndNeverStoresPlaintext() {
    PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    String newRaw = "nueva-contrasena";
    String previousHash = user.getPassword();

    user.changePassword(newRaw, encoder);

    assertThat(user.getPassword(), is(not(newRaw)));
    assertThat(user.getPassword(), is(not(previousHash)));
    assertThat(encoder.matches(newRaw, user.getPassword()), is(true));
    assertThat(encoder.matches(previousHash, user.getPassword()), is(false));
    assertThat(user.getPassword(), is(not(nullValue())));
  }

  @Test
  public void updateProfileKeepsAnAvatarUrlWithAValue() {
    user.updateProfile("Ada", "Lovelace", "/images/avatars/avatar-2.svg");
    assertThat(user.getAvatarUrl(), is("/images/avatars/avatar-2.svg"));
  }

  @Test
  public void updateProfileNormalizesABlankAvatarUrlToNull() {
    user.updateProfile("Ada", "Lovelace", "   ");
    assertThat(user.getAvatarUrl(), is(nullValue()));
  }

  // --- Preferencia de tema ---

  @Test
  public void setThemePreferenceNormalizesTheTwoValidThemes() {
    user.setThemePreference("DARK");
    assertThat(user.getThemePreference(), is("dark"));

    user.setThemePreference(" light ");
    assertThat(user.getThemePreference(), is("light"));

    assertThat(User.isValidTheme("light"), is(true));
    assertThat(User.isValidTheme("DARK"), is(true));
    assertThat(User.isValidTheme("sepia"), is(false));
    assertThat(User.isValidTheme(null), is(false));
  }

  @Test
  public void setThemePreferenceClearsThePreferenceWithBlankOrNull() {
    user.setThemePreference("dark");
    user.setThemePreference("   ");
    assertThat(user.getThemePreference(), is(nullValue()));

    user.setThemePreference("dark");
    user.setThemePreference(null);
    assertThat(user.getThemePreference(), is(nullValue()));
  }

  @Test
  public void setThemePreferenceRejectsAValueOutsideTheTwoThemes() {
    assertThrows(IllegalArgumentException.class, () -> user.setThemePreference("sepia"));
    assertThat(user.getThemePreference(), is(nullValue()));
  }
}
