# [PLN] Crear Plan

> Trello: https://trello.com/c/vij4lVFO/5-pln-crear-plan
> **Note:** This is an SDD proposal. Implementation may change based on team decisions.

## Objetivo

El usuario puede crear, editar y eliminar planes con nombre, descripcion, fecha y visibilidad (publico/privado). Cada plan tiene un shortCode unico para compartir.

## Invitaciones y participantes en el detalle

Desde `/plans/{id}`, el dueño y los editores pueden incorporar a una persona
registrada mediante su correo y elegir el rol Participante o Editor. La invitación
queda pendiente hasta que el destinatario acepte o rechace en Mis planes. No se envía un email.
La asignación de roles sobre participantes existentes, en cambio, es exclusiva del dueño:
los editores conservan la invitación (incluido proponer el rol Editor), pero no pueden
ascender ni degradar a nadie.

En un plan público, cualquier usuario con sesión iniciada puede incorporar
personas registradas con el rol Participante. La asignación del rol Editor queda
reservada al dueño y a los editores. En un plan privado, solo ellos pueden invitar;
el detalle es accesible al dueño y a los participantes.

Los planes públicos se pueden consultar en `/plans/{id}` sin registrarse ni iniciar
sesión. Para visitantes anónimos, el detalle es de solo lectura: no muestra formularios
para invitar, editar, eliminar, cambiar roles o salir del plan. Los intentos de escritura
sin sesión requieren iniciar sesión aunque se envíe un token CSRF válido. Los planes
privados mantienen su restricción de acceso. Consultar información de los lugares
y navegar por el mapa no modifica el plan.

La visibilidad es la única regla de acceso por link: un plan público puede abrirse
sin sesión; un plan privado muestra a quien tenga el link una landing con un resumen
sanitizado y la opción de solicitar participación (ver la spec `21-PET`). No hay una
configuración de "compartir por link": "Compartir" manda la URL y el acceso lo define la
visibilidad del plan. Con un plan privado el detalle lo explica antes y ofrece hacerlo
público en el momento (`25-STD`, AC-22), con `POST /api/plans/{id}/publish`: solo quien
puede editar el plan, no toca ningún otro dato y avisa a los seguidores una sola vez.

La configuración del plan vive en una única sección `#configuracion` del detalle, sin
navegación por anclas, con una pestaña por formulario: **Datos básicos** (`#config-datos`),
**Presupuesto** (`#config-presupuesto`) y **Roles y permisos** (`#config-roles`). Cada
pestaña tiene su botón de guardar, así que pasar a otra con cambios sin guardar pregunta
antes. Los **baneados** (`#banned-participants`) se abren desde Participantes y las
**solicitudes** (`#join-requests-dialog`), desde el botón de la cabecera, que aparece solo
cuando hay alguna. El dueño y los editores administran
datos, solicitudes y bans; solo el dueño ve y envía los selectores de permisos. No hay
página separada de configuración: `GET /plans/{id}/settings` redirige al detalle con la
pestaña de permisos abierta y
`POST /plans/{id}/settings` sigue siendo owner-only. El paso 3 del wizard de `/explore`
usa el mismo fragmento de permisos y los mismos defaults que `#config-roles`.

Si el detalle falla al evaluar `isPlanParticipant` con un valor nulo, comprobar que
el controlador y la plantilla correspondan a la misma versión. En desarrollo con
Docker, `docker compose restart app` recompila y carga las clases actualizadas.
La condición del formulario para salir del plan compara explícitamente los valores
booleanos para tolerar la ausencia de ese atributo durante una actualización.

El formulario envía `POST /plans/{id}/participants/invite`, con `participantEmail`
y `role` (`guest` para Participante, valor predeterminado; `editor` para Editor).
La operación requiere una sesión iniciada, valida los permisos en el servicio y
requiere un token CSRF. Si el correo no está registrado, la persona ya tiene una
invitación pendiente para ese plan o ya pertenece
al plan, el detalle vuelve con Participantes abierto, el motivo debajo del correo y lo que
se había cargado (correo, rol y canal), sin modificar los participantes ni sus roles.

Debajo de la lista de participantes, "Invitaciones pendientes" muestra a quién se invitó y
con qué rol, sin el correo. La ven quienes editan el plan o pueden invitar.
`POST /plans/{id}/invitations/{invitationId}/cancel` la retira: puede hacerlo quien edita el
plan o quien la mandó, mientras siga participando; al resto le responde como un plan
inexistente. Una invitación cancelada ya no se puede aceptar, y se puede volver a invitar.

La lista incluye al dueño una sola vez y muestra el nombre completo, el rol y un link
al perfil público de cada persona. El correo nunca se muestra como texto: solo viaja
en los campos ocultos de las acciones autorizadas (cambiar rol, eliminar, banear y
quitar el baneo). Mantiene el
orden por correo sin distinguir mayúsculas y minúsculas. Solo quienes pertenecen al plan
pueden salir; el dueño no puede hacerlo. El dueño ve el formulario de rol para el resto
de participantes; los editores ven el rol como insignia de solo lectura.

Desde la lista de participantes, el dueño y los editores pueden eliminar participantes
con el botón Eliminar del plan. Eliminar y Banear preguntan antes: el diálogo nombra a la
persona y dice qué le pasa. Solo el dueño puede eliminar editores. El dueño no
puede ser eliminado; un editor utiliza Salir del plan para retirarse por su cuenta.
`POST /plans/{id}/participants/remove` recibe `participantEmail`, exige sesión y token
CSRF, y valida estos permisos en el servicio. La eliminación quita la participación,
el rol Editor y cualquier invitación pendiente de esa persona para el mismo plan.
No elimina su cuenta ni modifica otros planes. En planes privados, la persona eliminada
pierde el acceso al detalle; en planes públicos conserva el acceso de lectura público.

