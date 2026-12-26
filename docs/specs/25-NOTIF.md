# [NOTIF] Notificaciones: centro in-app

> Trello: [NOTIF] Notificaciones: centro in-app + push (origen: relevamiento de bugs 2026-10-22)
> **Note:** This is an SDD proposal. Implementation may change based on team decisions.

## Objetivo

Un usuario con sesion tiene un **centro de notificaciones in-app** (`/notifications`) que acumula
actividad relevante sobre el:

- **Nuevos seguidores** — "X te empezó a seguir" (evento de [FOLLOW]).
- **Nuevos participantes en planes propios** — "X se unió a tu plan Y".
- **Actividad de usuarios seguidos** — "X publicó un plan nuevo Y".
- **Acceso a planes propios** — alguien te expulsó o bloqueó tu acceso, o el dueño cambió tu rol de participante/editor.
- **Estado de un plan** — PlanIt desactivó un plan tuyo o en el que participás, o volvió a activar uno tuyo.

La navbar muestra una **campana con el contador de no-leidas** (badge). El centro lista leidas y no
leidas, mas nuevas primero, paginado de a 10, y permite marcar una o todas como leidas.

**Sin push en esta entrega**: las notificaciones push (planes populares cerca/pronto, invitaciones)
quedan como card separada.

## Pre-requisitos

- [FOLLOW] completed (`19-FOLLOW.md`): la relacion `follows` y `FollowRepository.findFollowers` son
  la fuente de destinatarios para "actividad de seguidos" y del evento de nuevo seguidor.
- [PPV]/[PLN] completed: `createPlan`, `joinPlan` por short code, solicitudes de unión e
  invitaciones resuelven participantes ya en `PlanServiceImpl`.
- [PROF] completed: el patron de identidad "el usuario sale de la sesión, el path nombra al objeto"
  se reusa en `/notifications/{id}/read`.

## Decisiones / aclaraciones

- **Agrupación de lectura (NGRP).** Cada evento conserva su propia fila persistida. En la bandeja,
  las filas no leídas de tipos repetibles se agrupan por tipo, plan y ventana de 24 horas; abrir un
  grupo marca todas sus filas como leídas. El badge y la paginación siguen contando filas.
- **El evento se escribe en la transacción del hecho.** No hay bus de eventos: el que dispara la
  accion (`FollowServiceImpl`, `PlanServiceImpl`) ya tiene los usuarios resueltos y llama directo a
  `NotificationService`. Un follow repetido o un join de quien ya participa no notifican porque el
  early-return del hecho original corta antes.
- **Qué cuenta como "actividad de seguidos".** Solo **publicaciones**: crear un plan publico, o
  pasar un plan existente de privado a publico. Editar un plan ya publico no genera ruido (AC-03).
- **Nombre del plan congelado.** La notificacion guarda el nombre del plan al nacer; si el plan se
  renombra o se borra despues, el texto viejo queda y el link puede caer al 404 del plan. Es
  decision de producto: la notificacion es un hecho historico, no una vista viva.
- **Unfollow no borra ni marca.** Dejar de seguir no toca las notificaciones existentes: leer o
  marcar es decision del destinatario, no del evento que las genero (AC-11).
- **Anti-spam de nuevo seguidor.** Si la misma persona deja de seguir y vuelve a seguir dentro de
  las 24 horas de la notificacion previa, no se crea otra fila. Pasada esa ventana, un nuevo follow
  vuelve a notificar (AC-01).
- **Anti-spam y agrupación son reglas distintas.** El anti-spam evita filas repetidas del mismo
  seguidor dentro de 24 horas; la agrupación de lectura resume filas de actores repetibles sin
  fusionar los eventos persistidos.
- **El badge es server-rendered.** `CurrentUserControllerAdvice` expone `unreadNotificationCount`
  en cada request; el render del redirect ya descuenta lo marcado, sin JS ni polling. En 0 no se
  pinta badge.
