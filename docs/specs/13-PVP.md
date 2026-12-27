# [PVP] Vista de plan publico

> Trello: https://trello.com/c/Pv128dEC/18-pvp-vista-de-plan-publico
> **Estimacion:** 3 pts Fibonacci
> **Note:** This is an SDD proposal. Implementation may change based on team decisions.

## Objetivo

Un visitante (con o sin sesion) puede ver la informacion publica de un plan en
`GET /plans/{id}/public`: nombre, descripcion, fecha/hora y el itinerario completo con sus
lugares, para decidir si une al plan o lo clona.

Hoy eso es imposible: `PlanController.showPlan()` llama a
`PlanServiceImpl.getParticipatingPlan(id, email)`, que responde `PlanNotFoundException` salvo que
el usuario sea administrator o participant. Un plan con `isPublic = true` no tiene ninguna ruta
que lo muestre a un desconocido, y `SecurityConfig` redirige cualquier GET de `/plans/**` sin
sesion a `/auth/login`.

## Pre-requisitos

- [PLN] completed (`Plan` con `isPublic`, `shortCode`, `administrator`, `participants`, `planPlaces`)
- [AUT] completed (cadena default de `SecurityConfig`, sesiones registradas)
- El mapa de itinerario de `pages/plans/detail.html` es la referencia visual, pero esta vista es
  **read-only**: no hereda sus formularios de edicion.
- [CLO] es quien implementa el endpoint `POST /plans/{id}/clone` al que apunta el CTA "Clonar";
  esta spec solo lo referencia.

## Criterios de Aceptacion