En `/plans`, las invitaciones pendientes del usuario con sesión iniciada van antes que la
lista de planes, en todas las pantallas. Sin ninguna, el aviso queda en la columna lateral,
que en pantallas pequeñas aparece debajo de la lista.
Cada invitación muestra el nombre del plan, nombre completo y correo de quien invitó,
el rol ofrecido y las acciones Aceptar y Rechazar. Una invitación a un plan privado
no permite consultar su detalle antes de aceptar.

`POST /plans/{id}/invitations/{invitationId}/respond` recibe `accept=true` o
`accept=false`, exige sesión y token CSRF, y valida que la invitación corresponda
al plan y al usuario que responde. Al aceptar se incorpora al destinatario con el
rol ofrecido; al rechazar no se incorpora. En ambos casos se elimina la invitación
pendiente y se vuelve a Mis planes con un mensaje. Una respuesta repetida no cambia
la participación. Si la persona ya se unió por código, la respuesta no modifica
su rol actual. Después de un rechazo se puede enviar una nueva invitación.

Las invitaciones se guardan en `plan_invitations`, con plan, destinatario, remitente,
rol y versión para controlar respuestas concurrentes. La combinación de plan y
destinatario es única. Eliminar un plan elimina también sus invitaciones pendientes.
Las participaciones existentes se mantienen; no se convierten en invitaciones.

`Plan` agrupa participantes, editores e invitaciones en el componente embebido
`PlanManager`. Las tablas `plan_participants`, `plan_editors` y `plan_invitations`
conservan sus nombres, columnas, restricciones y relaciones; esta refactorización
no necesita migrar datos. Los métodos públicos de `Plan` delegan en el componente.
Las consultas de participación e invitaciones recorren `plan.planManager`.

Los nombres de columnas y roles utilizados repetidamente se centralizan en constantes.
La creación de invitaciones separa la validación de permisos, rol, búsqueda del
destinatario y comprobación de pertenencia o invitación pendiente, conservando el
comportamiento y los mensajes. Las reglas de PMD permanecen activadas sin supresiones.

La cobertura en `PlanServiceImplTest` y `PlanControllerIntegrationTest` verifica
invitaciones del dueño y de editores, invitaciones de usuarios con sesión a planes públicos,
consulta anónima de solo lectura y rechazo de escrituras anónimas,
rechazo de permisos insuficientes, correos desconocidos y duplicados, persistencia
de roles, protección CSRF y visualización del nombre completo, rol y link al perfil sin
exponer el correo. También verifica que solo el dueño cambie roles existentes: un editor
o un tercero reciben la respuesta de plan inexistente y el rol queda intacto.
Además cubre persistencia de invitaciones pendientes, aceptación como Editor
o Participante, rechazo, aislamiento por destinatario, intentos de responder por otra
persona, duplicados, respuestas repetidas y eliminación de invitaciones con el plan.

## Mis planes

`/plans` junta los planes propios y los que organiza otra persona, ordenados por lo que viene:

1. **Próximos**, del más cercano al más lejano por fecha y hora. Un plan de varios días sigue
   acá hasta que termina su último día (`Plan.isPast`, con el día de Buenos Aires).
2. **Sin fecha**, solo si hay alguno.
3. **Pasados**, del más reciente al más viejo, en un `<details>` plegado que dice cuántos son.
   Se abre con teclado y sin JavaScript.

La tarjeta de un plan ajeno dice quién lo organiza y no ofrece compartir ni eliminar. Al lado
de "Crear plan" hay links a "Mi calendario" y a "Sorprendeme".

## Pre-requisitos

- [LOG] completed (Spring Security configured)

## Criterios de Aceptacion

