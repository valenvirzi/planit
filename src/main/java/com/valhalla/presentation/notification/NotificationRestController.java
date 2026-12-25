package com.valhalla.presentation.notification;

import com.valhalla.domain.notification.NotificationService;
import com.valhalla.domain.user.UserService;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * [NOTIF] Las mismas acciones de {@link NotificationController}, para hacerlas sin recargar
 * ({@code pages/notifications.js}). Sin JavaScript los forms de la bandeja siguen posteando alla.
 *
 * <p>Una fila y un grupo son lo mismo: una lista de ids. Cada uno se cruza con el destinatario de
 * la sesion, asi que un id ajeno o inexistente es un no-op (AC-09). Contesta los contadores que
 * quedan, porque el badge del navbar incluye filas que no estan en la pagina que se ve.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationRestController {

  private final NotificationService notificationService;
  private final UserService userService;

  @Autowired
  public NotificationRestController(
    NotificationService notificationService,
    UserService userService
  ) {
    this.notificationService = notificationService;
    this.userService = userService;
  }

  @PostMapping("/read")
  public Counts markRead(@RequestParam("ids") List<UUID> ids, Principal principal) {
    UUID me = idOf(principal);
    ids.forEach(id -> this.notificationService.markRead(me, id));
    return countsOf(me);
  }

  @PostMapping("/read-all")
  public Counts markAllRead(Principal principal) {
    UUID me = idOf(principal);
    this.notificationService.markAllRead(me);
    return countsOf(me);
  }

  @DeleteMapping
  public Counts delete(@RequestParam("ids") List<UUID> ids, Principal principal) {
    UUID me = idOf(principal);
    ids.forEach(id -> this.notificationService.delete(me, id));
    return countsOf(me);
  }

  @DeleteMapping("/read")
  public Counts deleteRead(Principal principal) {
    UUID me = idOf(principal);
    this.notificationService.deleteRead(me);
    return countsOf(me);
  }

  private UUID idOf(Principal principal) {
    return this.userService.getByEmail(principal.getName()).getId();
  }

  private Counts countsOf(UUID me) {
    long unread = this.notificationService.unreadCount(me);
    return new Counts(unread, Math.max(0, this.notificationService.count(me) - unread));
  }

  /** Lo que queda en la bandeja entera, no en la pagina. */
  public record Counts(long unread, long read) {}
}