| # | Criterio |
|---|----------|
| AC-01 | `GET /plans/{id}/public` sin sesion muestra el plan: nombre, descripcion, fecha y hora del evento. La fecha se escribe con el dia y el mes en palabras ("Lunes 4 de enero · 11:00"), y con el año solo cuando no es el corriente. Las tarjetas de plan (feed, Mis planes, Guardados, perfil y ficha de lugar) y la solicitud para sumarse a un plan privado escriben el dia igual, sin la hora |
| AC-02 | Muestra el itinerario completo: cada `PlanPlace` en orden `sortOrder`, con nombre, categoria y direccion del lugar y horario de visita. La nota de cada parada no: es una indicacion para quienes van y la leen solo quien creo el plan y quienes participan. No esta en la pagina, ni en su HTML, ni en la hoja impresa, ni en `GET /api/plans/{id}/places`. Con mas de un dia, o si el unico dia no es el del encabezado, cada jornada lleva su titulo ("Día 2 · viernes 1 de enero"). Entre dos paradas del mismo dia dice el traslado ("10 min en colectivo"). Dias, horarios y traslados son los de la hoja impresa ([PRINT]) |
| AC-03 | Muestra el nombre del administrador del plan (quien lo creo) y la cantidad de participantes, que lo incluye: es la misma que muestra el detalle; nunca la lista de participantes ni sus emails. El nombre lleva a su perfil, salvo que la cuenta esté desactivada (01-LOG, AC-18). Una cuenta sin nombre se muestra como "Alguien", con el mismo link; la vista previa del link y la hoja impresa (27-PRINT AC-04) no mencionan al autor |
| AC-04 | Un plan con `isPublic = false` no muestra su contenido: sin sesion lleva al login con la vuelta y con sesion ajena a la landing de solicitud ([PET]). Un id inexistente o un link cortado responde 404 con "Este plan ya no existe o el link está incompleto"; un plan desactivado, 404 con "Este plan no está disponible por ahora" (25-PABM, AC-14). Los dos dan una salida ("Ver planes públicos"; con sesion, tambien "Mis planes") |
| AC-05 | La vista no expone controles de edicion: sin "Eliminar plan", sin "Salir del plan", sin alta/baja ni reorden de lugares |
| AC-06 | Los CTAs "Unirme al plan" (`POST /plans/join` con el `shortCode`) y "Clonar plan" (`POST /plans/{id}/clone`, ver [CLO]) son lo ultimo de la pagina. En una columna quedan pegados al borde de abajo mientras no entren en pantalla, sin tapar el final. En dos columnas (desde 1024px) van a continuacion de la suya, sin tapar ningun texto, y al bajar por un recorrido largo acompañan debajo de la barra de navegacion. No se fijan con el aviso de vuelta a la vista (AC-14) ni en pantallas de menos de 30rem de alto |
| AC-07 | Sin sesion se ven los **mismos** CTAs ("Unirse al plan" y "Clonar plan"), pero como links a `/auth/login` conservando a donde volver y que accion se eligio (AC-14); no ejecutan join/clone |
| AC-08 | Si el usuario logueado ya es administrator o participant, no se muestra "Unirse" sino un link a `/plans/{id}`: "Ver mi plan" para quien lo creo, y "Ya participás" con "Abrir el plan" para quien participa |
| AC-09 | `GET /plans/{id}/public` es `permitAll`: responde 200 sin sesion y sin redirigir a login |
| AC-10 | El detalle `GET /plans/{id}` es solo de quien creo el plan o participa. A cualquier otra persona, con sesion o sin ella, la lleva a `/plans/{id}/public`; un plan desactivado le responde 404. El resto de `/plans/**` sigue protegido: `POST /plans/{id}/clone` sin sesion redirige a `/auth/login` |
| AC-11 | El link es copiable y compartible: no lleva tokens, ni shortCode en la URL, ni parametros de sesion |
| AC-12 | Muestra un mapa (Leaflet) junto al itinerario (debajo de las paradas en celular, al costado desde 1024px) con un marcador numerado por parada (mismo estilo de circulo por categoria y mismo nombre, "Parada 1: MALBA", que el detalle del plan), usando las coordenadas de cada lugar del plan, y una linea que une las paradas en orden cuando hay 2 o mas |
| AC-13 | Sin sesion el mapa y el itinerario se ven igual: la lectura no depende de la sesion |
| AC-14 | Quien eligio unirse o clonar sin sesion vuelve del login o del registro a `/plans/{id}/public?intent=join` o `?intent=clone`, y la vista le ofrece terminar: un aviso arriba del titulo ("Ya entraste. ¿Te sumás a este plan?" o "Ya entraste. ¿Querés clonar este plan?") con el boton de esa accion, que mientras tanto no se repite entre los CTAs. El GET nunca ejecuta la accion. Sin aviso para el anonimo, para quien ya participa o administra el plan y para cualquier otro valor de `intent` |
| AC-15 | El recorrido va primero: titulo, fecha y hora, resumen, paradas, mapa, el resto (descripcion, autoria, presupuesto, calificacion, compartir/imprimir/guardar), el cierre para quien no tiene sesion (AC-18) y las acciones. En un celular de 390x844 la primera parada se ve entera sin desplazarse, sin sesion, con sesion y con el aviso de vuelta, sin importar el largo de la descripcion. El orden del HTML, el que se ve y el del Tab son el mismo en todos los anchos |
| AC-16 | En pantalla tactil, un dedo sobre el mapa desplaza la pagina y dos dedos mueven y acercan el mapa; un texto debajo lo dice. El arrastre con mouse, los botones de zoom, el teclado y los popups no cambian |
| AC-17 | Despues de votar, la pagina vuelve a la calificacion, con el foco en la confirmacion (16-CAL AC-15), en lugar de quedar arriba. Elegir estrellas con el teclado sin confirmar no cuenta como votar (16-CAL AC-14) |
| AC-18 | Sin sesion, antes de las acciones, un bloque corto dice que es PlanIt, que leer el plan no pide cuenta y que unirse, clonar o armar uno propio si, con el link "Crear cuenta gratis" que vuelve a este plan. Los CTAs de unirse y clonar lo referencian (`aria-describedby`). Con sesion no se muestra |
| AC-19 | El presupuesto se muestra solo si tiene importes o una aclaracion, como "Presupuesto estimado: $10.000 a $25.000 por persona", sin centavos; si el plan dice para cuantas personas es, tambien el total. No habla de "tu" presupuesto ni muestra la indicacion para ajustar un plan sorpresa, que es del detalle |
| AC-20 | Un plan que ya paso lo dice ("Ya pasó", debajo de la fecha) y no ofrece unirse: "Clonar plan" queda como unica accion. Paso cuando termino su ultimo dia, el del plan o el de su ultima parada, segun la hora de Buenos Aires. Tambien lo dicen, junto a la fecha, las tarjetas de planes del feed, "Siguiendo", Guardados y el perfil. `POST /plans/join` tampoco suma a nadie: vuelve a Mis planes y explica por que. Quien ya es parte no pierde nada |
| AC-21 | Si la sesion de este navegador termino (se cerro desde afuera o vencio), un aviso arriba del titulo dice "Tu sesión se cerró y estás viendo este plan sin tu cuenta", con el link para iniciar sesion y volver aca. Aparece una sola vez, toma el foco para que se anuncie y no tapa la barra de acciones. No aparece a quien nunca inicio sesion en ese navegador, a quien salio con "Cerrar sesión" ni si el login ya lo explico |
| AC-22 | Una parada que empieza antes de que termine otra lleva debajo del nombre y el horario la marca neutra "Empieza antes de que termine la parada N", para quien lo creo, quien participa y quien solo abrio el link. Es la regla con la que el detalle avisa a quien edita (24-SCH AC-28), y no una segunda; aca dice el hecho, sin pedir que se corrija. La hoja impresa la lleva igual (27-PRINT AC-14) |
| AC-23 | Unirse confirma "Te uniste al plan." a quien se suma en ese momento, tambien con doble clic, y "Ya participás del plan." a quien ya era parte o lo administra |