| # | Criterio |
|---|----------|
| AC-01 | El usuario puede ver la lista de sus planes en /plans |
| AC-02 | El usuario puede crear un plan nuevo con nombre, descripcion, fecha y visibilidad |
| AC-03 | El nombre del plan es obligatorio: hasta 255 caracteres y no puede ser solo espacios. La descripción admite 2048 y la nota de cada parada, 255. Los campos frenan en el límite y el servidor lo exige con el motivo |
| AC-04 | La visibilidad por defecto es PRIVATE |
| AC-05 | Al crear un plan se genera un shortCode unico automaticamente |
| AC-06 | Al crear un plan valido se redirige a /plans/{id} |
| AC-07 | El usuario puede ver el detalle de un plan (nombre, descripcion, fecha, visibilidad) |
| AC-08 | El usuario puede eliminar un plan desde la lista |
| AC-09 | Al eliminar un plan se redirige a /plans |
| AC-10 | GET /plans muestra solo los planes del usuario logueado |
| AC-11 | `POST /plans` crea un plan nuevo desde un formulario y `POST /api/plans`, desde el creador de `/explore`: responde el link del plan o el campo a corregir con su motivo. Con un `draftId` repetido por la misma persona no crea otro: devuelve el que ya existe |
| AC-12 | PUT /plans/{id} actualiza un plan existente. Con un dato inválido no guarda nada y devuelve el detalle con "Configuración del plan" abierta, el error en su campo y todo lo que se había cambiado |
| AC-13 | DELETE /plans/{id} elimina un plan |
| AC-14 | Solo el dueño cambia el rol de participantes existentes. Editores, participantes y terceros reciben la misma respuesta que un plan inexistente, y el rol no se modifica |
| AC-15 | El detalle del plan nunca muestra el correo de los participantes como texto: muestra nombre completo, rol y link al perfil. El correo solo aparece en campos ocultos de acciones autorizadas |
| AC-16 | La configuración del plan se administra desde la sección única `#configuracion` del detalle, sin navegación por anclas ni un control para compartir el link: una pestaña para los datos básicos, otra para el presupuesto y otra para los roles, cada una con su botón de guardar. Pasar a otra pestaña, o cerrar la configuración, con cambios sin guardar pregunta si descartarlos o seguir editando. El dueño ve los permisos; los editores no, y el wizard de `/explore` usa los mismos selectores y defaults. `/plans/{id}/settings` abre el detalle en la pestaña de permisos |
| AC-17 | Un toque en Eliminar del plan o Banear no envía nada: abre una pregunta con el nombre de la persona y la consecuencia, con el foco en Cancelar. Escape y Cancelar vuelven a Participantes sin cambios. En pantallas táctiles las acciones sobre una persona miden 44px de alto |
| AC-18 | Una invitación que falla vuelve con Participantes abierto, el motivo debajo del correo y el correo, el rol y el canal como estaban |
| AC-19 | "Invitaciones pendientes" lista nombre y rol de cada persona invitada que no respondió, sin su correo. Cancela quien edita el plan o quien mandó la invitación; una invitación cancelada ya no se puede aceptar |
| AC-20 | Eliminar un plan (en el detalle y en Mis planes) y salir de un plan preguntan antes, con el mismo diálogo de AC-17. La pregunta nombra el plan; al eliminar dice cuántas personas pierden el acceso, y al salir, cómo se vuelve |
| AC-21 | Crear el plan, guardar los datos básicos o los permisos, cambiar un rol, responder una solicitud y cancelar una invitación confirman el resultado con un toast |
| AC-22 | La diferencia entre Eliminar del plan y Banear está escrita arriba de la lista de participantes, sin depender del mouse |
| AC-23 | Mis planes muestra los próximos por fecha y hora, después los que no tienen fecha y al final los pasados, plegados, con su cantidad y del más reciente al más viejo. Un plan de varios días es pasado cuando termina su último día. Si solo hay pasados, avisa que no hay próximos; si no hay pasados, el grupo no aparece |
| AC-24 | Cuando hay invitaciones pendientes, Mis planes las muestra antes que la lista, en el mismo orden en pantalla, con teclado y con lector de pantalla |
| AC-25 | Mis planes lleva a Mi calendario y a Sorprendeme desde el encabezado, también a 320px de ancho. La tarjeta de un plan ajeno nombra a quien lo organiza, nunca con su correo |
| AC-26 | Un plan armado con Sorprendeme sigue siendo un plan sorpresa aunque se cambien sus notas, sus importes o sus paradas: quien lo edita conserva el lápiz del nombre, "Otra sugerencia" y la cantidad de personas. Escribir una nota no convierte un plan común en sorpresa |
| AC-27 | "Otra sugerencia" cambia las paradas del mismo plan por otras de su estilo que entren en el presupuesto de ahora, sin repetir ninguna de las que estaban y hasta tres. Todo lo demás queda igual: nombre, fecha, traslado, presupuesto, visibilidad y participantes. Si hay menos lugares distintos quedan menos paradas; si no hay ninguno, no cambia nada. La página dice qué pasó y el foco queda en el recorrido o, si no cambió, en el aviso junto al botón |
| AC-28 | "Otra sugerencia" pregunta antes solo si hay más de tres paradas (alguna se agregó) o si alguna tiene una nota, un horario fijado, una duración o un traslado cargado a mano. Si se cargó después de abrir la página, el servidor no cambia nada y lo avisa. Pedirla varias veces a la vez no mezcla paradas |
| AC-29 | "Otra sugerencia" es solo de quien puede editar el plan, y solo de un plan sorpresa; para el resto responde como si el plan no existiera, y a quien fue baneado, como el resto del plan |
| AC-30 | Sorprendeme no acepta una fecha anterior a hoy, y "hoy" es el de Buenos Aires |
| AC-31 | Un código que no suma a nadie (no existe, es de un plan que ya pasó o la persona está baneada) queda escrito en "Código del plan", con el foco, y el motivo se lee al lado del campo. Lo que se escribió se muestra siempre como texto. Desde la vista de un plan, donde nadie escribe el código, el motivo sigue arriba de Mis planes o en la página del baneo |

## Escenarios de Test

### Tests Unitarios (`presentation/plan/PlanControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-01 | `listPlans()` retorna vista con los planes del usuario | AC-01, AC-10 |
| U-02 | `newPlan()` retorna vista con Plan vacio | AC-02 |
| U-03 | `createPlan()` con datos validos redirige a /plans/{id} | AC-06 |
| U-04 | `createPlan()` con nombre en blanco vuelve a /explore con el borrador y el motivo, sin tocar el servicio | AC-03 |
| U-17 | `updatePlan()` con errores muestra el detalle con el form rechazado y sus errores | AC-12 |
| U-05 | `planDetail()` con id valido retorna vista con el plan | AC-07 |
| U-06 | `planDetail()` con id invalido retorna vista sin plan | AC-07 |
| U-07 | `deletePlan()` elimina y redirige a /plans | AC-08, AC-09 |