- **Las acciones no recargan.** Con JavaScript, `pages/notifications.js` intercepta los forms de la
  bandeja y usa `/api/notifications`, que contesta los contadores que quedan (`{unread, read}`):
  el badge cuenta filas que no estan en la pagina que se ve, asi que el cliente no puede deducirlos.
  Marcar pinta la fila en el lugar; borrar vuelve a pedir el fragmento de la pagina, porque entra
  una fila de la siguiente y un grupo puede cambiar de nombre o quedar de a uno. Los pedidos van de
  a uno, en orden. Sin JavaScript los mismos forms postean y redirigen; un grupo abierto muestra
  entonces su boton "Marcar leídas".
- **El foco no se pierde.** El boton "Marcar leída" desaparece al usarlo: el foco pasa a su fila y
  no al tachito de al lado, para que un segundo Enter no borre. Al borrar pasa a la fila mas
  cercana y, si no queda ninguna, al titulo.
- **Hace cuanto, no cuando.** La hora se lee como distancia ("Hace 5 min", "Hace 3 h", "Ayer",
  "Hace 4 días") y desde una semana como fecha; el momento exacto queda en `title`. "Ayer" y la
  fecha se cuentan en la zona de Buenos Aires, la de los planes, y no en la del servidor (UTC en
  Docker).
- **El numero del badge no es texto del DOM.** Viaja en `data-notifications-count` y se pinta con
  CSS `::after { content: attr(...) }` (brand.css): el pinneo E2E `WebPage.getNavbarItems`
  (`allTextContents`) sigue viendo el mismo set de siempre.
- **Nadie opera filas ajenas.** El id de la notificacion se cruza con el destinatario de la sesion
  en la busqueda (`findByIdAndRecipientId`): marcar una fila de otro es un no-op silencioso, no un
  403 con informacion (AC-09).
- **Rutas en la cadena default.** `/notifications**` cae en `anyRequest().authenticated()`: sin
  sesion redirige al login; los POST exigen CSRF como en [FOLLOW] (AC-08/AC-13).
- **Dejarse de seguir no retrocede el badge.** Las notificaciones viejas siguen contando hasta que
  el usuario las marca (AC-11).
- **Invitar también notifica (extensión, decisión de producto 2026-10-31).** La card original
  enumeraba tres eventos y las invitaciones no estaban ni a favor ni en contra; se decidió que el
  invitado reciba "X te invitó al plan Y". El destinatario siempre existe como `User`
  (`findInvitationRecipient` corta antes si no), así que la fila se escribe siempre, incluso si
  uno se invita a sí mismo. El link va a `/plans` (donde se aceptan las pendientes), no a
  `/plans/{id}`: el invitado todavía no participa y el detalle lo cortaría (AC-14).
- **Solicitudes de unión: ida y vuelta (decisión de producto 2026-11-01).** Pedir unirse a un plan
  privado notifica al dueño ("X solicitó unirse a tu plan Y", AC-15) y la respuesta —aceptada o
  rechazada— notifica al solicitante (AC-16): la solicitud es un pendiente de los dos y ninguna de
  las dos partes debería tener que entrar al plan para saber en qué quedó. El hook vive en
  `addJoinRequest`, no en `requestToJoin`, porque `joinPlan` con short code sobre un plan privado
  toma el mismo camino; la solicitud repetida corta antes y no duplica.
- **El centro es una bandeja de acciones, no un historial.** Cada fila enlaza al lugar donde esa
  notificacion se resuelve, y cuando la accion vive a mitad de pagina se lleva el ancla: la
  solicitud de union cae en `#join-requests-heading` del plan, que abre la card de solicitudes con
  Aceptar a la vista, y la invitacion en
  `#pending-invitations-heading` de `/plans`, no arriba. El rechazo no tiene acceso al plan, así
  que enlaza al landing publico, que siempre muestra el resumen y permite volver a solicitar
  (AC-07). El tile de pendiente se define en `brand.css` (`.notification-row*`) y no como
  utilidad suelta: `bg-blue-50` no tiene complemento oscuro, así que en modo oscuro la fila no
  leida quedaba con slab celeste brilloso y texto casi blanco encima (AC-17).
