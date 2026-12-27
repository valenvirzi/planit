# [PABM] ABM de Planes en Admin

> Trello: <https://trello.com/c/sFuLF6ru>
> **Note:** This is an SDD proposal. Implementation may change based on team decisions.

## Objetivo

Un admin puede gestionar todos los planes de la plataforma desde `/admin/plans`: listarlos,
crear nuevos (a nombre de la app como usuario promocional), editar cualquier característica
(datos, participantes, roles, lugares, settings), activar/desactivar y eliminar.

La desactivación oculta el plan de listados y feeds (`/plans` del usuario, `/for-you`,
`/explore`) pero conserva el acceso para los participantes existentes: el detalle sigue
funcionando para quienes ya están dentro, que reciben un aviso. Para el resto, el link dice que el
plan no está disponible por ahora.

Los planes creados desde admin pertenecen a un usuario sistema **PlanIt**
(`app@planit.com`), no al admin logueado. Son planes que la plataforma promociona.

## Pre-requisitos

- [PLN] completed (Plan entity, PlanService, PlanController funcionando)
- [PLC] completed (Place entity y ABM admin de places como patrón de referencia)
- `SecurityConfig` protege `/admin/**` con `hasRole("ADMIN")` — no cambia.
- `PlaceAdminController` y `UserController` existen como patrón de ABM admin.
- No existe usuario sistema "app" — se crea en esta card.

## Criterios de Aceptacion

