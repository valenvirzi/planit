# [CAL] Calificaciones de planes publicos

> Trello: https://trello.com/c/37QoApLq/25-com-comentarios-calificaciones-de-planes-públicos
> **Note:** This is an SDD proposal. Implementation may change based on team decisions.

## Objetivo

Un usuario logueado puede calificar un plan publico con un puntaje de 1 a 5 estrellas, y cualquier
visitante de la vista publica (`GET /plans/{id}/public`, ver [PVP]) ve el promedio y la cantidad de
calificaciones del plan. Las tarjetas del feed (`GET /for-you`, ver [PPV]) muestran el mismo
indicador.

**El alcance de esta card es solo la calificacion.** La card de Trello tambien menciona
comentarios, pero se decide implementarlos como una feature futura separada: nada de esta spec
(modelo, endpoints ni UI) anticipa comentarios, no hay columna `comment` "por si acaso". Cuando
entren comentarios, extienden el modelo; no reutilizan un stub.

## Pre-requisitos

- [PLN] completed (`Plan` con `isPublic`, `administrator`, `planPlaces`)
- [AUT] completed (cadena default de `SecurityConfig`, sesiones)
- [PVP] completed (`GET /plans/{id}/public` es `permitAll`; ahi vive el widget)
- [PPV] completed (`GET /for-you` y sus tarjetas; ahi vive el indicador)

## Decisiones / aclaraciones

- **La calificacion no es anonima, es de exhibicion privada.** Cada calificacion guarda la autoria
  interna (`user_id` FK + unique constraint `(plan_id, user_id)`), pero nadie ve *quien mas*
  califico ni con que puntaje individual: lo unico que sale al HTML es el agregado (promedio +
  cantidad). La autoria interna es la que permite que el usuario reconozca su propia calificacion:
  las estrellas de "Tu calificación" se rellenan hasta su puntaje, preseleccionado, siempre, en
  cualquier visita. Ese es el mecanismo de "ya califique este plan".
- **Quien califica**: cualquier usuario logueado, incluido el administrador del plan calificando su
  propia creacion.
- **Upsert**: recalificar reemplaza el puntaje anterior. Nunca hay dos filas por usuario y plan: la
  unique constraint es el guard real, el servicio hace find-or-create.
- **Feed ordenado por [TOP], no por esta card.** Las tarjetas muestran el indicador; el criterio de
  orden (calificacion bayesiana + participantes) vive en `17-TOP.md`. Esta card solo aporta el
  insumo y la exhibicion: no define pesos ni desempates. `16-CAL` AC-11 queda superado por
  `17-TOP.md` AC-01.

## Criterios de Aceptacion