- **Vaciar la bandeja (decisión de producto 2026-11-01).** Además de marcar leída, cada fila se
  puede tirar con un tachito: la borrada es física, no un `read=true` tardío, porque la bandeja es
  una lista de pendientes y no un archivo histórico. El destinatario vuelve a salir de la sesión
  (`findByIdAndRecipientId` + `delete`), así que borrar por id ajeno no-opera igual que marcarlo
  (AC-09/AC-18). Desaparecer una fila no toca el hecho origen: unfollow, salida del plan y
  renombre siguen sin limpiar nada (AC-11).
- **Qué NO notifica.** Que alguien salga de un plan, levante un baneo, edite un plan público ya
  publicado o califique un plan. Dejar de seguir tampoco avisa. Las expulsiones, los baneos y los
  cambios de rol sí se notifican porque cambian el acceso o las capacidades de la persona.
- **Lo que decide la plataforma lo firma PlanIt.** Desactivar y reactivar un plan guarda en `actor`
  al admin que lo hizo, pero la bandeja dice "PlanIt" y no linkea a su perfil (AC-25).
- **Los tipos nuevos y las bases que ya existen.** Hibernate escribe los tipos como un `CHECK` al
  crear la tabla y no lo actualiza después: `JpaConfig` lo quita al arrancar, porque los tipos válidos
  ya los define `NotificationType`.

## Criterios de Aceptacion

| # | Criterio |
|---|----------|
| AC-01 | Seguir a un usuario crea una notificacion "X te empezó a seguir" para el seguido; repetir el follow o dejar de seguir y volver a seguir dentro de 24 horas no duplica la notificacion |
| AC-02 | Cuando un usuario pasa a ser participante de un plan ajeno (unirse por short code, solicitud aceptada o invitacion aceptada), el dueño recibe "X se unió a tu plan Y" |
| AC-03 | Crear un plan publico, o pasar un plan de privado a publico, crea "X publicó un plan nuevo Y" para cada seguidor del autor; editar un plan ya publico no notifica |
| AC-04 | `GET /notifications` lista las notificaciones del usuario de la sesion, mas nuevas primero, 10 por pagina, con paginacion previa/siguiente por `?page=N` |
| AC-05 | La navbar autenticada muestra una campana a `/notifications` con el numero de no-leidas; el numero desaparece en 0, y el nombre accesible de la campana lo incluye. Donde la campana queda dentro del menu (debajo de 1024px, o de 768px en admin), la hamburguesa lleva el mismo numero y lo dice en su nombre accesible |
| AC-06 | Marcar una leida (individual, grupo o "Marcar todas") baja el badge y es idempotente. Con JavaScript la fila, el resumen y todos los badges cambian sin recargar, y el foco queda en la fila; sin JavaScript, en el render siguiente |
| AC-07 | La notificacion linkia al lugar donde se resuelve: actor → `/profile/{id}`, plan propio → `/plans/{id}`, plan ajeno → `/plans/{id}/public`; cuando la accion vive en una seccion de la pagina, el link lleva su ancla (`/plans/{id}#join-requests-heading`, `/plans#pending-invitations-heading`) |
| AC-08 | Sin sesion, `/notifications` redirige al login; los POST de marcado exigen CSRF |
| AC-09 | El destinatario sale siempre de la sesion: marcar el id de una notificacion ajena no la modifica ni revela nada |
| AC-10 | El centro vacio muestra "Todavía no tenés notificaciones." |
| AC-11 | Borrar/deshacer el hecho origen (unfollow, salir del plan) no elimina ni marca notificaciones existentes |
| AC-12 | El texto de la notificacion es historico: renombre o eliminacion posterior del plan no reescriben la fila |
| AC-13 | `User` no gana una coleccion de notificaciones: listado, conteos y marcado son consultas sobre la tabla `notifications` |
| AC-14 | Invitar a un usuario a un plan crea "X te invitó al plan Y" para el invitado, con link a las pendientes de `/plans`; una invitacion que falla no notifica |
| AC-15 | Pedir unirse a un plan privado (solicitud o short code) crea "X solicitó unirse a tu plan Y" para el dueño, con link a la seccion Solicitudes del plan; repetir la solicitud no duplica |
| AC-16 | Aceptar o rechazar una solicitud crea "X aprobó/rechazó tu solicitud para el plan Y" para el solicitante: aceptada abre el plan, rechazada abre el landing publico (donde puede volver a solicitar) |
| AC-17 | La fila no leida se distingue de la leida (tinte + punto) y el tinte tiene su pareja oscura: ninguna fila queda con texto claro sobre fondo claro |
| AC-18 | Cada fila tiene un tachito: `POST /notifications/{id}/delete` (con CSRF) saca la fila propia de la bandeja y conserva la pagina; una fila ajena o inexistente es el mismo no-op silencioso de AC-09. Antes pregunta y dice cual se borra, igual que el tachito de un grupo (NGRP-007), porque no se recupera. Con JavaScript no recarga; sin JavaScript borra sin preguntar |
| AC-19 | Expulsar a un participante crea una notificación para esa persona con el nombre del plan, pero sin `relatedPlanId` ni enlace al plan |
| AC-20 | Banear a un participante crea una notificación para esa persona con el nombre del plan, pero sin `relatedPlanId` ni enlace al plan |
| AC-21 | Promover o degradar a un participante crea una notificación con enlace al plan; repetir el rol actual no crea otra |
| AC-22 | Cada fila dice hace cuanto fue: "Recién" en el primer minuto, minutos y horas en el primer dia, despues "Ayer" y "Hace N días", y desde una semana la fecha (con el año si no es el corriente). Es un `<time datetime>` con la fecha completa en `title` |
| AC-23 | Si marcar o borrar falla, un aviso lo dice y la fila queda como estaba; con la sesion vencida, el aviso pide iniciar sesion |
| AC-24 | Un nombre de plan o de persona sin espacios se parte: la bandeja no se ensancha en 320px |
| AC-25 | Desactivar un plan crea "PlanIt desactivó el plan Y" para el dueño, con "Motivo: …" si el admin escribió uno, y para cada participante, sin el motivo. Reactivarlo crea "PlanIt volvió a activar el plan Y" solo para el dueño. Las dos linkean al plan y no nombran al admin. Quien hace el cambio no se avisa a sí mismo, y si el estado no cambió no se avisa a nadie (25-PABM, AC-06) |