| # | Criterio |
|---|----------|
| AC-01 | `GET /admin/plans` muestra todos los planes con nombre, dueño (nombre completo), visibilidad, estado (activo/inactivo), cantidad de participantes (el dueño cuenta, igual que en la vista pública) y acciones. Busca por nombre del plan y por nombre, apellido o correo del dueño, sin distinguir acentos ni mayúsculas; filtra por visibilidad y estado; dice cuántos hay y muestra 25 por página. Editar, eliminar y cambiar el estado vuelven a la misma página de resultados, también si se pasó por el detalle |
| AC-02 | `GET /admin/plans/new` muestra el alta en tres pasos (datos básicos, paradas, privacidad y permisos), los mismos que el alta del usuario, con nota indicando que el plan es de PlanIt (app@planit.com). Al cambiar de paso (Siguiente, Atrás o volver al paso 2) el foco pasa a la línea que nombra el paso nuevo, visible y corrida de la barra sticky, y el siguiente Tab entra por el primer control del paso; la carga inicial no mueve foco ni scroll, y un avance bloqueado tampoco mueve el foco |
| AC-03 | `POST /admin/plans` crea un plan con `administrator` = usuario sistema `app@planit.com` (nombre: PlanIt, rol: ADMIN); si el usuario no existe se crea automáticamente. Lugares, horario y settings pasan por el mismo camino que el alta del usuario (`PlanController.toPlan`, `PlanScheduler`) |
| AC-04 | `GET /admin/plans/{id}/edit` muestra el formulario con los datos actuales del plan |
| AC-05 | `POST /admin/plans/{id}` actualiza nombre, descripción, fecha, hora de inicio, modo de transporte, visibilidad y estado activo de cualquier plan, y vuelve al edit (`/admin/plans/{id}/edit`). Otra fecha corre también las paradas fijadas y el aviso lo dice (`24-SCH`, AC-13) |
| AC-06 | `POST /admin/plans/{id}/toggle-active` alterna el campo `active` del plan y redirige al listado, con la misma búsqueda, filtros y página, y un mensaje. Desactivar pide confirmación, con el foco en un motivo opcional de hasta 255 caracteres (los saltos de línea quedan como espacios); uno más largo se rechaza sin cambiar nada. El edit pide el mismo motivo al destildar "Activo". Pedir el estado que el plan ya tiene no cambia nada ni avisa de nuevo, tampoco si dos admins lo hacen a la vez |
| AC-07 | `POST /admin/plans/{id}/delete` elimina el plan y sus dependencias (participantes, invitaciones, lugares) |
| AC-08 | `GET /admin/plans/{id}` muestra el detalle completo de solo lectura: datos básicos, participantes con roles ("Dueño", "Editor", "Participante"), lugares del plan y settings, con los rótulos de permisos del resto de la app ("Quién puede invitar por email"). Cada parada menos la última dice cómo se llega a la siguiente ("Según el plan (A pie)" si no tiene modo propio) y en cuántos minutos, con "(estimado)" si los calculó el planificador. La edición vive en `GET /admin/plans/{id}/edit` |
| AC-09 | Desde el edit el admin puede cambiar el rol de un participante (guest ↔ editor) |
| AC-10 | Desde el edit el admin puede eliminar un participante del plan. Antes pide confirmación con su nombre y su correo y dice qué pierde; "Cancelar" tiene el foco, y al cancelar vuelve al botón |
| AC-11 | Desde el edit el admin puede editar los settings del plan (handleRequests, inviteInternal, inviteByEmail, autoSchedule) |
| AC-12 | Un plan con `active=false`, o de una cuenta desactivada (01-LOG, AC-18), no aparece en ningún listado público: `/for-you`, `/explore`, la ficha de un lugar ni el sitemap. Al reactivar el plan o la cuenta, vuelve |
| AC-13 | Un plan con `active=false` sigue siendo accesible por `/plans/{id}` para sus participantes. Su dueño lo puede editar, y sigue desactivado hasta que el admin lo active |
| AC-14 | Un plan con `active=false` NO es accesible para quien no es participante, dueño ni admin de la plataforma, con sesión o sin ella. El detalle y la vista pública responden 404 con "Este plan no está disponible por ahora", sin nombre, dueño ni motivo. El itinerario por la API, la imagen del link y las acciones responden lo mismo que un plan inexistente (unirse por link o por código, pedir acceso, clonar, calificar, guardar, aceptar una invitación). El login no lo nombra. La imagen del link es la misma para todos, así que tampoco sale para quien participa. Una invitación pendiente no se muestra hasta que el plan vuelva; un plan que ya estaba guardado queda como "Eliminado", con su copia (20-MARK) |
| AC-15 | `/admin/plans` y todas sus sub-rutas requieren `ROLE_ADMIN`. Sin sesión se redirige a `/admin/login`; un USER común es redirigido a su landing (`/for-you`), igual que el resto de `/admin/**` — no recibe 403 ni llega al controller |
| AC-16 | El campo `active` tiene default `true` — los planes existentes no se ven afectados por la migración |
| AC-17 | El admin no puede crear un plan sin nombre (validación `@NotBlank`) |
| AC-18 | El usuario sistema `app@planit.com` tiene rol `ADMIN` y su contraseña no es un valor loginable (no tiene cuenta de acceso) |
| AC-19 | El edit y el alta tienen un picker de lugares sobre mapa (Leaflet) con los lugares guardados del catálogo dentro de la zona visible, excluyendo los que el plan ya tiene (si todos los que coinciden ya están, dice "Ya agregaste los lugares que coinciden."). Filtra por categoría (colores de `categoryColor`) y por nombre sin acentos. Click en marcador o fila abre la vista previa con dirección y horarios, y "Agregar al plan". En el edit agrega por `POST /admin/plans/{id}/places/add`; en el alta agrega al paso de paradas, con los mismos rótulos que el edit en cada campo y la nota limitada a 255 caracteres. En el edit, quitar una parada pide confirmación con el nombre del lugar y dice qué se borra con ella. La última parada no muestra el traslado a la siguiente (la única de un plan tampoco): lo guardado se conserva y vuelve a verse si deja de ser la última. Cada punto lleva el color de su categoría con borde blanco, como en el importador, para que se vea también en el mapa oscuro |
| AC-20 | El edit permite invitar participantes por correo con rol guest o editor (`POST /admin/plans/{id}/participants/invite`). La invitación actúa con la autoridad del dueño del plan: las reglas de `inviteParticipant` no cambian. El edit lista las invitaciones pendientes. Un rechazo conserva el correo y el rol elegidos, y el motivo va en el campo, con el foco |
| AC-21 | `dayEndTime` no aparece en el admin: ni en el alta, ni en el edit, ni en el detalle. El alta usa el default del planificador (23:00). El update no lo pisa: conserva el valor guardado |
| AC-22 | En "Populares", `/for-you` destaca a lo sumo un plan de PlanIt (`administrator.email = app@planit.com`): el mejor ubicado de los que cumplen los filtros pasa al primer lugar y el resto conserva su puesto. Por fecha, por nombre y en el sidebar de `/explore` (`GET /api/plans/public`) no se destaca ninguno. Las tarjetas de PlanIt del feed dicen "De PlanIt". Un plan sin administrador no rompe el orden |
| AC-23 | El edit guarda cada parte por separado (datos, rol, invitación, parada, configuración) y ningún envío de la página pierde lo que quedó sin guardar en las demás: vuelve escrito, con "Sin guardar" al lado de su botón y un aviso arriba que nombra cada parte y lleva a ella. Lo que se deshace deja de contar, y también el motivo de la desactivación mientras "Activo" está tildado: no viaja, pero sigue escrito por si se vuelve a destildar. Quitar una parada o a alguien conserva lo demás igual que guardar, y cancelar no cambia nada. Salir de la página con algo sin guardar pide confirmación, también si el servidor rechazó los datos; sin cambios no pregunta nada |
| AC-24 | Eliminar un plan pide confirmación con su nombre; "Cancelar" tiene el foco |
| AC-25 | Al desactivar un plan se avisa a su dueño, con el motivo si lo hay, y a quienes participan, sin el motivo (25-NOTIF, AC-25). Mientras está desactivado, "Mis planes", el detalle y la vista pública les dicen "Desactivado por PlanIt", y el dueño lee también el motivo en los dos primeros; ninguna de las tres ofrece compartirlo y el detalle tampoco invitar: el servidor también rechaza la invitación, y publicarlo no avisa a los seguidores. El motivo sale siempre como texto. Al reactivarlo todo eso se va, el motivo se borra y se avisa al dueño |