### Tests Unitarios (`presentation/plan/PlanAgendaTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-21 | Los próximos van por fecha y hora, propios y ajenos juntos; los pasados, al revés | AC-23 |
| U-22 | Un plan de varios días sigue entre los próximos hasta su último día; uno sin fecha tiene su grupo | AC-23 |
| U-23 | Solo la tarjeta de un plan ajeno nombra a quien organiza, sin mostrar el correo | AC-25 |

### Tests Unitarios (plan sorpresa)

| # | Test | AC que cubre |
|---|------|-------------|
| U-24 | `SurpriseStyleTest`: el formato viejo de las notas se reconoce entero; cualquier otra nota es de una persona. Un estilo desconocido vale mixto | AC-26 |
| U-25 | `SurpriseStopsTest`: las paradas son del estilo, varían de categoría, son hasta tres y nunca pasan el presupuesto; sin presupuesto no hay tope | AC-27 |
| U-26 | `PlanPlaceEditsTest`: qué cuenta como cargado a mano en una parada | AC-28 |
| U-27 | `PlanTest`: un plan viejo conserva su estilo al cambiar las notas y lo pasa a su campo al guardarse | AC-26 |
| U-28 | `SurprisePlanControllerTest`: el plan nace con su estilo y sin notas; cerca de medianoche "hoy" es el de Buenos Aires | AC-26, AC-30 |

### Tests Unitarios (`infrastructure/plan/PlanServiceImplTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-08 | `createPlan()` siempre genera un shortCode de 8 caracteres, incluso si el plan viene con uno | AC-05 |
| U-09 | `createPlan()` guarda el plan en el repositorio | AC-11 |
| U-10 | `getPlansByUserEmail()` retorna solo planes del usuario | AC-10 |
| U-11 | `getPlanById()` con id existente retorna el plan | AC-07 |
| U-12 | `getPlanById()` con id inexistente retorna empty | AC-07 |
| U-13 | `updatePlan()` actualiza el plan | AC-12 |
| U-14 | `deletePlan()` elimina el plan | AC-13 |
| U-15 | `changeParticipantRole()` del dueño promueve y degrada a un participante | AC-14 |
| U-16 | `changeParticipantRole()` de un editor o tercero lanza `PlanNotFoundException` y no muta el rol | AC-14 |
| U-18 | `cancelInvitation()`: cancela quien edita el plan y el participante que la mandó; otro participante o quien ya no participa recibe `PlanNotFoundException` y la invitación sigue | AC-19 |
| U-19 | `getSentInvitations()` devuelve nombre y rol, y marca quién puede cancelar; sin permiso para invitar lanza `PlanNotFoundException` | AC-19 |
| U-20 | Las acciones del detalle dejan su aviso en `successToast` | AC-21 |
| U-29 | `joinPlan()` con el código escrito a mano lo devuelve al campo con cada motivo, sin nada en la URL | AC-31 |

### Tests de Integracion (`integration/PlanControllerIntegrationTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-01 | `GET /plans` retorna 200 y lista de planes | AC-01 |
| I-02 | `GET /plans/new` retorna 200 y formulario | AC-02 |
| I-03 | `POST /plans` con datos validos redirige a /plans/{id} | AC-06 |
| I-04 | `POST /plans` con nombre en blanco o con una nota de mas de 255 caracteres no crea el plan y devuelve el borrador entero a /explore; con una nota de 255 la guarda completa | AC-03 |
| I-05 | `GET /plans/{id}` con id valido retorna 200 | AC-07 |
| I-06 | `GET /plans/{id}` con id inexistente retorna 200 sin plan | AC-07 |
| I-07 | `DELETE /plans/{id}` redirige a /plans | AC-08, AC-09 |
| I-12 | El dueño ve el formulario de rol y su POST persiste el cambio | AC-14 |
| I-13 | Un editor ve la insignia de rol pero no el formulario; su POST redirige al plan inexistente y el rol no cambia | AC-14 |
| I-14 | El detalle muestra nombre y rol de los participantes sin el correo como texto visible | AC-15 |
| I-15 | El detalle del dueño renderiza `#configuracion` con datos, permisos y bans, sin navegación por anclas ni `#plan-share-link`; el editor no ve los selectores de permisos. Sin solicitudes no hay aviso ni card. `/plans/{id}/settings` redirige al detalle | AC-16 |
| I-16 | `POST /plans/{id}` con nombre en blanco reabre la configuración con el resto de los cambios y no modifica el plan; en un plan ajeno responde como si no existiera | AC-03, AC-12 |
| I-17 | Una invitación rechazada deja el correo, el rol y el motivo en el formulario | AC-18 |
| I-18 | La invitación enviada se lista por nombre; cancelarla exige CSRF y permiso, y después ya no se acepta | AC-19 |
| I-19 | El detalle y Mis planes arman la pregunta con el nombre del plan y las personas que quedan afuera | AC-20 |
| I-31 | Un código con comillas y etiquetas vuelve escapado al campo, asociado a su motivo; en la visita siguiente ya no está | AC-31 |

### Tests de Integracion (`integration/PlanCreateFromPageTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-29 | `POST /api/plans` crea con los mismos datos que el formulario y confirma con el toast; un dato inválido, una fecha pasada o un lugar que ya no está dicen el campo y no crean nada | AC-03, AC-11, AC-21 |
| I-30 | El mismo `draftId` devuelve el mismo plan, solo a quien lo creó; sin sesión no se crea | AC-11 |