## Agrupación de lectura ([NGRP])

| # | Criterio |
|---|----------|
| NGRP-001 | Las notificaciones no leídas de igual tipo, plan y ventana de 24 horas aparecen como un grupo |
| NGRP-002 | El texto resume los actores: "Ana y 2 más" o "Ana, Luis y 3 más" |
| NGRP-003 | Abrir un grupo marca como leídas todas sus filas y mantiene el grupo desplegado, sin recargar ni mover el foco |
| NGRP-004 | El badge y la paginación cuentan filas, no grupos |
| NGRP-005 | Solo se agrupan seguidores, participantes y planes de usuarios seguidos; invitaciones, solicitudes, avisos de acceso y de estado de un plan quedan individuales |
| NGRP-006 | Cada fila dentro del grupo conserva su borrado individual, que pregunta como el de una fila suelta (AC-18) |
| NGRP-007 | El grupo entero se elimina con un tachito como el de las filas, cuyo nombre accesible dice cuantas notificaciones y de que grupo; antes pregunta (`components/confirm-dialog.html`) |

## Escenarios de Test

### Tests Unitarios (`domain/notification/NotificationTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-01 | La notificacion nace no-leida, sin id ni timestamp (los pone la base) | AC-01 |
| U-02 | La notificacion con plan congela id y nombre | AC-12 |
| U-03 | `markAsRead` es idempotente | AC-06 |
| U-04 | Los trece tipos existen y `valueOf` round-tripa | AC-01..AC-03, AC-14..AC-16, AC-19..AC-21, AC-25 |
| U-16 | Solo los avisos de estado de un plan los firma PlanIt, y no se agrupan | AC-25, NGRP-005 |