## Escenarios de Test

### Tests Unitarios (`presentation/plan/PlanAdminControllerTest.java`)

`PlanAdminController` con el servicio mockeado: vista, redirect, toast y lo que el controller le
entrega al servicio.

| # | Test | AC que cubre |
|---|------|-------------|
| U-C-01 | `listPlansPassesTheFiltersAndCountsTheOwnerAsParticipant`, `listPlansIgnoresUnknownFilters` | AC-01 |
| U-C-02 | `showNewPlanFormRendersAnEmptyCreateForm` | AC-02 |
| U-C-03 | `createPlanRedirectsToTheDetailAndSendsTheDefaultDayEnd` | AC-03, AC-21 |
| U-C-04 | `createPlanWithABlankNameRendersTheFormWithTheError` | AC-17 |
| U-C-05 | `showEditPlanFormPreloadsTheStoredPlan` | AC-04 |
| U-C-06 | `updatePlanRedirectsBackToTheEditAndKeepsTheDayEndDefault` | AC-05, AC-21 |
| U-C-07 | `updatePlanWithUncheckedActiveDeactivatesThePlan` | AC-05, AC-06 |
| U-C-08 | `deletePlanDeletesAndRedirectsToTheList` | AC-07 |
| U-C-09 | `toggleActiveReactivatesAndRedirectsToTheList` | AC-06 |
| U-C-10 | `toggleActiveDeactivatesAndRedirectsToTheList` | AC-06 |
| U-C-11 | `showPlanDetailRendersTheReadOnlyView` | AC-08 |
| U-C-12 | `movePlaceDownSwapsWithTheNextEntryAndSendsTheFullOrder` | AC-19 |
| U-C-13 | `movePlaceUpSwapsWithThePreviousEntry` | AC-19 |
| U-C-14 | `movePlaceUpOnTheFirstEntryDoesNotReorder` | AC-19 |
| U-C-15 | `addPlaceUsesTheOwnerAuthorityAndRedirectsToTheEdit` | AC-19, AC-20 |
| U-C-16 | `inviteParticipantRejectedByBusinessRulesRedirectsWithTheReason` | AC-20 |
| U-C-17 | `inviteParticipantWithTheEditorRoleGoesThroughTheService` | AC-20 |
| U-C-18 | `updatePlanWithABlankNameRerendersTheEditWithTheStoredPlan` | AC-05, AC-17 |
| U-C-30 | `toggleActiveRejectsAReasonThatDoesNotFit` | AC-06 |
| U-C-31 | `updatePlanSendsTheReasonAndRejectsOneThatDoesNotFit` | AC-06 |
| U-C-19 | `createPlanWithAGlobalErrorFallsBackToTheGenericMessage` | AC-17 |
| U-C-20 | `changeParticipantRoleGoesThroughTheServiceAndRedirectsToTheEdit` | AC-09 |
| U-C-21 | `removeParticipantGoesThroughTheServiceAndRedirectsToTheEdit` | AC-10 |
| U-C-22 | `updateSettingsSendsAllFourValuesAndRedirectsToTheEdit` | AC-11 |
| U-C-23 | `removePlaceUsesTheOwnerAuthorityAndRedirectsToTheEdit` | AC-19 |
| U-C-24 | `updatePlaceEntrySendsTheTypedChangesWithTheOwnerAuthority` | AC-19 |
| U-C-25 | `aPlaceOperationOnAPlanWithoutOwnerFailsAsNotFound` | AC-19 |
| U-C-26 | `movePlaceDownOnTheLastEntryDoesNotReorder` | AC-19 |
| U-C-27 | `movePlaceDownOnAnUnknownEntryDoesNotReorder` | AC-19 |
| U-C-28 | `updatePlaceEntryWithADurationOutOfRangeGoesBackToTheEditWithTheReason` | AC-19 |
| U-C-29 | `showPlanDetailGivesTheMinutesOfEachLeg` | AC-08 |