## Escenarios de Test

### Tests Unitarios (`presentation/plan/PlanControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-01 | `showPublicPlan()` con id publico retorna la vista `pages/plans/public` con el plan en el model | AC-01 |
| U-02 | `showPublicPlan()` de un plan privado: sin sesion redirige al login con la vuelta y a quien participa lo lleva al detalle | AC-04 |
| U-03 | `showPublicPlan()` con id inexistente lanza `PlanNotFoundException` | AC-04 |
| U-04 | `showPublicPlan()` arma `itineraryPlaces` respetando el orden `sortOrder` | AC-02 |
| U-05 | `showPublicPlan()` sin sesion deja `isLogged`, `isPlanAdministrator` e `isParticipant` en false y no agrega atributos de edicion | AC-05, AC-07, AC-08 |
| U-06 | `showPublicPlan()` con sesion de no-participante deja `isLogged` en true y el `shortCode` disponible para el form de join | AC-06 |
| U-11 | `showPublicPlan()` expone `participantCount` con los participantes y quien creo el plan, sin exponer emails ni la lista | AC-03 |
| U-12 | `showPublicPlan()` expone `latitude`/`longitude` de cada parada en `itineraryPlaces` (lo que consume el mapa) | AC-12 |
| U-13 | `showPlan()` redirige a `/plans/{id}/public` a quien no participa, con sesion o sin ella, sin cargar el detalle; a un baneado o ante un plan desactivado no redirige | AC-10 |
| U-14 | `showPublicPlan()` expone los dias de la hoja impresa y la ficha de cada parada en el mismo orden | AC-02 |
| U-16 | `showPublicPlan()` de un autor sin nombre deja `administratorName` vacio y la vista previa sin autor | AC-03 |

### Tests Unitarios (`presentation/plan/PlanDatesTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-15 | El dia de la semana y el mes en palabras, con el año solo fuera del corriente, que es el del lugar y no el de UTC; acepta la fecha ISO de las tarjetas | AC-01 |

### Tests Unitarios (`infrastructure/plan/PlanServiceImplTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-07 | `getPublicPlan(id)` con plan `isPublic = true` lo retorna | AC-01 |
| U-08 | `getPublicPlan(id)` con plan privado lanza `PlanNotFoundException` | AC-04 |
| U-09 | `getPublicPlan(id)` con id inexistente lanza `PlanNotFoundException` | AC-04 |
| U-10 | `getPublicPlan()` es `readOnly` y no llama a `save` ni toca participantes | AC-05 |
| U-11 | `joinPlan()` distingue a quien se suma de quien ya era parte o lo administra (`PlanServiceImplTest`), y el aviso lo dice (`PlanControllerTest`) | AC-23 |