### Tests Unitarios (`infrastructure/notification/NotificationServiceImplTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-01 | `notifyNewFollower` guarda la notificacion al seguido y omite otra si el mismo actor ya notifico en las ultimas 24 horas | AC-01 |
| U-02 | `notifyNewParticipant` guarda al dueño con el plan congelado | AC-02 |
| U-03 | Sin dueño o dueño == participante no escribe nada | AC-02 |
| U-04 | `notifyNewPlan` escribe una fila por cada seguidor | AC-03 |
| U-05 | Autor sin seguidores no escribe nada | AC-03 |
| U-06 | `list`/`count`/`unreadCount` delegan al repositorio | AC-04, AC-05 |
| U-07 | `markRead` encuentra la fila del destinatario y la marca | AC-06 |
| U-08 | `markRead` con id inexistente o ajeno es no-op silencioso | AC-09 |
| U-09 | `markAllRead` delega en una sola escritura | AC-06 |
| U-10 | `notifyInvitation` guarda al invitado con el plan congelado | AC-14 |
| U-11 | `notifyJoinRequest` guarda al dueño con el plan congelado | AC-15 |
| U-12 | `notifyJoinRequestResponse` aceptada guarda al solicitante con tipo `JOIN_REQUEST_ACCEPTED` | AC-16 |
| U-13 | `notifyJoinRequestResponse` rechazada usa `JOIN_REQUEST_REJECTED` | AC-16 |
| U-14 | `delete` tira la fila del destinatario; id ajeno o inexistente no borra nada | AC-18, AC-09 |
| U-17 | `notifyPlanDeactivated` guarda al dueño con el motivo y a cada participante sin él | AC-25 |
| U-18 | `notifyPlanDeactivated` no le avisa al admin que lo hizo | AC-25 |
| U-19 | `notifyPlanDeactivated` sin dueño ni participantes no escribe nada | AC-25 |
| U-20 | `notifyPlanReactivated` guarda solo al dueño, salvo que lo haya hecho esa persona | AC-25 |

### Tests Unitarios (`domain/notification/NotificationGroupingTest.java`)

| # | Test | Criterio que cubre |
|---|------|--------------------|
| T-NGRP-001 | Agrupación por tipo, plan y ventana de 24 horas; texto de actores | NGRP-001, NGRP-002 |
| T-NGRP-002 | Invitaciones, solicitudes y otros tipos no repetibles quedan individuales | NGRP-005 |

### Tests Unitarios (`infrastructure/follow/FollowServiceImplTest.java` y `infrastructure/plan/PlanServiceImplTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-10 | Follow feliz notifica; follow repetido no notifica de nuevo | AC-01 |
| U-11 | `createPlan` publico notifica plan nuevo; privado no | AC-03 |
| U-12 | `updatePlan` privado→publico notifica una vez; editar un publico no | AC-03 |
| U-13 | `joinPlan` publico notifica al dueño; el que ya participa no | AC-02 |
| U-14 | Aceptar solicitud de unión notifica al dueño y cierra la del solicitante | AC-02, AC-16 |
| U-15 | Aceptar invitación notifica al dueño | AC-02 |
| U-16 | `inviteParticipant` notifica al invitado; una invitacion rechazada por permisos no notifica | AC-14 |
| U-17 | `requestToJoin` notifica al dueño; solicitud repetida no duplica | AC-15 |
| U-18 | Rechazar una solicitud no suma participante pero si notifica al solicitante | AC-16 |

### Tests Unitarios (`presentation/notification/NotificationControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-20 | Primera pagina con mas filas: `hasNext` sin `hasPrev` | AC-04 |
| U-21 | Pagina negativa se aclampa a 0 | AC-04 |
| U-22 | Pagina fuera de rango cae a la ultima | AC-04 |
| U-23 | Cero notificaciones: vacio en pagina 0 | AC-10 |
| U-24 | `markRead` marca al destinatario de la sesion y conserva la pagina | AC-06, AC-09 |
| U-25 | `markAllRead` delega la escritura masiva y redirige al centro | AC-06 |
| U-26 | `delete` saca la fila del destinatario de la sesion y conserva la pagina | AC-18 |

