package com.valhalla.infrastructure;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.valhalla.domain.exception.UserAlreadyExists;
import com.valhalla.domain.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

public class UserSeederTest {

  private final UserService userService = mock(UserService.class);
  private final MockEnvironment environment = new MockEnvironment();

  @Test
  public void inDevelopmentItCreatesTheKnownAdmin() {
    seed();

    verify(userService).create("test@unlam.edu.ar", "password", "ADMIN", "Admin", "PlanIt");
  }

  @Test
  public void aDeploymentWithoutCredentialsGetsNoAdmin() {
    environment.setProperty("live.reload", "false");
    environment.setProperty("ADMIN_EMAIL", "admin@example.com");

    seed();

    verifyNoInteractions(userService);
  }

  @Test
  public void aDeploymentGetsTheAdminItConfiguresAndNotTheKnownOne() {
    environment.setProperty("live.reload", "false");
    environment.setProperty("ADMIN_EMAIL", "admin@example.com");
    environment.setProperty("ADMIN_PASSWORD", "una clave larga");

    seed();

    verify(userService).create("admin@example.com", "una clave larga", "ADMIN", "Admin", "PlanIt");
    verifyNoMoreInteractions(userService);
  }

  @Test
  public void anExistingAdminIsLeftAlone() {
    doThrow(new UserAlreadyExists())
      .when(userService)
      .create(anyString(), anyString(), any(), any(), any());

    seed();

    verify(userService, times(1)).create(anyString(), anyString(), any(), any(), any());
    verifyNoMoreInteractions(userService);
  }

  private void seed() {
    new UserSeeder(environment, userService).onApplicationEvent(null);
  }
}
