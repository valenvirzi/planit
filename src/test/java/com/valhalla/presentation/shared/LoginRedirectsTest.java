package com.valhalla.presentation.shared;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

public class LoginRedirectsTest {

  private static final String ADMIN_LANDING = "/admin/home";

  @Test
  public void shouldNotBeSignedInWithoutAnAuthentication() {
    assertThat(LoginRedirects.isSignedIn(null), is(false));
  }

  @Test
  public void shouldBeSignedInWithAnAuthentication() {
    assertThat(LoginRedirects.isSignedIn(authenticationWithRoles("ROLE_USER")), is(true));
  }

  @Test
  public void shouldLandAnAdminOnTheAdminHome() {
    assertThat(LoginRedirects.landingFor(authenticationWithRoles("ROLE_ADMIN")), is(ADMIN_LANDING));
  }

  @Test
  public void shouldLandACommonUserOnTheUserLanding() {
    // Contra la constante, no contra un literal: sobrevive el cambio de landing (p. ej. a /for-you)
    assertThat(
      LoginRedirects.landingFor(authenticationWithRoles("ROLE_USER")),
      is(LoginRedirects.USER_LANDING)
    );
  }

  @Test
  public void shouldNotBeAdminWithoutAnAuthentication() {
    assertThat(LoginRedirects.isAdmin(null), is(false));
  }

  @Test
  public void shouldBeAdminWithThePrefixedRole() {
    assertThat(LoginRedirects.isAdmin(authenticationWithRoles("ROLE_ADMIN")), is(true));
  }

  @Test
  public void shouldBeAdminWithTheBareRole() {
    assertThat(LoginRedirects.isAdmin(authenticationWithRoles("ADMIN")), is(true));
  }

  @Test
  public void shouldNotBeAdminWithAUserRole() {
    assertThat(LoginRedirects.isAdmin(authenticationWithRoles("ROLE_USER")), is(false));
  }

  @Test
  public void shouldRejectANullRedirect() {
    assertThat(LoginRedirects.isSafeInternalPath(null), is(false));
  }

  @Test
  public void shouldRejectABlankRedirect() {
    assertThat(LoginRedirects.isSafeInternalPath(" "), is(false));
  }

  @Test
  public void shouldRejectARedirectWithoutLeadingSlash() {
    assertThat(LoginRedirects.isSafeInternalPath("plans"), is(false));
  }

  @Test
  public void shouldRejectAProtocolRelativeRedirect() {
    assertThat(LoginRedirects.isSafeInternalPath("//otro-sitio.com"), is(false));
  }

  @Test
  public void shouldRejectARedirectWithAScheme() {
    assertThat(LoginRedirects.isSafeInternalPath("https://otro-sitio.com"), is(false));
  }

  @Test
  public void shouldRejectARedirectWithABackslash() {
    assertThat(LoginRedirects.isSafeInternalPath("/plans\\admin"), is(false));
  }

  @Test
  public void shouldRejectARedirectWithControlCharacters() {
    assertThat(LoginRedirects.isSafeInternalPath("/plans\r\njunk"), is(false));
  }

  @Test
  public void anyControlCharacterMakesThePathUnsafe() {
    assertThat(LoginRedirects.isSafeInternalPath("/\t/otro-sitio.com"), is(false));
    assertThat(LoginRedirects.isSafeInternalPath("/plans\u0000"), is(false));
  }

  @Test
  public void aPathWithItsOwnQueryStringIsSafe() {
    assertThat(LoginRedirects.isSafeInternalPath("/plans/5/public?intent=join"), is(true));
  }

  @Test
  public void shouldAcceptAnInternalPath() {
    assertThat(LoginRedirects.isSafeInternalPath("/plans/5/public"), is(true));
  }

  // --- afterLogin ---

  @Test
  public void shouldLandInTheLandingWhenTheRedirectIsTheSiteRoot() {
    // redirect=/ es lo que arma el navbar en la landing: significa "empece en el home", no
    // "vuelvo al home". Seguirlo dejaba al USER en / en vez del feed "Para vos".
    assertThat(
      LoginRedirects.afterLogin("/", authenticationWithRoles("ROLE_USER")),
      is(LoginRedirects.USER_LANDING)
    );
  }