### Tests Unitarios (`presentation/notification/NotificationTimesTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-40 | Menos de un minuto, o un reloj apenas adelantado: "Recién" | AC-22 |
| U-41 | Menos de un dia: minutos y horas, aunque ya sea otro dia del calendario | AC-22 |
| U-42 | Desde un dia: "Ayer" y "Hace N días" segun el calendario de Buenos Aires | AC-22 |
| U-43 | Desde una semana: la fecha, con el año solo si cambia | AC-22 |
| U-44 | La fecha completa del `title` | AC-22 |

### Tests Unitarios (`presentation/notification/NotificationRestControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-50 a U-53 | Marcar, marcar todas, borrar y borrar leidas operan sobre el usuario de la sesion y contestan los contadores de despues | AC-06, AC-09, AC-18 |

### Tests Unitarios (`infrastructure/web/CurrentUserControllerAdviceTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-30 | El advice expone el unread count del usuario con sesion | AC-05 |
| U-31 | Principal sintetico (MockMvc) badge en 0, sin romper la pagina | AC-05 |
| U-32 | Sin sesion no se consultan las notificaciones | AC-08 |

### Tests de Integracion (`integration/NotificationIntegrationTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-01 | El follow crea la notificacion, unfollow + refollow dentro de 24 horas no duplica y el listado muestra la fila pendiente | AC-01, AC-04, AC-17 |
| I-03 | Marcar leida individual baja el badge y la fila pasa a estado leido | AC-06, AC-17 |
| I-04 | Dejar de seguir no borra ni marca la notificacion | AC-11 |
| I-05 | Marcar todas vacia el badge de una accion | AC-06 |
| I-06 | Paginacion de a 10 con ventana siguiente y links | AC-04 |
| I-07 | Marcar el id de una fila ajena es no-op | AC-09 |
| I-08 | `GET /notifications` sin sesion redirige al login | AC-08 |
| I-09 | Join por short code notifica al dueño del plan | AC-02 |
| I-10 | Plan publico nuevo notifica a los seguidores | AC-03 |
| I-11 | Invitacion notifica al invitado, linkia las pendientes y no filtra el email del invitador | AC-14, AC-12, AC-07 |
| I-12 | Solicitud de unión notifica al dueño con link a la seccion Solicitudes | AC-15, AC-07 |
| I-13 | Aceptar y rechazar notifican al solicitante, cada uno a su destino | AC-16, AC-07 |
| I-14 | El tachito saca la fila propia y la bandeja queda vacia; el id de una fila ajena no borra nada y sin CSRF es 403 | AC-18, AC-09, AC-13, AC-10 |
| T-NGRP-003 | Abrir un grupo marca todas sus filas como leídas y lo deja desplegado | NGRP-003 |
| T-NGRP-004 | El badge sigue contando filas; tres seguidores aparecen en un grupo | NGRP-001, NGRP-002, NGRP-004 |
| T-NGRP-005 | Se puede borrar una fila individual y borrar el grupo completo | NGRP-006 |
| I-19 | El tachito del grupo dice cual es y lleva su pregunta; el form de marcar trae boton para cuando no hay JavaScript | NGRP-007, NGRP-003 |
| I-20 | La hora de la fila es relativa y la exacta va en `title` | AC-22 |
| I-21 | `POST /api/notifications/read` y `/read-all` contestan los contadores y no tocan filas ajenas | AC-06, AC-09 |
| I-22 | `DELETE /api/notifications` y `/read` contestan los contadores y no tocan filas ajenas | AC-18, AC-09 |
| I-23 | La API exige sesion y CSRF | AC-08 |
| I-24 | El tachito de una fila, suelta o dentro de un grupo, lleva su pregunta | AC-18, NGRP-006 |

Los avisos de un plan desactivado, en la bandeja de cada quien: `DeactivatedPlanNoticeTest`
(25-PABM, I-20 a I-25), AC-25.

### E2E (minimos)