| # | Criterio |
|---|----------|
| AC-01 | Un usuario logueado puede calificar un plan publico con un puntaje de 1 a 5 estrellas desde la vista publica del plan |
| AC-02 | La calificacion guarda la autoria del usuario, pero el HTML nunca expone quien califico ni su puntaje individual: solo el promedio y la cantidad |
| AC-03 | Con sesion, "Tu calificación" y "Promedio" son dos datos con su rotulo. Las estrellas de "Tu calificación" dicen solo el puntaje propio: rellenas hasta el, preseleccionado en el radio, en cualquier visita, y vacias mientras no haya votado. "Promedio" lleva una sola estrella, para no confundirse con ellas |
| AC-04 | Recalificar reemplaza la calificacion anterior del usuario: nunca hay dos calificaciones del mismo usuario sobre el mismo plan |
| AC-05 | Sin sesion las estrellas muestran el promedio y son un link a `/auth/login?redirect=` que conserva la vuelta a la vista del plan (soft gate); no hay form de voto |
| AC-06 | Solo planes publicos aceptan calificaciones: calificar un plan privado o un id inexistente responde exactamente igual que un id inexistente en la vista publica |
| AC-07 | La vista publica muestra el promedio con 1 decimal y coma ("4,5", tambien en los nombres accesibles) y la cantidad de calificaciones; sin calificaciones muestra "Todavia sin calificaciones" |
| AC-08 | La estrella vacia es un contorno y la llena es solida: se distinguen por la forma, y las dos miden al menos 3:1 contra el fondo en los dos temas. La fila del promedio (sin sesion y en las tarjetas) se llena en proporcion, no solo con estrellas enteras; la de "Tu calificación", hasta el puntaje propio |
| AC-09 | El widget de voto es claramente interactivo al hover: las estrellas se rellenan hasta la hovered (preview del voto) y toman un color mas fuerte, sin perder contraste; las del voto propio siguen llenas |
| AC-10 | Cada tarjeta de `/for-you` muestra el mismo indicador de estrellas junto al promedio y la cantidad |
| AC-11 | El orden del feed lo define [TOP] (`17-TOP.md`), no este widget: la card solo muestra el indicador de estrellas |
| AC-12 | Al borrar un plan se borran sus calificaciones; no quedan filas huerfanas |
| AC-13 | `POST /plans/{id}/ratings` exige sesion: un POST anonimo redirige a login y `GET /plans/*/public` sigue `permitAll` sin cambios |
| AC-14 | Con mouse o dedo, tocar una estrella vota en un paso. Con teclado (o cualquier activacion directa del radio) elegir y votar son dos pasos: las flechas recorren las estrellas en el orden en que se ven (derecha suma una) sin enviar nada, y el boton "Calificar", que aparece cuando la eleccion difiere del voto guardado, o Enter sobre el radio, la confirman. Cada radio se anuncia con su cantidad de estrellas y muestra el foco con el anillo del resto del sitio. Enter sobre el puntaje ya guardado y el doble click no envian un voto de mas |
| AC-15 | Votar confirma lo guardado debajo de las estrellas: "Guardamos tu calificación: 4 estrellas." o, si cambio, "Cambiaste tu calificación a 3 estrellas.". La pagina vuelve ahi con el foco puesto, y un lector de pantalla lo anuncia. Funciona igual sin JavaScript y aparece una sola vez |

## Escenarios de Test

### Tests Unitarios (`infrastructure/rating/PlanRatingServiceImplTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-01 | `rate()` con plan publico y usuario nuevo crea la calificacion | AC-01 |
| U-02 | `rate()` con calificacion existente del mismo usuario reemplaza el puntaje (un solo save, una sola fila) | AC-04 |
| U-03 | `rate()` con score fuera de 1..5 lanza `IllegalArgumentException` | AC-01 |
| U-04 | `rate()` con plan privado lanza `PlanNotFoundException` | AC-06 |
| U-05 | `rate()` con id inexistente lanza `PlanNotFoundException` | AC-06 |
| U-06 | `rate()` no depende de la autoria: el administrador del plan puede calificar su propio plan | Decisiones |
| U-07 | `getSummary(planId)` devuelve promedio y cantidad correctos | AC-07 |
| U-08 | `getSummary()` con cero calificaciones devuelve count 0 y promedio null | AC-07 |
| U-09 | `getMyRating()` devuelve el puntaje propio o null si no califico | AC-03 |

### Tests Unitarios (`presentation/plan/PlanControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-10 | `showPublicPlan()` expone `ratingAverage` (1 decimal), `ratingCount` y `myRating` en el model | AC-02, AC-03, AC-07 |
| U-11 | `ratePlan()` con email de sesion llama al servicio con ese email y redirige a `/plans/{id}/public` | AC-01 |
| U-12 | `ratePlan()` confirma el voto nuevo, el cambiado y el repetido, con "1 estrella" en singular; un puntaje invalido no confirma nada | AC-15 |

### Tests de Integracion (`integration/PlanControllerIntegrationTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-01 | `POST /plans/{id}/ratings` con sesion y score valido → 302 a `/plans/{id}/public`; la vista muestra el promedio y la cantidad actualizados | AC-01, AC-07 |
| I-02 | Segundo `POST /plans/{id}/ratings` del mismo usuario con otro score → la cantidad sigue 1 y el promedio refleja el nuevo valor (reemplazo, no suma) | AC-04 |
| I-03 | `POST /plans/{id}/ratings` anonimo → 302 a login (exige sesion) | AC-05, AC-13 |
| I-04 | `POST /plans/{id}/ratings` sobre un plan privado → misma respuesta que un id inexistente | AC-06 |
| I-05 | La vista publica nunca renderiza emails ni ids de calificadores | AC-02 |
| I-06 | El indicador de la vista publica y de cada tarjeta de `/for-you` usa la capa de relleno proporcional al promedio, que se escribe con coma | AC-07, AC-08, AC-10 |
| I-07 | El widget con sesion tiene los 5 radios de score con el propio preseleccionado, en orden 1..5, con su nombre accesible y el boton "Calificar" | AC-03, AC-09, AC-14 |
| I-08 | La vista trae la confirmacion en el HTML despues de votar y de cambiar el voto, y no en la visita siguiente | AC-15 |