### Tests de Integracion (`integration/PlanControllerIntegrationTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-01 | `GET /plans/{id}/public` anonimo con plan publico → 200 con el nombre del plan | AC-01, AC-09 |
| I-02 | `GET /plans/{id}/public` anonimo con plan privado → login con la vuelta a esta vista; con un id inexistente → 404 | AC-04 |
| I-03 | `GET /plans/{id}/public` anonimo muestra el itinerario con los lugares del plan | AC-02 |
| I-04 | `GET /plans/{id}/public` con sesion de no-participante muestra los CTAs "Unirse" y "Clonar" como forms a los endpoints | AC-06 |
| I-05 | `GET /plans/{id}/public` con sesion de participant no muestra "Unirse" y si "Ya participás" con el link al detalle; el dueño ve "Ver mi plan" | AC-08 |
| I-06 | `GET /plans/{id}/public` no renderiza el form de edicion ni el boton "Eliminar plan" | AC-05 |
| I-07 | `GET /plans/{id}` anonimo, de un plan publico o privado → `/plans/{id}/public` | AC-10 |
| I-08 | `GET /plans/{id}/public` anonimo muestra los mismos CTAs pero como links al login con `redirect`, sin forms ni CSRF | AC-07 |
| I-09 | `GET /plans/{id}/public` muestra el contador de participantes, con quien creo el plan incluido, sin exponer emails ni la lista | AC-03 |
| I-10 | `GET /plans/{id}/public` renderiza el contenedor del mapa y las coordenadas de cada parada del itinerario | AC-12 |
| I-11 | Los CTAs sin sesion llevan la accion elegida dentro del `redirect` (`SharedPlanLoginTest`) | AC-07, AC-14 |
| I-12 | `?intent=join` y `?intent=clone` con sesion muestran el aviso con un unico form de esa accion, sin unir ni clonar (`SharedPlanLoginTest`) | AC-14 |
| I-13 | `intent` no muestra aviso al anonimo, al dueño, a un participante ni con otro valor (`SharedPlanLoginTest`) | AC-14 |
| I-14 | El HTML ordena titulo, fecha, resumen, paradas, mapa, descripcion, autoria, presupuesto, calificacion, compartir, cierre y acciones | AC-15 |
| I-15 | La fecha dice el dia y el mes en palabras, y el año solo si no es el corriente | AC-01 |
| I-16 | Con un dia igual al del encabezado no hay titulo de jornada; con dos, o con otro dia, si. El traslado va solo entre paradas del mismo dia | AC-02 |
| I-17 | El cierre se muestra sin sesion, con el registro que vuelve al plan, y no con sesion | AC-18 |
| I-18 | El feed, el perfil, Mis planes y la solicitud escriben la fecha como la vista publica | AC-01 |
| I-19 | Sin importes ni aclaracion no hay presupuesto; con cualquiera de los dos, si, con el total del grupo y sin datos del plan sorpresa (`PlanBudgetIntegrationTest`) | AC-19 |
| I-20 | El HTML entero, con el JSON del mapa y la hoja impresa, no contiene la nota de ninguna parada (`PrintSheetIntegrationTest`) | AC-02 |
| I-21 | La sesion cerrada desde afuera o vencida, tambien la que abrio el registro, se avisa una vez con el login que vuelve al plan (`ClosedSessionNoticeTest`) | AC-21 |
| I-23 | La tarjeta dice "Ya pasó" si termino su ultimo dia: no la de hoy, ni la de varios dias que sigue, ni la que no tiene fecha (`ForYouPaginationIntegrationTest`). Vale en Guardados, con el plan vivo o borrado, y en el perfil del autor (`ProfileControllerIntegrationTest`) | AC-20 |
| I-22 | Sin aviso para el invitado al que se le vencio la suya, despues de "Cerrar sesión" y si el login ya lo explico (`ClosedSessionNoticeTest`) | AC-21 |

### Tests de Seguridad (`integration/PlanPublicSecurityTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| S-01 | `GET /plans/{id}/public` anonimo → 200 (regression guard del matcher `permitAll`) | AC-09 |
| S-02 | `GET /plans/{id}/public` anonimo con plan privado no responde 200 con contenido | AC-04 |
| S-03 | `POST /plans/{id}/public` anonimo → redirige a login (el `permitAll` es solo GET) | AC-10 |
| S-04 | `GET /plans/{id}/public` no filtra informacion privada: ni emails de participants ni datos de planes privados | AC-04 |
| S-05 | `GET /plans/{id}` de quien no participa (anonimo y con sesion, plan publico y privado) → `/plans/{id}/public`, que no nombra a los participantes | AC-03, AC-10 |
| S-06 | `GET /plans/{id}` de quien creo el plan y de quien participa → 200 con el detalle | AC-10 |

### Tests de Seguridad (`integration/UnknownRouteSecurityTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| S-07 | Link de plan inexistente, cortado o con texto de mas, sin sesion → 404 con el mensaje y la salida | AC-04 |
| S-08 | Las rutas protegidas, de `/plans/**` y del resto, siguen redirigiendo al login sin sesion | AC-10 |
| S-09 | `GET /api/plans/{id}/places` de un plan publico trae la nota solo a quien lo creo o participa (`PlanPlaceSecurityTest`) | AC-02 |
| S-10 | De un autor sin nombre, la vista publica dice "Alguien" con el link a su perfil, y su email no sale en la vista publica, el feed, la API, el perfil ni el detalle | AC-03, AC-04 |