| # | Test | Flujo | AC que cubre |
|---|------|-------|-------------|
| E-01 | `NotificationE2E` | Seguir a un autor por UI; el autor ve el badge en la campana, navega al centro, marca leida con el teclado, el badge vuelve a 0 con el foco en la fila, y "Borrar leídas" pregunta y deja la bandeja vacia, todo sin recargar | AC-01, AC-05, AC-06, AC-07, AC-18 |
| E-02 | `NotificationE2E` | Tres seguidores nuevos aparecen en un grupo "Ana y 2 más"; abrirlo marca las tres filas como leídas; se borra una y despues el grupo, sin recargar | NGRP-001..NGRP-007 |
| E-03 | `NotificationE2E` | Si el pedido falla, el aviso lo dice, la fila sigue sin leer y se puede reintentar | AC-23 |
| E-04 | `NotificationE2E` | Sin JavaScript se marca un grupo y se borra una fila con los forms | AC-06, AC-18, NGRP-003 |
| E-05 | `NotificationE2E` | Un nombre de plan sin espacios no ensancha la bandeja en 320px | AC-24 |
| E-06 | `NotificationE2E` | Confirmar el borrado de un grupo mientras termina otro borrado no se pierde | AC-18, NGRP-007 |
| E-07 | `NotificationE2E` | Borrar una sola pregunta y dice cual es; Escape no la borra y devuelve el foco al tachito; al confirmar se va sin recargar | AC-18 |
| T-NGRP-006 | Gate: `pwsh -File scripts/gate.ps1 all` en verde | Todos |

## Referencia de Implementacion

> Los pasos a continuacion son guia de implementacion, no reemplazan los criterios de aceptacion.

### 1. Entidad y tipos

File: `src/main/java/com/valhalla/domain/notification/Notification.java` (crear)

```java
@Entity
@Table(name = "notifications")
public class Notification {

  @Id
  @UuidGenerator(algorithm = UuidVersion7Generator.class)
  private UUID id;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "recipient_id", nullable = false)
  private User recipient;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "actor_id", nullable = false)
  private User actor;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private NotificationType type; // incluye eventos de seguimiento, planes, acceso y rol

  @Column(name = "related_plan_id")
  private UUID relatedPlanId;

  @Column(name = "related_plan_name")
  private String relatedPlanName;

  @Column(name = "read_flag", nullable = false)
  private boolean read;

  @CreationTimestamp
  @Column(name = "created_at", updatable = false, nullable = false)
  private Instant createdAt;

  public void markAsRead() { this.read = true; }
}
```

`hbm2ddl.auto=update` crea la tabla: no hay migraciones en el proyecto. `ResetDatabase` (E2E) debe
borrar `notifications` antes de `users` por las dos FK.

### 2. Puertos y adaptadores

`domain/notification/NotificationRepository` (save, saveAll, `findByRecipientId(id, page, size)`,
`countByRecipientId`, `countUnreadByRecipientId`, `findByIdAndRecipientId`, `markAllRead`, `delete`)
con `infrastructure/notification/NotificationRepositoryImpl` delegando en `JpaNotificationRepository`
(Spring Data; la ventana usa `Pageable` para no ensuciar el puerto).

### 3. Servicio

`domain/notification/NotificationService` + `infrastructure/notification/NotificationServiceImpl`:

```java
void notifyNewFollower(User follower, User followed);            // recipient = followed
void notifyNewParticipant(User participant, User owner, UUID planId, String planName); // no-op si owner null o owner == participant
void notifyNewPlan(User owner, UUID planId, String planName);    // una fila por seguidor (FollowRepository.findFollowers)
List<Notification> list(UUID recipientId, int page, int size);
long count(UUID recipientId);  long unreadCount(UUID recipientId);
void markRead(UUID recipientId, UUID notificationId);            // findByIdAndRecipientId -> no-op si ajeno
void markAllRead(UUID recipientId);
void delete(UUID recipientId, UUID notificationId);              // mismo cruce: ajena o inexistente, no-op (AC-18)
```

### 4. Hooks en origen

- `FollowServiceImpl.follow`: tras `save(new Follow(...))`, `notifyNewFollower(follower, followed)`.
  El early-return evita el follow repetido y el servicio de notificaciones aplica una ventana de
  24 horas por destinatario, actor y tipo para evitar duplicados tras unfollow + refollow (AC-01).