### Tests de Integracion (`integration/MyPlansIntegrationTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-20 | Los grupos salen en orden, los pasados plegados y con su cantidad; también con solo pasados, solo próximos y ningún plan | AC-23 |
| I-21 | Las invitaciones pendientes van antes que la lista y el ancla `#pending-invitations-heading` es una sola | AC-24 |
| I-22 | El encabezado lleva al calendario y a Sorprendeme; el plan ajeno dice quién organiza y no ofrece eliminar | AC-25 |
| I-23 | La cantidad de consultas de `/plans` y `/plans/calendar` no crece con la cantidad de planes | AC-01 |

### Tests de Integracion (`integration/SurprisePlanIntegrationTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-24 | Un plan con el formato viejo sigue siendo sorpresa y ese texto no sale en el detalle, la vista pública, Mis planes ni la API; editar notas e importes no le saca nada; una nota parecida no convierte un plan común | AC-26 |
| I-25 | "Otra sugerencia" cambia las paradas sin crear otro plan ni tocar el resto; con un solo lugar distinto, con ninguno, con presupuesto cero, sin presupuesto, sin paradas y con fecha pasada | AC-27 |
| I-26 | Con una nota cargada, o con paradas agregadas, no cambia nada hasta que se acepta perderlas | AC-28 |
| I-27 | Participante, persona baneada, tercero, sin sesión, sin CSRF y plan común quedan afuera; el editor puede | AC-29 |
| I-28 | La copia de un plan sorpresa, viejo o nuevo, también lo es | AC-26 |

### Tests de Integracion (`infrastructure/PlanRepositoryTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-08 | `save()` persiste el plan con shortCode generado | AC-05 |
| I-09 | `findByUserId()` retorna solo planes del usuario | AC-10 |
| I-10 | `findByShortCode()` retorna el plan correcto | AC-05 |
| I-11 | `deleteById()` elimina el plan | AC-13 |

### E2E (minimos)

| # | Test | Flujo | AC que cubre |
|---|------|-------|-------------|
| E-01 | `PlansViewE2E` | Crear plan, ver en lista, ver detalle, eliminar | AC-02, AC-06, AC-07, AC-08 |
| E-05 | `PlansViewE2E` | Los pasados están plegados y se abren con Enter. A 320px la invitación está antes que la lista, se acepta, y el link al calendario funciona | AC-23, AC-24, AC-25 |
| E-02 | `PlanParticipantsE2E` | El dueño cambia el rol; el editor no ve el control ni el correo y el rol se mantiene. Una invitación fallida conserva lo escrito, una pendiente se cancela y salir de un plan pregunta antes | AC-14, AC-15, AC-18, AC-19, AC-20 |
| E-03 | `PlanDetailConfigurationE2E` | El dueño cambia datos y permisos desde `#configuracion` sin salir del detalle; un nombre en blanco no cierra el diálogo ni pierde los otros cambios; cambiar de pestaña o cerrar con cambios sin guardar pregunta antes | AC-03, AC-12, AC-16 |
| E-06 | `SurprisePlanE2E` | Con el teclado, "Otra sugerencia" cambia las paradas y deja el foco en el recorrido; con una nota cargada pregunta y se puede cancelar; sin otros lugares lo dice junto al botón; tres pedidos a la vez dejan un solo recorrido | AC-27, AC-28 |
| E-04 | `PlanBanE2E` | Banear y eliminar preguntan antes, con mouse y desde un teléfono; Escape y Cancelar no cambian nada | AC-17 |

## Referencia de Implementacion

> Los pasos a continuación son guía de implementación, no reemplazan los acceptance criteria de arriba.

### 1. Create Plan entity

File: `src/main/java/com/valhalla/domain/plan/Plan.java`

```java
package com.valhalla.domain.plan;

import com.valhalla.domain.plan.PlanPlace;
import com.valhalla.domain.user.User;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "plans")
public class Plan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Plan name is required")
    @Column(nullable = false)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "visit_date")
    private LocalDate visitDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Visibility visibility = Visibility.PRIVATE;

    @Column(name = "short_code", unique = true)
    private String shortCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PlanPlace> planPlaces = new ArrayList<>();

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    public enum Visibility {
        PUBLIC, PRIVATE
    }

    // Getters and setters
}
```

### 2. Create PlanRepository

File: `src/main/java/com/valhalla/domain/plan/PlanRepository.java`

```java
package com.valhalla.domain.plan;

import java.util.List;
import java.util.Optional;

public interface PlanRepository {
    Plan save(Plan plan);
    Optional<Plan> findById(Long id);
    Optional<Plan> findByShortCode(String shortCode);
    List<Plan> findByUserId(Long userId);
    void deleteById(Long id);
}
```

### 3. Create PlanService

File: `src/main/java/com/valhalla/domain/plan/PlanService.java`

```java
package com.valhalla.domain.plan;

import java.util.List;
import java.util.Optional;

public interface PlanService {
    Plan createPlan(Plan plan);
    Optional<Plan> getPlanById(Long id);
    Optional<Plan> getPlanByShortCode(String shortCode);
    List<Plan> getPlansByUserEmail(String email);
    Plan updatePlan(Plan plan);
    void deletePlan(Long id);
}
```

`generateShortCode()` **no** existe con ese nombre ni es parte de la interface: el método real es
`private String generateUniqueShortCode()` en `PlanServiceImpl`, con retry y `toUpperCase(Locale.ROOT)`.
La interface expone únicamente `createPlan(Plan, String ownerEmail)`.

File: `src/main/java/com/valhalla/infrastructure/plan/PlanServiceImpl.java`