### E2E (minimos)

| # | Test | Flujo | AC que cubre |
|---|------|-------|-------------|
| E-01 | `PublicPlanViewE2E` | Sin sesion, abrir el link publico → ver nombre, fecha, itinerario, mapa con marcadores y los CTAs al login; el CTA anonimo te lleva al login y te devuelve al plan | AC-01, AC-02, AC-07, AC-09, AC-12, AC-13 |
| E-02 | `PublicPlanViewE2E` | En celular y sin cuenta: "Unirme al plan" → "Registrate acá" → un error de validacion → cuenta creada → vuelve al plan con el aviso enfocado → se suma con el teclado | AC-07, AC-14 |
| E-04 | `PublicPlanViewE2E` | En celular, con titulo y descripcion largos y un plan de dos dias: la primera parada entra en la primera pantalla sin sesion, con sesion y con el aviso de vuelta | AC-06, AC-15 |
| E-05 | `PublicPlanViewE2E` | En 320px: orden de los bloques, el Tab pasa de Imprimir a "Crear cuenta gratis" y a "Unirme al plan", la barra no tapa el final y en apaisado no se fija | AC-06, AC-15 |
| E-06 | `PublicPlanViewE2E` | Un dedo sobre el mapa desplaza la pagina; dos dedos mueven el mapa | AC-16 |
| E-07 | `PublicPlanViewE2E` | En celular y con sesion: la barra suma al plan con un doble toque, confirma "Te uniste al plan." y despues dice "Ya participás" y ofrece "Abrir el plan" | AC-06, AC-08, AC-23 |
| E-15 | `PublicPlanViewE2E` | En 320px, el globo de cada parada entra en el mapa sin quedar debajo de los botones de zoom | AC-16 |
| E-16 | `PublicPlanViewE2E` | En celular y con la sesion cerrada desde otro dispositivo: el aviso con el foco, sin tapar las acciones; el login vuelve al plan, ya sin aviso | AC-21 |
| E-17 | `PublicPlanViewE2E` | En 1440x900, 1280x720 y 1024x768, sin sesion, con sesion y con el aviso de vuelta: las acciones no tapan ningun texto, y siguen a mano al final de un recorrido largo | AC-06 |
| E-08 | `PublicPlanViewE2E` | En celular, votar vuelve a la calificacion | AC-17 |
| E-09 | `PublicPlanViewE2E` | Con teclado, elegir estrellas sin confirmar y volver al plan lo abre arriba; al confirmar se vuelve a la calificacion | AC-17 |
| E-18 | `PrintItineraryE2E` | Dos paradas superpuestas: el detalle avisa, y el link compartido, en 320px, marca solo la segunda; sin superposicion no hay marca | AC-22 |
| E-03 | `BrokenLinkE2E` | Link de plan inexistente o cortado y `/nope` sin sesion → explicacion y "Ver planes públicos"; con sesion ajena, `/plans/{id}` termina en la vista publica y un codigo de plan que no existe se avisa en Mis planes | AC-04, AC-10 |

## Notas / decisiones de diseño

- **Ruta anidada bajo `/plans`.** La card escribe `/plan/:id/public`; se implementa como
  `GET /plans/{id}/public` para no abrir un namespace paralelo: `/plans` ya es el recurso y
  `/plans/{id}` ya existe. El slug publico es el id, no el `shortCode` (el shortCode es la llave
  de join, no de lectura).
- **Un plan privado se distingue de uno inexistente (decision de producto, revierte la anterior).**
  Quien recibe un link necesita saber si le falta permiso o si el link esta roto: el privado lleva
  al login o a la solicitud, el inexistente responde 404. El id es un UUID, no se adivina, y de un
  plan privado solo se confirma que existe. Las acciones (clonar, calificar, configurar) siguen
  respondiendo lo mismo en los dos casos.
- **Sin contador de vistas.** No hay `viewCount` en `Plan` y esta spec no agrega uno: la card
  [PPV] tampoco lo pide aun (ver `14-PPV.md`).