- `PlanServiceImpl`: `notifyNewParticipant` en los tres caminos que suman participante
  (`joinPlan` publico, `respondToJoinRequest` accept, `respondToInvitation` accept);
  `notifyNewPlan` en `createPlan` si `isPublic` y en `updatePlan` cuando `isPublic` pasa de
  falso a verdadero (AC-03).

### 5. Controller y badge

`presentation/notification/NotificationController`: `GET /notifications` (page aclampado,
PAGE_SIZE=10), `POST /notifications/{id}/read` (conserva `?page`), `POST /notifications/read-all`.
`NotificationRestController` repite las acciones para hacerlas sin recargar, por lista de ids.
Identidad desde `Authentication` como en [FOLLOW] (AC-09).

`CurrentUserControllerAdvice.unreadNotificationCount` expone el contador a todos los templates;
`components/navbar.html` pinta `#navbar-notifications` con `data-notifications-count` y `brand.css`
lo renderiza por `::after { content: attr(data-notifications-count) }` (AC-05, sin tocar el pinneo
de `getNavbarItems`). En mobile, el item `#menu-notifications` del modal del navbar lleva el mismo
contador como texto.

### 6. Vista

`templates/pages/notifications/list.html`: header con "Marcar todas como leídas" (solo si hay
pendientes), lista con estado vacio `#notifications-empty`, filas `data-testid="notification"` con
`data-read`, texto por tipo (`th:switch` sobre `n.type.name()`), link al actor y al plan segun AC-07,
boton "Marcar leída" por fila no-leida y paginacion Anteriores/Siguientes.

## Archivos a crear/modificar

| Archivo | Accion |
|---------|--------|
| `domain/notification/Notification.java` | Crear (entidad) |
| `domain/notification/NotificationType.java` | Crear (enum de tipos) |
| `domain/notification/NotificationRepository.java` | Crear (puerto) |
| `domain/notification/NotificationService.java` | Crear (interfaz) |
| `infrastructure/notification/JpaNotificationRepository.java` | Crear (Spring Data) |
| `infrastructure/notification/NotificationRepositoryImpl.java` | Crear (adaptador) |
| `infrastructure/notification/NotificationServiceImpl.java` | Crear (reglas AC-01..AC-03, AC-09) |
| `infrastructure/follow/FollowServiceImpl.java` | Actualizar (hook de nuevo seguidor) |
| `infrastructure/plan/PlanServiceImpl.java` | Actualizar (hooks de participante y publicacion) |
| `presentation/notification/NotificationController.java` | Crear (listado + marcado) |
| `presentation/notification/NotificationRestController.java` | Crear (acciones sin recargar) |
| `presentation/notification/NotificationTimes.java` | Crear (hace cuanto fue) |
| `resources/core/js/pages/notifications.js` | Crear (bandeja sin recargar) |
| `infrastructure/web/CurrentUserControllerAdvice.java` | Actualizar (`unreadNotificationCount`) |
| `templates/components/navbar.html` | Actualizar (campana con badge) |
| `templates/components/navbar-menu.html` | Actualizar (item "Notificaciones" mobile) |
| `templates/pages/notifications/list.html` | Crear (centro) |
| `resources/css/brand.css` | Actualizar (badge por `::after attr()`) |
| `domain/follow/FollowService.java` (javadoc) / `CONTEXT.md` | Actualizar ("no envía notificaciones" deja de ser cierto) |
| `infrastructure/notification/*Test.java`, `domain/notification/NotificationTest.java` | Crear (U-01..U-13) |
| `infrastructure/follow/FollowServiceImplTest.java` | Actualizar (U-10) |
| `infrastructure/plan/PlanServiceImplTest.java` | Actualizar (U-11..U-18) |
| `presentation/notification/NotificationControllerTest.java` | Crear (U-20..U-25) |
| `infrastructure/web/CurrentUserControllerAdviceTest.java` | Actualizar (U-30..U-32) |
| `integration/NotificationIntegrationTest.java` | Crear (I-01..I-13) |
| `e2e/NotificationE2E.java` | Crear (E-01) |
| `e2e/ResetDatabase.java` | Actualizar (`DELETE FROM notifications`) |