```java
package com.valhalla.domain.plan;

import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class PlanServiceImpl implements PlanService {

    private final PlanRepository planRepository;
    private final UserRepository userRepository;

    @Autowired
    public PlanServiceImpl(PlanRepository planRepository, UserRepository userRepository) {
        this.planRepository = planRepository;
        this.userRepository = userRepository;
    }

    @Override
    public Plan createPlan(Plan plan, String ownerEmail) {
        User owner = userRepository.findByEmail(ownerEmail)
            .orElseThrow(UserNotFoundException::new);
        plan.setAdministrator(owner);
        // Always generated: the share code is the backend's, the form never asks for it.
        plan.setShortCode(generateUniqueShortCode());
        return planRepository.save(plan);
    }

    @Override
    public Optional<Plan> getPlanById(Long id) {
        return planRepository.findById(id);
    }

    @Override
    public Optional<Plan> getPlanByShortCode(String shortCode) {
        return planRepository.findByShortCode(shortCode);
    }

    @Override
    public List<Plan> getPlansByUserEmail(String email) {
        return userRepository.findByEmail(email)
            .map(user -> planRepository.findByUserId(user.getId()))
            .orElse(List.of());
    }

    @Override
    public Plan updatePlan(Plan plan) {
        return planRepository.save(plan);
    }

    @Override
    public void deletePlan(Long id) {
        planRepository.deleteById(id);
    }

    /** La unique constraint de shortCode es la guarda real; el loop solo acorta la ventana. */
    private String generateUniqueShortCode() {
      for (int attempt = 0; attempt < SHORT_CODE_MAX_ATTEMPTS; attempt++) {
        String candidate = UUID.randomUUID().toString()
          .substring(0, SHORT_CODE_LENGTH)
          .toUpperCase(Locale.ROOT);
        if (!planRepository.existsByShortCode(candidate)) {
          return candidate;
        }
      }
      throw new IllegalStateException("Could not generate a unique plan short code");
    }
}
```

### 4. Create JPA Repository

File: `src/main/java/com/valhalla/infrastructure/plan/JpaPlanRepository.java`

```java
package com.valhalla.infrastructure.plan;

import com.valhalla.domain.plan.Plan;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaPlanRepository extends JpaRepository<Plan, Long> {
    List<Plan> findByUserId(Long userId);
    Plan findByShortCode(String shortCode);
}
```

### 5. Create PlanRepositoryImpl

File: `src/main/java/com/valhalla/infrastructure/plan/PlanRepositoryImpl.java`

```java
package com.valhalla.infrastructure.plan;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

@Repository
public class PlanRepositoryImpl implements PlanRepository {

    private final JpaPlanRepository jpaPlanRepository;

    @Autowired
    public PlanRepositoryImpl(JpaPlanRepository jpaPlanRepository) {
        this.jpaPlanRepository = jpaPlanRepository;
    }

    @Override
    public Plan save(Plan plan) {
        return jpaPlanRepository.save(plan);
    }

    @Override
    public Optional<Plan> findById(Long id) {
        return jpaPlanRepository.findById(id);
    }

    @Override
    public Optional<Plan> findByShortCode(String shortCode) {
        return Optional.ofNullable(jpaPlanRepository.findByShortCode(shortCode));
    }

    @Override
    public List<Plan> findByUserId(Long userId) {
        return jpaPlanRepository.findByUserId(userId);
    }

    @Override
    public void deleteById(Long id) {
        jpaPlanRepository.deleteById(id);
    }
}
```

### 6. Create PlanController

File: `src/main/java/com/valhalla/presentation/plan/PlanController.java`

```java
package com.valhalla.presentation.plan;

import com.valhalla.domain.plan.Plan;
import com.valhalla.domain.plan.PlanService;
import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

@Controller
@RequestMapping("/plans")
public class PlanController {

    private final PlanService planService;
    private final UserRepository userRepository;

    @Autowired
    public PlanController(PlanService planService, UserRepository userRepository) {
        this.planService = planService;
        this.userRepository = userRepository;
    }

    @GetMapping
    public ModelAndView listPlans(@AuthenticationPrincipal UserDetails userDetails) {
        Map<String, Object> model = new ModelMap();
        model.put("plans", planService.getPlansByUserEmail(userDetails.getUsername()));
        return new ModelAndView("pages/plans/list", model);
    }

    @GetMapping("/new")
    public ModelAndView newPlan() {
        Map<String, Object> model = new ModelMap();
        model.put("plan", new Plan());
        return new ModelAndView("pages/plans/new", model);
    }

    @PostMapping
    public ModelAndView createPlan(
        @Valid @ModelAttribute Plan plan,
        BindingResult bindingResult,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (bindingResult.hasErrors()) {
            return new ModelAndView("pages/plans/new");
        }
        User user = userRepository.findByEmail(userDetails.getUsername()).orElseThrow();
        plan.setUser(user);
        Plan created = planService.createPlan(plan);
        return new ModelAndView("redirect:/plans/" + created.getId());
    }

    @GetMapping("/{id}")
    public ModelAndView planDetail(@PathVariable Long id) {
        Map<String, Object> model = new ModelMap();
        planService.getPlanById(id).ifPresent(plan -> model.put("plan", plan));
        return new ModelAndView("pages/plans/detail", model);
    }

    @PutMapping("/{id}")
    public ModelAndView updatePlan(
        @PathVariable Long id,
        @ModelAttribute Plan plan
    ) {
        plan.setId(id);
        planService.updatePlan(plan);
        return new ModelAndView("redirect:/plans/" + id);
    }

    @DeleteMapping("/{id}")
    public ModelAndView deletePlan(@PathVariable Long id) {
        planService.deletePlan(id);
        return new ModelAndView("redirect:/plans");
    }
}
```