### Tests de Seguridad (`integration/PlanPublicSecurityTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| S-01 | `GET /plans/{id}/public` anonimo sigue 200 (regression guard del matcher `permitAll`) | AC-13 |
| S-02 | `POST /plans/{id}/ratings` anonimo → redirige a login | AC-13 |
| S-03 | La vista publica y el feed no filtran identidades de calificadores (ni emails ni ids de usuario) | AC-02 |

### E2E (minimos)

| # | Test | Flujo | AC que cubre |
|---|------|-------|-------------|
| E-01 | `RatingE2E` | Anonimo ve el promedio de un plan publico (fila unica al 80%, sin widget de voto) → login → sus estrellas estan vacias → vota 5 con un click → el radio queda preseleccionado, lo confirma y el promedio se actualiza → cambia a 4: lo confirma y la cantidad no crece → el mouse sobre la segunda estrella no vacia las del voto | AC-01, AC-03, AC-04, AC-07, AC-08, AC-09 |
| E-02 | `RatingE2E` | Con teclado: Espacio y flechas eligen 3 estrellas, con el anillo de foco en la ultima, sin ningun POST y la recarga vuelve sin voto → elegir 2, Tab y Enter sobre "Calificar" manda un solo voto → Enter sobre la guardada no manda nada → flecha y Enter la cambia | AC-04, AC-14 |
| E-03 | `RatingE2E` | Doble click en una estrella: un solo voto. Tocar la guardada no la repite. En un telefono, un toque vota | AC-01, AC-14 |
| E-04 | `RatingE2E` | Sin JavaScript y en un telefono: elegir, "Calificar" y la confirmacion queda a la vista | AC-15 |

## Notas / decisiones de diseño

- **Autoria interna, exhibicion privada.** La unica manera robusta de que el usuario sepa "ya
  califique" es que la calificacion este atada a su cuenta: `user_id` + unique
  `(plan_id, user_id)`. El anonimato real (sin autoria) haria imposible el upsert y el estado "ya
  vote". Lo privado es la *exhibicion*: el HTML muestra agregados, nunca individuos (S-03).
- **Indicador proporcional con dos capas.** La fila de estrellas se pinta dos veces: una capa base
  de estrellas vacias (contorno) y encima una capa de estrellas llenas clipada con
  `overflow: hidden` y `width: (promedio / 5 * 100)%`. Sin glifos de media estrella, sin JS, y
  funciona para cualquier promedio (3.5 → 70% de la capa llena visible). Accesible con
  `aria-label="X de 5, N calificaciones"`.
- **El widget con sesion es una fila de radios estilizados.** Cinco `<input type="radio"
  name="score">` con `@{/plans/{id}/ratings}` + `_csrf` oculto: un form postear comun, igual que
  join/clone. La fila es solo del voto propio: el promedio va aparte, con su rotulo, el numero y una
  estrella. Cuando la misma fila pintaba el promedio hasta que la persona votaba, un "3,0 · 1
  calificación" al lado de las estrellas no decia de quien era cada dato. El radio `:checked` (via
  `:has`) rellena la fila hasta el puntaje propio. El DOM va en el orden que se ve (1..5) y
  `:has(~ ...)` rellena hasta la estrella hover/selected (AC-09, sin JS): el orden inverso con
  `flex-row-reverse` daba vuelta las flechas y la cuenta del lector de pantalla. Sin JS, el boton
  "Calificar" esta siempre.
- **La confirmacion va en la pagina y no en un toast (AC-15).** El voto recarga la vista, asi que el
  mensaje sale en el HTML y el redirect apunta a su ancla (`#rating-saved`): el navegador baja hasta
  ahi y le da el foco sin JavaScript. Con JavaScript, `plans-public.js` lo repite cuando la pagina se
  hace visible, porque el navegador puede haber buscado el ancla antes.