### Tests Unitarios (`infrastructure/plan/PlanServiceImplAdminTest.java`)

`PlanServiceImpl` con puertos mockeados. Cada negativo prueba el efecto: `never()` sobre la
escritura destructiva, o la entidad sin tocar.

| # | Test | AC que cubre |
|---|------|-------------|
| U-S-01 | `searchFoldsTheTextAndAddsNoOwnershipFilter` | AC-01 |
| U-S-02 | `getAnyPlanReturnsAPlanOwnedByAnotherUserWithoutCheckingOwnership` | AC-04 |
| U-S-03 | `getAnyPlanThrowsPlanNotFoundForAnUnknownId` | AC-04 |
| U-S-04 | `createAdminPlanAssignsThePlanItSystemUserAsAdministrator` | AC-03 |
| U-S-05 | `createAdminPlanGeneratesAUniqueShortCode` | AC-03 |
| U-S-06 | `createAdminPlanCreatesThePlanItUserWithAdminRoleWhenMissing` | AC-03, AC-18 |
| U-S-07 | `updateAnyPlanCopiesTheFormFieldsAndKeepsTheStoredDayEnd` | AC-05, AC-21 |
| U-S-08 | `updateAnyPlanKeepsTheOwnerAndTheShortCode` | AC-05 |
| U-S-09 | `deleteAnyPlanRemovesRatingsFirstAndThenThePlan` | AC-07 |
| U-S-10 | `deleteAnyPlanForAnUnknownIdDeletesNothing` | AC-07 |
| U-S-11 | `togglePlanActiveDeactivatesAndPersistsTheFlag` | AC-06 |
| U-S-12 | `togglePlanActiveReactivatesAPlan` | AC-06 |
| U-S-13 | `togglePlanActiveWithAnUnknownPlanThrowsAndSavesNothing` | AC-06 |
| U-S-14 | `updateAnySettingsWritesAllFourSettingsIncludingAutoSchedule` | AC-11 |
| U-S-15 | `inviteParticipantAnyWithoutAdministratorThrowsPlanNotFound` | AC-20 |
| U-S-16 | `askingForTheStateThePlanAlreadyHasNotifiesNobody` | AC-06 |
| U-S-17 | `changingTheStateReservesThePlanBeforeReadingIt` | AC-06 |
| U-S-18 | `theEditFormTellsTheSamePeopleAsTheList` | AC-06, AC-25 |

### Tests Unitarios (`domain/plan/PlanDiscoveryTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-D-01 | `popularityHighlightsOnePlanItPlanEvenWithAHigherRatedUserPlan` | AC-22 |
| U-D-02 | `dateSortDoesNotHighlightPlanItPlans` | AC-22 |
| U-D-03 | `nameSortDoesNotHighlightPlanItPlans` | AC-22 |
| U-D-04 | `theHighlightedPlanAlsoHasToMatchTheFilters` | AC-22 |
| U-D-05 | `popularityHighlightsOnlyTheBestPlanItPlanAndRanksTheRestOnMerit` | AC-22 |
| U-D-06 | `planWithoutAdministratorDoesNotBreakTheHighlight` | AC-22 |
| U-D-07 | `theSidebarDateOrderDoesNotHighlightPlanItPlans` | AC-22 |
| U-D-08 | `isPlanItIsFalseForANullPlan` | AC-22 |