### 7. Create templates

#### 7.1 Plan list

File: `src/main/webapp/WEB-INF/templates/pages/plans/list.html`

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <title>My Plans</title>
    <script src="https://cdn.tailwindcss.com"></script>
</head>
<body class="bg-gray-100 min-h-screen">
    <div th:replace="~{fragments/header :: header}"></div>

    <main class="container mx-auto px-4 py-8">
        <div class="flex justify-between items-center mb-8">
            <h1 class="text-3xl font-bold">My Plans</h1>
            <a th:href="@{/plans/new}" class="bg-blue-500 hover:bg-blue-600 text-white px-4 py-2 rounded">
                Create Plan
            </a>
        </div>

        <div th:if="${plans}" class="grid gap-4">
            <div th:each="plan : ${plans}" class="bg-white p-6 rounded-lg shadow">
                <div class="flex justify-between items-start">
                    <div>
                        <h3 class="text-xl font-bold" th:text="${plan.name}"></h3>
                        <p class="text-gray-600 mt-1" th:text="${plan.description}"></p>
                        <span class="inline-block mt-2 px-2 py-0.5 text-xs text-white rounded"
                              th:classappend="${plan.visibility.name() == 'PUBLIC'} ? 'bg-green-500' : 'bg-gray-500'"
                              th:text="${plan.visibility}"></span>
                    </div>
                    <div class="flex gap-2">
                        <a th:href="@{/plans/{id}(id=${plan.id})}"
                           class="bg-blue-500 hover:bg-blue-600 text-white px-3 py-1 rounded text-sm">
                            View
                        </a>
                        <form th:action="@{/plans/{id}(id=${plan.id})}" method="post" class="inline">
                            <input type="hidden" name="_method" value="delete">
                            <input type="hidden" th:name="${_csrf.parameterName}" th:value="${_csrf.token}">
                            <button type="submit" class="bg-red-500 hover:bg-red-600 text-white px-3 py-1 rounded text-sm">
                                Delete
                            </button>
                        </form>
                    </div>
                </div>
            </div>
        </div>

        <div th:unless="${plans}" class="text-center py-16 text-gray-500">
            <p class="text-lg mb-4">You don't have any plans yet.</p>
            <a th:href="@{/plans/new}" class="bg-blue-500 hover:bg-blue-600 text-white px-6 py-3 rounded inline-block">
                Create your first plan
            </a>
        </div>
    </main>
</body>
</html>
```

#### 7.2 New plan form

File: `src/main/webapp/WEB-INF/templates/pages/plans/new.html`

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <title>Create Plan</title>
    <script src="https://cdn.tailwindcss.com"></script>
</head>
<body class="bg-gray-100 min-h-screen">
    <div th:replace="~{fragments/header :: header}"></div>

    <main class="container mx-auto px-4 py-8 max-w-2xl">
        <h1 class="text-3xl font-bold mb-8">Create New Plan</h1>

        <form th:action="@{/plans}" th:object="${plan}" method="post" class="bg-white p-6 rounded-lg shadow">
            <input type="hidden" th:name="${_csrf.parameterName}" th:value="${_csrf.token}">

            <div class="mb-4">
                <label for="name" class="block text-gray-700 font-medium mb-2">Plan Name</label>
                <input type="text" id="name" th:field="*{name}"
                       class="w-full px-3 py-2 border border-gray-300 rounded focus:outline-none focus:border-blue-500"
                       required placeholder="e.g., Palermo Tour">
                <p th:if="${#fields.hasErrors('name')}" th:errors="*{name}" class="text-red-500 text-sm mt-1"></p>
            </div>

            <div class="mb-4">
                <label for="description" class="block text-gray-700 font-medium mb-2">Description</label>
                <textarea id="description" th:field="*{description}" rows="3"
                          class="w-full px-3 py-2 border border-gray-300 rounded focus:outline-none focus:border-blue-500"
                          placeholder="Describe your plan..."></textarea>
            </div>

            <div class="mb-4">
                <label for="visitDate" class="block text-gray-700 font-medium mb-2">Visit Date</label>
                <input type="date" id="visitDate" th:field="*{visitDate}"
                       class="w-full px-3 py-2 border border-gray-300 rounded focus:outline-none focus:border-blue-500">
            </div>

            <div class="mb-6">
                <label for="visibility" class="block text-gray-700 font-medium mb-2">Visibility</label>
                <select id="visibility" th:field="*{visibility}"
                        class="w-full px-3 py-2 border border-gray-300 rounded focus:outline-none focus:border-blue-500">
                    <option value="PRIVATE">Private (only me)</option>
                    <option value="PUBLIC">Public (shareable)</option>
                </select>
            </div>

            <div class="flex gap-4 justify-end">
                <a th:href="@{/plans}" class="bg-gray-500 hover:bg-gray-600 text-white px-4 py-2 rounded">
                    Cancel
                </a>
                <button type="submit" class="bg-blue-500 hover:bg-blue-600 text-white px-4 py-2 rounded">
                    Create Plan
                </button>
            </div>
        </form>
    </main>
</body>
</html>
```

#### 7.3 Plan detail

File: `src/main/webapp/WEB-INF/templates/pages/plans/detail.html`

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <title th:text="${plan?.name}">Plan Detail</title>
    <script src="https://cdn.tailwindcss.com"></script>