- **Elegir no es votar cuando se usa el teclado (AC-14).** En un grupo de radios la flecha cambia la
  seleccion, asi que el `change` no distingue a quien ya decidio de quien esta recorriendo. Lo que
  los distingue es donde cae el click: el del mouse o el dedo, en la etiqueta (el radio esta
  escondido); el del teclado y los lectores de pantalla, en el radio. Solo el primero envia. El
  envio pasa siempre por el boton, o sea que siempre dispara `submit`.
- **Anonimo: indicador envuelto en link al login.** Mismo patron que los CTAs de [PVP]: mismas
  estrellas, mismo relleno, pero el click lleva a `/auth/login?redirect=` con la vuelta a la vista.
  Un POST anonimo se perderia en el redirect al login (por eso el widget de voto solo existe con
  sesion).
- **Sin `@OneToMany ratings` en `Plan`.** Las calificaciones se consultan por agregados
  (`planId → avg, count`), nunca recorriendo la coleccion: agregar la coleccion a `Plan` pesaria en
  cada query de plan (la relacion es EAGER en este proyecto) por un dato que casi nunca se usa
  entero. El borrado en cascada se hace con `deleteAllByPlanId` en `deleteOwnedPlan`, no con
  cascada de coleccion (AC-12).
- **No hay N+1 en el feed.** Una sola query agrupada `planId → (avg, count)` alimenta todas las
  tarjetas; el `ForYouController` junta esa mapa con los planes al armar las cards.
- **El administrador puede calificar su propio plan.** La card no pone restricciones y el dueño es
  usuario igual que cualquiera; un "no te auto-califiques" seria una regla de producto nueva,
  fuera de alcance.

## TODOs futuros (fuera de alcance de esta card)

- **Comentarios en planes publicos**: feature propia, card nueva. El modelo de calificaciones no
  la anticipa.
- **"Mis calificaciones" en el perfil**: una seccion del perfil del usuario con todas las
  calificaciones que hizo, para reconocer de un vistazo los planes que ya califico. **Entregado por
  `[MYRAT]` (`26-MYRAT.md`)**: `PlanRatingRepository.findByUserEmail` +
  `PlanRatingService.getRatingsByUser` alimentan la seccion `#my-ratings` del perfil propio.

## Archivos a crear/modificar

| Archivo | Accion |
|---------|--------|
| `domain/rating/PlanRating.java` | Crear (entidad, unique `(plan_id, user_id)`) |
| `domain/rating/PlanRatingRepository.java` | Crear (interface de dominio) |
| `infrastructure/rating/JpaPlanRatingRepository.java` | Crear (Spring Data + query de agregados) |
| `infrastructure/rating/PlanRatingRepositoryImpl.java` | Crear (delegacion) |
| `infrastructure/plan/PlanServiceImpl.java` | Actualizar (`deleteOwnedPlan` borra calificaciones) |
| `domain/rating/PlanRatingService.java` | Crear (interface) |
| `infrastructure/rating/PlanRatingServiceImpl.java` | Crear (upsert + summary) |
| `presentation/plan/RatingRequest.java` | Crear (DTO `score` 1–5) |
| `presentation/plan/PlanController.java` | Actualizar (`POST /{id}/ratings`, model de la vista publica) |
| `presentation/plan/PlanFeedCards.java` | Actualizar (avg/count en `Card` y `planCard`) |
| `presentation/plan/ForYouController.java` | Actualizar (pasa summaries) |
| `templates/pages/plans/public.html` | Actualizar (indicador + widget) |
| `templates/pages/plans/public-list.html` | Actualizar (indicador en tarjetas) |
| `infrastructure/rating/PlanRatingServiceImplTest.java` | Crear (U-01..U-09) |
| `presentation/plan/PlanControllerTest.java` | Actualizar (U-10, U-11) |
| `integration/PlanControllerIntegrationTest.java` | Actualizar (I-01..I-07) |
| `integration/PlanPublicSecurityTest.java` | Actualizar (S-01..S-03) |
| `e2e/RatingE2E.java` | Crear (E-01) |