  @Test
  public void shouldLandInTheLandingWhenTheRedirectIsMissingOrEmpty() {
    assertThat(
      LoginRedirects.afterLogin(null, authenticationWithRoles("ROLE_USER")),
      is(LoginRedirects.USER_LANDING)
    );
    assertThat(
      LoginRedirects.afterLogin("", authenticationWithRoles("ROLE_USER")),
      is(LoginRedirects.USER_LANDING)
    );
  }

  @Test
  public void shouldKeepADeepRedirectAfterLogin() {
    assertThat(
      LoginRedirects.afterLogin("/plans/5/public", authenticationWithRoles("ROLE_USER")),
      is("/plans/5/public")
    );
    assertThat(
      LoginRedirects.afterLogin("/for-you", authenticationWithRoles("ROLE_USER")),
      is("/for-you")
    );
  }

  @Test
  public void shouldFallBackToTheLandingOnAnUnsafeRedirect() {
    assertThat(
      LoginRedirects.afterLogin("https://otro-sitio.com", authenticationWithRoles("ROLE_USER")),
      is(LoginRedirects.USER_LANDING)
    );
  }

  @Test
  public void shouldLandAnAdminOnTheAdminHomeWhenTheRedirectIsTheSiteRoot() {
    assertThat(
      LoginRedirects.afterLogin("/", authenticationWithRoles("ROLE_ADMIN")),
      is(ADMIN_LANDING)
    );
  }

  // --- Destinos que devolverían a la persona a su home ---

  @Test
  public void anAdminAddressIsOnlyFollowedForAnAdmin() {
    for (String path : List.of("/admin", "/admin/plans", "/admin/plans?q=x", "/admin?x=1")) {
      assertThat(LoginRedirects.afterLogin(path, authenticationWithRoles("ROLE_ADMIN")), is(path));
      assertThat(
        LoginRedirects.afterLogin(path, authenticationWithRoles("ROLE_USER")),
        is(LoginRedirects.USER_LANDING)
      );
    }
    assertThat(
      LoginRedirects.afterLogin("/administrador", authenticationWithRoles("ROLE_USER")),
      is("/administrador")
    );
  }

  @Test
  public void theLoginPagesAreNeverADestination() {
    for (String path : List.of("/auth/login?redirect=/plans", "/auth/register", "/admin/login")) {
      assertThat(
        LoginRedirects.afterLogin(path, authenticationWithRoles("ROLE_USER")),
        is(LoginRedirects.USER_LANDING)
      );
      assertThat(
        LoginRedirects.afterLogin(path, authenticationWithRoles("ROLE_ADMIN")),
        is(ADMIN_LANDING)
      );
    }
  }

  // --- withDestination ---

  @Test
  public void theDestinationTravelsWholeInsideTheLoginUrl() {
    assertThat(
      LoginRedirects.withDestination("/auth/login", "/users?q=a&b"),
      is("/auth/login?redirect=%2Fusers%3Fq%3Da%26b")
    );
    assertThat(
      LoginRedirects.withDestination("/auth/login?error=true", "/plans"),
      is("/auth/login?error=true&redirect=%2Fplans")
    );
  }

  @Test
  public void anUnsafeDestinationIsLeftOutOfTheLoginUrl() {
    assertThat(LoginRedirects.withDestination("/auth/login", null), is("/auth/login"));
    assertThat(
      LoginRedirects.withDestination("/auth/login", "//otro-sitio.com"),
      is("/auth/login")
    );
  }

  private static Authentication authenticationWithRoles(String... roles) {
    List<GrantedAuthority> authorities = Arrays
      .stream(roles)
      .map(SimpleGrantedAuthority::new)
      .map(GrantedAuthority.class::cast)
      .toList();
    return new TestingAuthenticationToken("someone@example.com", "n/a", authorities);
  }
}