`domain/plan/PlanTest.activeDefaultsToTrueWhenTheColumnIsNull` cubre el default de `active` cuando
una fila anterior a la columna la hidrata en null (AC-16). En el mismo archivo,
`desactivarGuardaElMotivoYReactivarLoOlvida`, `elMotivoEsOpcional` y
`elMotivoTieneHasta255Caracteres` cubren el motivo (AC-06, AC-25), y
`saleEnLosListadosSiEsPublicoYEstanActivosElPlanYSuAutor`, qué se lista (AC-12).

### Tests de Integracion (`integration/PlanAdminControllerIntegrationTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-01 | `listShowsEveryPlanIncludingThePlanItOnes` | AC-01, AC-15 |
| I-02 | `newFormShowsTheThreeStepWizardInCreateMode` | AC-02 |
| I-03 | `createAlwaysAssignsThePlanItUserAndTheDefaultDayEnd` | AC-03, AC-21 |
| I-04 | `createWithABlankNameReturnsTheFormWithErrorsAndSavesNothing` | AC-17 |
| I-05 | `editPreloadsTheStoredPlanInEditMode` | AC-04 |
| I-06 | `updateChangesTheFieldsAndKeepsTheStoredDayEnd` | AC-05, AC-21 |
| I-07 | `toggleActiveDeactivatesAndReactivatesThePlan` | AC-06 |
| I-08 | `deleteRemovesThePlanAndRedirectsToTheList` | AC-07 |
| I-09 | `detailIsReadOnlyAndShowsTheWholePlan` | AC-08 |
| I-10 | `inactivePlanIsHiddenFromForYouWhileTheActiveOneIsShown` | AC-12 |
| I-11 | `inactivePlanIsHiddenFromThePublicFeedUsedByExplore` | AC-12 |
| I-12 | `movingAStopDownReordersAndRedirectsToTheEdit` | AC-19 |
| I-13 | `inviteFromTheEditCreatesAPendingInvitationForTheRecipient` | AC-20 |
| I-14 | `aRejectedUpdateComesBackMarkedAsUnsavedWithWhatWasTyped` | AC-23 |
| I-15 | `aRejectedDurationIsShownOnItsStopAndMarksNothingElse` | AC-19, AC-23 |
| I-16 | `aRejectedInvitationKeepsTheTypedEmailAndRole` | AC-20 |
| I-17 | `theDetailShowsTheEstimatedLegAndCallsAGuestParticipante` | AC-08 |
| I-18 | `AdminListsIntegrationTest.plansAreFoundByNameOrOwner`, `thePagesKeepTheFilters` | AC-01 |
| I-19 | `AdminListsIntegrationTest.aPlanKeepsItsWayBackThroughTheDetailAndTheEdit` | AC-01, AC-06, AC-07 |

Lo que se le cuenta a cada quien, `integration/DeactivatedPlanNoticeTest.java`:

| # | Test | AC que cubre |
|---|------|-------------|
| I-20 | `theOwnerReadsTheReasonAndTheOthersOnlyTheState`: Mis planes, detalle y notificaciones, para el dueño, un participante y un editor | AC-25 |
| I-21 | `theNoticeIsSignedByPlanIt` | AC-25 |
| I-22 | `itIsNotOfferedForSharingUntilItIsBack` | AC-25 |
| I-23 | `bringingItBackTellsOnlyTheOwner` | AC-25 |
| I-24 | `askingTwiceNotifiesOnce` | AC-06 |
| I-25 | `theReasonIsAlwaysPlainText`: con HTML, comillas, llaves de Vue, emoji y salto de línea | AC-25 |
| I-26 | `aReasonThatDoesNotFitChangesNothing` | AC-06 |
| I-27 | `theAdminPagesAskForTheReasonAndShowIt` | AC-06 |
| I-28 | `nobodyElseIsCalledToAPlanThatWouldNotOpen`: ni con una invitación ni al publicarlo | AC-25 |
| I-29 | `aRejectedEditKeepsTheDeactivationAndItsReason`: con el nombre vacío o el motivo muy largo, vuelve destildado y con el motivo escrito | AC-06 |

### Tests de Seguridad (`integration/PlanAdminSecurityTest.java`)

