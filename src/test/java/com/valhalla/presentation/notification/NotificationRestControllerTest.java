package com.valhalla.presentation.notification;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.valhalla.domain.notification.NotificationService;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserService;
import com.valhalla.presentation.notification.NotificationRestController.Counts;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/**
 * [NOTIF] AC-06/AC-18 sin recargar: cada accion opera sobre el usuario de la sesion y contesta los
 * contadores que quedan despues de hacerla.
 */
public class NotificationRestControllerTest {

  private static final UUID ME_ID = UUID.fromString("0192f0a1-0000-7000-8000-00000000000a");
  private static final UUID FIRST_ID = UUID.fromString("0192f0a1-0000-7000-8000-000000000077");
  private static final UUID SECOND_ID = UUID.fromString("0192f0a1-0000-7000-8000-000000000078");
  private static final Principal ME = () -> "grace@test.com";

  private NotificationRestController controller;
  private NotificationService notificationServiceMock;
  private InOrder inOrder;

  @BeforeEach
  public void init() {
    this.notificationServiceMock = mock(NotificationService.class);
    UserService userServiceMock = mock(UserService.class);
    User user = new User();
    user.setId(ME_ID);
    when(userServiceMock.getByEmail(ME.getName())).thenReturn(user);
    when(this.notificationServiceMock.count(ME_ID)).thenReturn(7L);
    when(this.notificationServiceMock.unreadCount(ME_ID)).thenReturn(2L);
    this.controller = new NotificationRestController(this.notificationServiceMock, userServiceMock);
    this.inOrder = inOrder(this.notificationServiceMock);
  }

  @Test
  public void U50_markRead_marcaCadaFilaYDespuesCuenta() {
    Counts counts = this.controller.markRead(List.of(FIRST_ID, SECOND_ID), ME);

    this.inOrder.verify(this.notificationServiceMock).markRead(ME_ID, FIRST_ID);
    this.inOrder.verify(this.notificationServiceMock).markRead(ME_ID, SECOND_ID);
    this.inOrder.verify(this.notificationServiceMock).unreadCount(ME_ID);
    assertThat(counts, is(new Counts(2L, 5L)));
  }

  @Test
  public void U51_markAllRead_delegaLaEscrituraMasivaYDespuesCuenta() {
    Counts counts = this.controller.markAllRead(ME);

    this.inOrder.verify(this.notificationServiceMock).markAllRead(ME_ID);
    this.inOrder.verify(this.notificationServiceMock).unreadCount(ME_ID);
    assertThat(counts, is(new Counts(2L, 5L)));
  }

  @Test
  public void U52_delete_borraCadaFilaYDespuesCuenta() {
    Counts counts = this.controller.delete(List.of(FIRST_ID, SECOND_ID), ME);

    this.inOrder.verify(this.notificationServiceMock).delete(ME_ID, FIRST_ID);
    this.inOrder.verify(this.notificationServiceMock).delete(ME_ID, SECOND_ID);
    this.inOrder.verify(this.notificationServiceMock).unreadCount(ME_ID);
    assertThat(counts, is(new Counts(2L, 5L)));
  }

  @Test
  public void U53_deleteRead_borraLasLeidasYDespuesCuenta() {
    Counts counts = this.controller.deleteRead(ME);

    this.inOrder.verify(this.notificationServiceMock).deleteRead(ME_ID);
    this.inOrder.verify(this.notificationServiceMock).unreadCount(ME_ID);
    assertThat(counts, is(new Counts(2L, 5L)));
  }
}