- **CTA de clonar.** El boton apunta a `POST /plans/{id}/clone`, implementado por [CLO] y ya
  disponible: el form postea de verdad y redirige al detalle de la copia.
- **Unirse reutiliza el join existente.** No se crea un flujo nuevo: `POST /plans/join` con
  `shortCode` ya existe (`PlanController.joinPlan`) y agrega al usuario como participant.
- **Los CTAs son los mismos con o sin sesion (decision posterior).** El equipo decidio que el
  anonimo no ve un texto propio ("Inicia sesion para unirte o clonar") sino los mismos botones
  que el logueado; sin sesion cada uno es un link a `/auth/login?redirect=` con la vuelta a esta
  vista. Asi el CTA que el usuario aprende a usar en la vista publica es el mismo siempre.
- **Como se sabe que habia una sesion (AC-21).** A los invitados tambien se les vence la suya y el
  navegador no guarda nada que las distinga. Iniciar sesion deja una cookie (`OpenSessionMark`) que no
  dice de quien era ni permite entrar; se borra al cerrar sesion y cuando el aviso ya se mostro.
- **La accion pendiente se confirma, no se ejecuta (AC-14).** `intent` llega en la URL y cualquiera
  puede armarla: por eso solo decide que boton se ofrece, y unirse o clonar sigue siendo un POST
  con CSRF. El foco arranca en el aviso (no en el boton) para que un lector de pantalla lo anuncie
  y un Enter de mas no sume a nadie. "Compartir" copia la URL sin `intent`.
- **El recorrido primero (reemplaza a los CTAs bajo el titulo).** Quien abre el link pregunta que
  hacemos y a que hora. La descripcion va despues del mapa: la escribe otra persona, no tiene tope
  y arriba podia empujar la primera parada fuera de la pantalla; desde 1024px se ve igual sin
  desplazarse, en la columna del costado. Los botones estan escritos una sola vez, al final del HTML, y
  `position: sticky` los deja a mano: asi ocupan su lugar en vez de tapar contenido, y no hay copias
  para el lector de pantalla.
- **Con el aviso de vuelta la barra no se fija.** La accion elegida ya esta arriba con su boton; la
  otra espera al final y el recorrido gana ese alto.
- **El mapa se mueve con dos dedos.** Con uno, el gesto de leer quedaba atrapado en 320px de mapa. Se
  decide por gesto (`pointerType`) y no por dispositivo, porque una notebook puede tener mouse y
  pantalla tactil. Sin dos dedos, los botones de zoom y el doble toque llegan a cualquier punto.
  El gesto vive en `lib/map-gestures.js`, compartido con el detalle del plan (25-STD AC-15).
- **Mapa read-only, sin el catalogo.** A diferencia de `pages/plans/detail.html` (que muestra
  todos los lugares y los del plan resaltados), aca solo se marcan las paradas del plan,
  numeradas en orden de visita: la vista es para mirar, no para editar. El JSON de paradas sale
  del mismo `itineraryPlaces` del model; los popups se arman con DOM, nunca con string
  concatenado, para que un nombre de lugar con HTML se renderice como texto. El estilo de los
  marcadores y la linea que une las paradas replica al detalle (referencia visual): circulo con
  color por categoria y borde amarillo `in-itinerary`, y polyline punteada solo con 2+ paradas.
- **Un solo formato de fecha.** `PlanDates` (`@planDates.day(...)`) es la unica que escribe la fecha
  de un plan en palabras. La solicitud y las tarjetas no suman la hora: su resumen no la incluye
  (21-PET AC-06, 14-PPV AC-03).
- **Participantes: solo el contador.** El model expone `participantCount`, nunca la lista ni
  los emails (consistente con [PPV] AC-09 y con `PlanPublicSecurityTest` S-04).

## Referencia de Implementacion

> Los pasos a continuacion son guia de implementacion, no reemplazan los criterios de aceptacion de arriba.

### 1. Abrir la ruta en `SecurityConfig`

File: `src/main/java/com/valhalla/config/SecurityConfig.java`

En `defaultFilterChain`, el matcher tiene que ir **antes** de `.anyRequest().authenticated()`
(la cadena evalua en orden):

```java
auth
  .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/**", "/explore")
  .permitAll()
  .requestMatchers(org.springframework.http.HttpMethod.GET, "/plans/*/public")
  .permitAll()
  .requestMatchers("/api/**")
  .authenticated()
  // ... resto igual
```

### 2. Servicio de lectura publica