La cadena de `/admin/**` en `SecurityConfig` decide el acceso. Un USER común es redirigido a
`LoginRedirects.USER_LANDING` (`/for-you`) y ninguna de sus requests llega al controller: se
verifica además que no persiste nada.

| # | Test | AC que cubre |
|---|------|-------------|
| S-01 | `anonymousTrafficIsSentToLoginFromThePlansAbm` — redirect a `**/admin/login` | AC-15 |
| S-02 | `aCommonUserIsRedirectedAwayFromThePlansAbm` — redirect a `/for-you` | AC-15 |
| S-03 | `aCommonUserPostingACreateDoesNotPersistAnything` | AC-15 |
| S-04 | `aCommonUserCannotDeleteAPlan` | AC-15 |
| S-05 | `aCommonUserCannotToggleThePlanActiveFlag` | AC-15 |
| S-06 | `anAdminReachesThePlansAbm` — 200 | AC-15 |
| S-07 | `anInactivePlanIsNotReadableByAnOutsider` | AC-14 |
| S-08 | `anInactivePlanStaysReadableByItsParticipants` | AC-13 |

El plan desactivado en cada una de sus direcciones y acciones, `integration/InactivePlanAccessTest.java`:

| # | Test | AC que cubre |
|---|------|-------------|
| S-09 | `anyoneElseReadsTheSameAsForAPlanThatDoesNotExist`: imagen e itinerario, de un plan público y de uno privado | AC-14 |
| S-10 | `theOwnerAndTheParticipantsKeepReadingIt` | AC-13 |
| S-11 | `theAdminKeepsReadingIt` | AC-14 |
| S-12 | `theLinkPreviewIsTheOneAnyoneWouldSee` | AC-14 |
| S-13 | `theLoginDoesNotNameIt` | AC-14 |
| S-14 | `anyoneElseCannotUseIt`: clonar, calificar y guardar | AC-14 |
| S-15 | `anyoneElseCannotAskToJoin` | AC-14 |
| S-16 | `itsCodeAnswersLikeAnUnknownOne` | AC-14 |
| S-17 | `aParticipantKeepsUsingIt` | AC-13 |
| S-18 | `aSavedPlanFallsBackToItsSnapshot` | AC-14 |
| S-19 | `aPendingInvitationWaitsUntilThePlanIsBack` | AC-14 |
| S-20 | `itsOwnerEditsItAndItStaysInactive` | AC-13 |
| S-21 | `theLinkSaysItIsNotAvailableAndNothingElse`: detalle y vista pública, de un plan público y de uno privado | AC-14 |

### E2E (minimos)

| # | Test | Flujo | AC que cubre |
|---|------|-------|-------------|
| E-01 | `AdminPlansE2E.E01_adminCreatesAPlanFromTheThreeStepWizardAndSeesItInTheList` | Alta de tres pasos con una parada del picker de mapa → detalle del plan nuevo → aparece en el listado | AC-01, AC-02, AC-03, AC-19 |
| E-02 | (mismo test que E-01, sobre el detalle en el que aterriza) | El detalle no tiene formularios y ofrece un único link al edit | AC-08 |
| E-03 | `AdminPlansE2E.E03_adminDeactivatesAndDeletesAPlanFromTheList` | Desactiva desde el listado, confirmando con un motivo (toast); el dueño lo lee en sus notificaciones, en Mis planes y en el detalle; el admin lo elimina, confirmando (toast, la fila desaparece) | AC-06, AC-07, AC-24, AC-25 |
| E-04 | `AdminPlansE2E.E04_savingOnePartOfThePlanKeepsTheUnsavedEditsOfTheOthers` | Edita el nombre y dos paradas, guarda una, reordena y agrega un lugar desde el mapa: lo demás sigue escrito y el aviso lo nombra, hasta que se guarda todo | AC-23 |
| E-05 | `AdminPlansE2E.E05_leavingTheEditPageAsksOnlyWhenSomethingIsUnsaved` | Salir pregunta con un cambio pendiente y no con uno deshecho; los datos rechazados siguen pendientes después de guardar otra parte | AC-23 |
| E-06 | `AdminPlansE2E.E06_aRejectedInvitationReturnsToItsField` | Invita a un correo sin cuenta: vuelve escrito, con el motivo y el foco en el campo | AC-20 |
| E-07 | `AdminPlansE2E.E07_theWizardNamesEveryStopFieldAndSaysWhenEveryMatchIsAdded` | En el alta agrega el único lugar que coincide con un nombre: el picker lo dice, y cada campo de la parada tiene su rótulo | AC-19 |
| E-08 | `AdminPlansE2E.E08_theSearchSurvivesTheDetailTheEditAndTheRowActions` | Busca, entra al detalle, edita una parada y vuelve a la misma búsqueda; desactivar desde la fila tampoco la pierde | AC-01, AC-06 |
| E-09 | `AdminPlansE2E.E09_removingAStopOrAPersonAsksFirstAndKeepsTheUnsavedEdits` | Quitar una parada pregunta con su nombre; Escape devuelve el foco y no quita nada; al confirmar, el nombre y la otra parada siguen escritos. Lo mismo con una persona. Después de cancelar, salir todavía avisa | AC-10, AC-19, AC-23 |
| E-10 | `AdminPlansE2E.E10_theLastStopHidesItsTravelWithoutLosingIt` | El traslado guardado sobrevive a ser la última parada, a guardarla así y a volver a subir; uno sin guardar se ve igual; la única parada no lo muestra | AC-19, AC-23 |
| E-11 | `AdminPlansE2E.E11_aReasonThatWillNotBeSentIsNotUnsaved` | Destildar, escribir un motivo y volver a tildar: ni marca, ni aviso, ni pregunta al salir; al destildar de nuevo el motivo sigue escrito | AC-23 |
| E-12 | `AdminPlansE2E.E12_changingStepMovesFocusToTheNewStepLabel` | Alta: la carga no mueve foco ni scroll; Siguiente y Atrás dejan el foco en la línea del paso nuevo, dentro del viewport y debajo de la barra sticky; el siguiente Tab entra por el primer control del paso; un avance bloqueado no mueve el foco | AC-02 |