</head>
<body class="bg-gray-100 min-h-screen">
    <div th:replace="~{fragments/header :: header}"></div>

    <main class="container mx-auto px-4 py-8" th:if="${plan}">
        <div class="flex justify-between items-start mb-8">
            <div>
                <h1 class="text-3xl font-bold" th:text="${plan.name}"></h1>
                <span class="inline-block mt-2 px-2 py-0.5 text-xs text-white rounded"
                      th:classappend="${plan.visibility.name() == 'PUBLIC'} ? 'bg-green-500' : 'bg-gray-500'"
                      th:text="${plan.visibility}"></span>
            </div>
            <div class="flex gap-2">
                <a th:href="@{/places}" class="bg-blue-500 hover:bg-blue-600 text-white px-4 py-2 rounded">
                    Add Places
                </a>
                <button class="bg-purple-500 hover:bg-purple-600 text-white px-4 py-2 rounded">
                    Share
                </button>
            </div>
        </div>

        <p class="text-gray-600 mb-4" th:text="${plan.description}"></p>
        <p class="text-gray-700 mb-8" th:if="${plan.visitDate}">
            <strong>Date:</strong> <span th:text="${plan.visitDate}"></span>
        </p>

        <div class="bg-white p-6 rounded-lg shadow">
            <h2 class="text-xl font-bold mb-4">Itinerary</h2>
            <p class="text-gray-500">No places added yet.</p>
        </div>
    </main>
</body>
</html>
```

## Archivos a crear

| File | Action |
|------|--------|
| `domain/plan/Plan.java` | Create (with @NotBlank validation) |
| `domain/plan/PlanRepository.java` | Create |
| `domain/plan/PlanService.java` | Create |
| `infrastructure/plan/PlanServiceImpl.java` | Create |
| `infrastructure/plan/JpaPlanRepository.java` | Create |
| `infrastructure/plan/PlanRepositoryImpl.java` | Create |
| `presentation/plan/PlanController.java` | Create (with @Valid + BindingResult) |
| `templates/pages/plans/list.html` | Create (with CSRF token in delete form) |
| `templates/pages/plans/new.html` | Create (with CSRF token + validation errors) |
| `templates/pages/plans/detail.html` | Create |

## Presupuesto estimado del plan

- El detalle y la vista publica muestran un rango de gasto estimado en ARS por persona para todo el recorrido y una aclaracion opcional (hasta 500 caracteres) sobre lo que incluye. Los importes se escriben igual en las dos, con $ y sin centavos ("$10.000 a $25.000 por persona"). El detalle dice "Tu presupuesto" a quien creo el plan y "Presupuesto del plan" al resto; la vista publica sigue 13-PVP AC-19.
- El formulario de presupuesto se encuentra dentro del dialogo Editar/Configuracion del plan, junto a los datos basicos. Los errores vuelven a abrir el dialogo en el presupuesto.
- Solo owner y Editor pueden guardar o quitar la estimacion. La autorizacion se verifica en el servidor y el POST exige CSRF.
- Los importes son opcionales en conjunto, no negativos, con hasta dos decimales y un maximo de 9.999.999.999,99; el limite superior debe ser mayor o igual al inferior.
- Importes iguales se muestran como monto unico. Cero es una estimacion gratuita; dos importes vacios significan "Sin estimar" en el detalle y permiten conservar una aclaracion.
- Un error conserva el formulario y no modifica el presupuesto guardado. Los demas formularios del plan no sobrescriben el presupuesto.
- La cantidad de personas la carga Sorprendeme: el formulario de presupuesto no la pide y guardarlo la conserva.
- Al clonar un plan accesible se copia su presupuesto, con la cantidad de personas. Los snapshots previos de Guardados no incluyen presupuesto.
- Persistencia: columnas nullable `budget_min`, `budget_max` (decimal 12,2) y `budget_notes` (varchar 500) en `plans`. El `hbm2ddl.auto=update` existente las incorpora al iniciar sin resetear datos; planes previos quedan sin estimar.
- El estilo de un plan sorpresa se guarda en `surprise_style` (varchar 20, nullable) y es lo que lo hace sorpresa. Los planes anteriores a esa columna lo tienen escrito en `budget_notes` con un formato exacto, que solo conoce `SurpriseStyle`: se leen como planes sorpresa sin notas y pasan a la columna la proxima vez que se guardan.

### Escenarios de test del presupuesto

`PlanBudgetIntegrationTest`: I-PRE-01 owner y editor guardan rango, persistencia tras flush/clear, detalle y vista publica renderizan, clon conserva importes y aclaracion; I-PRE-02 entradas invalidas no guardan; S-PRE-01 participante no puede escribir y POST sin CSRF se rechaza; I-PRE-03 cero es gratuito, importes vacios quitan estimacion; I-PRE-04 la vista publica muestra el presupuesto solo cuando dice algo.

`PlanDetailConfigurationE2E`: E-PRE-01 abre Editar desde la ficha, guarda un rango con aclaracion, verifica persistencia al recargar, rechaza un rango invertido conservando datos y reabriendo el dialogo, y permite corregirlo a un monto fijo.

`PlanBudgetTest`: U-PRE-01 a U-PRE-08 cubren ausencia de estimacion, monto fijo sin dependencia de escala decimal, gratuidad, limites inclusivos de importes y notas, importes incompletos o invalidos en ambos extremos, rango invertido, notas demasiado largas y columnas nullable hidratadas parcialmente por JPA. Se ejecutan en el gate completo de backend con los umbrales de cobertura existentes.