File: `src/main/java/com/valhalla/domain/plan/PlanService.java` (interface)

```java
Plan getPublicPlan(Long id);
```

File: `src/main/java/com/valhalla/infrastructure/plan/PlanServiceImpl.java`

```java
@Override
@Transactional(readOnly = true)
public Plan getPublicPlan(Long id) {
  Plan plan = planRepository.findById(id).orElseThrow(PlanNotFoundException::new);
  if (!plan.getIsPublic()) {
    // Mismo camino que un id inexistente: la vista publica no confirma existencia.
    throw new PlanNotFoundException();
  }
  // El detalle publico renderiza lugares y administrador fuera de esta transaccion.
  plan.getPlanPlaces().forEach(entry -> entry.getPlace().getName());
  plan.getAdministrator().getEmail();
  return plan;
}
```

`plan.getAdministrator().getEmail()` sigue el mismo patron de warming que usa
`getParticipatingPlan()`: evita `LazyInitializationException` despues del commit.

### 3. Endpoint publico en `PlanController`

File: `src/main/java/com/valhalla/presentation/plan/PlanController.java`

```java
@GetMapping("/{id}/public")
public ModelAndView showPublicPlan(@PathVariable Long id, Authentication authentication) {
  Plan plan = planService.getPublicPlan(id);
  Map<String, Object> model = new ModelMap();
  model.put(ATTR_PLAN, plan);
  model.put("itineraryPlaces",
      plan.getPlanPlaces().stream().map(PlanController::placeView).toList());
  model.put("administratorName", displayName(plan.getAdministrator()));

  String email = currentEmail(authentication);
  boolean isParticipant = plan.isParticipant(email);
  boolean isPlanAdministrator = plan.isAdministrator(email);
  // Con anonimo el `Authentication` existe (AnonymousAuthenticationToken), por eso el boolean
  // sale del principal y no de `authentication != null`.
  model.put("isLogged", email != null);
  model.put("isParticipant", isParticipant);
  model.put("isPlanAdministrator", isPlanAdministrator);
  // El form de join necesita el codigo; en un plan publico compartirlo es el proposito.
  model.put("shortCode", plan.getShortCode());
  return new ModelAndView("pages/plans/public", model);
}

/** En anonimo el principal es el String "anonymousUser", no un UserDetails. */
private static String currentEmail(Authentication authentication) {
  if (authentication == null
      || !(authentication.getPrincipal() instanceof UserDetails)) {
    return null;
  }
  return authentication.getName();
}
```

El nombre del autor sale de `User.getFullName()`, vacio si la cuenta no tiene; "Alguien" lo escribe la
vista.

`placeView()` ya existe y es private static en la misma clase: se reutiliza tal cual, sin
duplicarlo.

### 4. Vista publica

File: `src/main/webapp/WEB-INF/templates/pages/plans/public.html` (crear)

Sigue el layout compartido (`layouts/base :: head` + `layout`), Tailwind con los tokens de
`brand.css` y **cero formularios de edicion**:

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head th:replace="~{layouts/base :: head(${plan.name})}"></head>
<body th:replace="~{layouts/base :: layout(~{::main})}">