Cómo correrlos: `.\scripts\gate.ps1 e2e=AdminPlansE2E` levanta PostgreSQL, crea `valhalla_e2e`,
instala Chromium, exporta `DB_*` y corre `mvn verify`. El suite E2E borra la base antes de cada
test, por eso `ResetDatabase` rechaza cualquier `DB_NAME` que no contenga `e2e`.

## Referencia de Implementacion

> Los pasos a continuación son guía de implementación, no reemplazan los acceptance criteria de arriba.

### 1. Agregar campo `active` a Plan

File: `src/main/java/com/valhalla/domain/plan/Plan.java`

Agregar después de `isPublic`:

```java
private Boolean active = true;
```

Getter/setter:

```java
public Boolean getActive() {
  return active != null ? active : true;
}

public void setActive(Boolean active) {
  this.active = active;
}
```

El admin cambia el estado con `deactivate(motivo)` y `activate()`, que dicen si de verdad cambió:
el servicio avisa solo en ese caso.

`updateFrom` no copia `active`: editar un plan no lo activa ni lo desactiva, eso tiene su propia acción.

### 2. Agregar métodos admin a PlanService

File: `src/main/java/com/valhalla/domain/plan/PlanService.java`

```java
// Admin operations
ResultPage<Plan> search(String query, Boolean isPublic, Boolean active, int page, int size);
Plan getAnyPlan(UUID id);
Plan createAdminPlan(Plan plan);
Plan updateAnyPlan(UUID id, Plan changes);
void deleteAnyPlan(UUID id);
void togglePlanActive(UUID id, boolean active);
```

### 3. Implementar en PlanServiceImpl

File: `src/main/java/com/valhalla/infrastructure/plan/PlanServiceImpl.java`

```java
private static final String APP_USER_EMAIL = "app@planit.com";

@Override
@Transactional(readOnly = true)
public List<Plan> getAllPlans() {
  return planRepository.findAll();
}

@Override
@Transactional(readOnly = true)
public Plan getAnyPlan(UUID id) {
  return planRepository.findById(id).orElseThrow(PlanNotFoundException::new);
}

@Override
public Plan createAdminPlan(Plan plan) {
  User appUser = getOrCreateAppUser();
  plan.setAdministrator(appUser);
  plan.setShortCode(generateUniqueShortCode());
  plan.setActive(true);
  return planRepository.save(plan);
}

@Override
public Plan updateAnyPlan(UUID id, Plan changes) {
  Plan plan = planRepository.findById(id).orElseThrow(PlanNotFoundException::new);
  plan.updateFrom(changes);
  return planRepository.save(plan);
}

@Override
public void deleteAnyPlan(UUID id) {
  planRepository.deleteById(id);
}

@Override
public void togglePlanActive(UUID id, boolean active) {
  Plan plan = planRepository.findById(id).orElseThrow(PlanNotFoundException::new);
  plan.setActive(active);
  planRepository.save(plan);
}

private User getOrCreateAppUser() {
  return userRepository.findByEmail(APP_USER_EMAIL).orElseGet(() -> {
    User appUser = new User();
    appUser.setEmail(APP_USER_EMAIL);
    appUser.setPassword("N/A");
    appUser.setFirstName("PlanIt");
    appUser.setLastName("App");
    appUser.setRole("ADMIN");
    appUser.setActive(true);
    return userRepository.save(appUser);
  });
}
```

### 4. Filtrar planes inactivos en listings públicos

Los listados públicos de `PlanServiceImpl` filtran con `Plan.isListed()`: público, activo y de una
cuenta activa.

### 5. Crear PlanAdminController

File: `src/main/java/com/valhalla/presentation/plan/PlanAdminController.java`

Seguir el patrón exacto de `PlaceAdminController`. Rutas:

- `GET /admin/plans` — listado
- `GET /admin/plans/new` — form alta
- `POST /admin/plans` — crear
- `GET /admin/plans/{id}/edit` — form edición
- `POST /admin/plans/{id}` — actualizar
- `POST /admin/plans/{id}/toggle-active` — alternar active
- `POST /admin/plans/{id}/delete` — eliminar
- `GET /admin/plans/{id}` — detalle completo

### 6. Crear EditPlanRequest

File: `src/main/java/com/valhalla/presentation/plan/EditPlanRequest.java`

Form object con: `name` (@NotBlank), `description`, `eventDate`, `eventTime`,
`transportMode`, `isPublic`, `active`, `deactivationReason`. `dayEndTime` no se expone en el admin (AC-21): el
controller manda el default del planificador (23:00) y el update conserva el valor guardado.

### 7. Crear templates

- `pages/admin/plans.html` — listado (patrón `places.html`)
- `pages/admin/plan-form.html` — alta/edición (patrón `place-form.html`)
- `pages/admin/plan-detail.html` — detalle con tabs: datos, participantes, lugares, settings

### 8. Tests

- `PlanAdminControllerTest` — unit tests del controller
- `PlanServiceImplAdminTest` — unit tests del service admin
- `PlanAdminControllerIntegrationTest` — integration tests
- `PlanAdminSecurityTest` - security tests (un USER es redirigido a `/for-you`, no recibe 403)
- `AdminPlansE2E` — happy path completo

## Archivos a crear/modificar

| Archivo | Accion |
|---------|--------|
| `domain/plan/Plan.java` | Actualizar (campo `active`) |
| `domain/plan/PlanService.java` | Actualizar (métodos admin) |
| `infrastructure/plan/PlanServiceImpl.java` | Actualizar (implementación admin) |
| `presentation/plan/PlanAdminController.java` | Crear |
| `presentation/plan/EditPlanRequest.java` | Crear |
| `templates/pages/admin/plans.html` | Crear |
| `templates/pages/admin/plan-form.html` | Crear |
| `templates/pages/admin/plan-detail.html` | Crear (solo lectura, sin `dayEndTime`) |
| `templates/components/plan-places-picker.html` | Crear (picker de lugares, AC-19) |
| `resources/core/js/pages/plan-create.js` | Crear (wizard de tres pasos del alta) |
| `resources/core/js/pages/plan-edit.js` | Crear (cambios sin guardar del edit, AC-23) |
| `resources/core/js/pages/plan-places-picker.js` | Crear (Vue del picker de lugares) |
| `resources/core/js/lib/map-picker.js` | Crear (mapa, markers y búsqueda compartidos con el importador) |
| `resources/core/js/pages/place-import.js` | Actualizar (usa `lib/map-picker.js`, mismos ids y hooks) |
| `test/.../PlanAdminControllerTest.java` | Crear |
| `test/.../PlanServiceImplAdminTest.java` | Crear |
| `test/.../PlanAdminControllerIntegrationTest.java` | Crear |
| `test/.../PlanAdminSecurityTest.java` | Crear |
| `test/.../AdminPlansE2E.java` | Crear |