<main class="container mx-auto px-4 py-8 max-w-3xl">
  <p class="text-sm uppercase tracking-wide text-gray-500">Public plan</p>
  <h1 class="text-3xl font-bold mt-1" th:text="${plan.name}">Plan</h1>
  <p class="text-gray-600 mt-2" th:text="${plan.description}"></p>
  <p class="text-gray-700 mt-2" th:if="${plan.eventDate != null}">
    <strong>Fecha:</strong> <span th:text="${plan.eventDate}"></span>
    <span th:if="${plan.eventTime != null}" th:text="| ${plan.eventTime}|"></span>
  </p>
  <p class="text-gray-600 mt-1" th:if="${!#strings.isEmpty(administratorName)}">
    <strong>Creado por:</strong> <span th:text="${administratorName}"></span>
  </p>

  <section class="bg-white rounded-lg shadow p-6 mt-6">
    <h2 class="text-xl font-bold mb-4">Itinerario</h2>
    <ol class="space-y-4" th:if="${!itineraryPlaces.isEmpty()}">
      <li class="flex gap-3" th:each="stop, it : ${itineraryPlaces}">
        <span class="w-7 h-7 shrink-0 rounded-full bg-gray-200 grid place-items-center font-bold"
              th:text="${it.count}">1</span>
        <div>
          <p class="font-semibold" th:text="${stop.name}">Lugar</p>
          <p class="text-xs text-gray-500" th:if="${stop.category != null}"
             th:text="${stop.category}">CATEGORY</p>
          <p class="text-sm text-gray-600" th:text="${stop.description}"></p>
          <p class="text-sm text-gray-500"
             th:if="${stop.visitDate != null or stop.visitTime != null}">
            <span th:if="${stop.visitDate != null}" th:text="${stop.visitDate}"></span>
            <span th:if="${stop.visitTime != null}" th:text="| ${stop.visitTime}|"></span>
          </p>
        </div>
      </li>
    </ol>
    <p class="text-gray-500" th:if="${itineraryPlaces.isEmpty()}">Este plan aun no tiene lugares.</p>
  </section>

  <!-- CTAs: join reutiliza el endpoint existente, clone lo implementa [CLO]. Siempre visibles
       bajo el titulo; sin sesion cada uno es un link al login con la vuelta al plan.
       Nunca se decide por #authentication: con anonimo ese objeto existe y seria siempre true. -->
  <div class="flex flex-wrap gap-3 mt-6">
    <form th:if="${isLogged and !isParticipant and !isPlanAdministrator}" method="post"
          th:action="@{/plans/join}" class="inline">
      <input type="hidden" name="shortCode" th:value="${shortCode}">
      <input type="hidden" th:name="${_csrf.parameterName}" th:value="${_csrf.token}">
      <button type="submit" class="bg-primary text-white px-4 py-2 rounded-md font-medium">
        Unirme al plan
      </button>
    </form>

    <form th:if="${isLogged and !isParticipant and !isPlanAdministrator}" method="post"
          th:action="@{/plans/{id}/clone(id=${plan.id})}" class="inline">
      <input type="hidden" th:name="${_csrf.parameterName}" th:value="${_csrf.token}">
      <button type="submit" class="border border-gray-800 text-gray-800 px-4 py-2 rounded-md font-medium">
        Clonar plan
      </button>
    </form>

    <a th:if="${!isLogged}"
       th:href="@{/auth/login(redirect=${'/plans/' + plan.id + '/public?intent=join'})}"
       class="bg-primary text-white px-4 py-2 rounded-md font-medium">Unirme al plan</a>
    <a th:if="${!isLogged}"
       th:href="@{/auth/login(redirect=${'/plans/' + plan.id + '/public?intent=clone'})}"
       class="bg-primary text-white px-4 py-2 rounded-md font-medium">Clonar plan</a>

    <a th:if="${isParticipant or isPlanAdministrator}" th:href="@{/plans/{id}(id=${plan.id})}"
       class="bg-gray-800 text-white px-4 py-2 rounded-md font-medium">Ver mi plan</a>
  </div>
</main>
</body>
</html>
```

> El form de clonar postea a `POST /plans/{id}/clone`, que [CLO] ya implemento. El ternario de
> AC-07 vive en el model (`isLogged`, calculado en el controller), no en Thymeleaf: con anonimo el
> `Authentication` existe como `AnonymousAuthenticationToken`, y `#authentication != null` seria
> siempre true.

### 5. Link desde el listado publico [PPV]

`pages/plans/public.html` es el destino de cada tarjeta de `14-PPV.md`. No se agregan links
adicionales al navbar en esta spec.

## Archivos a crear/modificar

| Archivo | Accion |
|---------|--------|
| `config/SecurityConfig.java` | Actualizar (matcher GET `/plans/*/public` → `permitAll`) |
| `domain/plan/PlanService.java` | Actualizar (`getPublicPlan(Long id)`) |
| `infrastructure/plan/PlanServiceImpl.java` | Actualizar (implementacion `readOnly`) |
| `presentation/plan/PlanController.java` | Actualizar (`@GetMapping("/{id}/public")`) |
| `templates/pages/plans/public.html` | Crear (vista read-only con base layout) |
| `presentation/plan/PlanControllerTest.java` | Actualizar (U-01..U-06) |
| `infrastructure/plan/PlanServiceImplTest.java` | Actualizar (U-07..U-10) |
| `integration/PlanControllerIntegrationTest.java` | Actualizar (I-01..I-07) |
| `integration/PlanPublicSecurityTest.java` | Crear (S-01..S-04) |
| `e2e/PublicPlanViewE2E.java` | Crear (E-01) |
