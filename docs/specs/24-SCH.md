# [SCH] Programación del itinerario

> Trello: pendiente de crear la card (el número de spec se ajusta cuando exista)
> **Note:** This is an SDD proposal. Implementation may change based on team decisions.

## Objetivo

El creador de planes pide **una sola fecha y una hora de inicio**, y el sistema calcula
el horario de cada parada a partir de la duración de cada lugar, el traslado entre paradas
y una ventana diaria. El usuario nunca carga una hora por parada en el camino feliz: solo
puede ajustarla cuando quiere fijar algo.

Un plan puede durar varios días sin límite. Cuando el itinerario no entra en la ventana
del día, continúa solo en el día siguiente.

## Problema actual

El flujo de hoy pide datos de calendario en tres lugares distintos y ninguno manda:

| # | Problema | Dónde |
|---|----------|-------|
| P-1 | Al crear, el paso 2 ordena con ↑/↓ pero el servidor reordena por `visitTime` al guardar: el orden manual se descarta | `list.html:440-447`, `PlanController.toPlanOrderedByVisitTime` |
| P-2 | En el detalle la regla es la opuesta: el drag & drop manda y las horas no se tocan | `plans-detail.js:287-302` |
| P-3 | Cada parada arranca con la hora vacía y sin default: N paradas = N decisiones, todas opcionales | `places-list.js:210-212` |
| P-4 | `eventTime` se muestra y se edita pero nunca se pide al crear: todo plan nace con "Sin hora" | `detail.html:313-316`, `list.html:413-417` |
| P-5 | La fecha del plan y la de las paradas divergen en silencio; cambiar la fecha del plan no mueve ninguna parada | `PlanController.toPlan:507-532` |
| P-6 | Un editor puede agregar, quitar y reordenar paradas pero no ponerles hora | `detail.html:470` vs `canEditPlan` |
| P-7 | El seeder crea las paradas sin hora ni fecha: todos los planes de demo muestran "Horario por definir" | `PublicPlanDataSeeder.java:317-321` |
| P-8 | No existe el concepto de duración en el modelo: solo se puede expresar "cuándo llego", nunca "cuánto me quedo" | `Place.java`, `PlanPlace.java:34-44` |

## Decisiones de diseño

Estas decisiones están tomadas y son las que la implementación debe respetar.

| # | Decisión | Motivo |
|---|----------|--------|
| D-1 | Una fecha (Día 1) y una hora de inicio por plan; el fin de día es el default fijo 23:00, sin input editable | Es el único calendario que el usuario tipea |
| D-2 | Las horas de las paradas son **derivadas** y se persisten en `visitDate`/`visitTime` | La vista pública, el listado y el clon siguen leyendo lo mismo |
| D-3 | La duración efectiva es una cascada: override de la visita → duración del lugar → default por categoría | El camino feliz no pide nada nuevo por parada |
| D-4 | El orden del itinerario es el orden de las paradas; las horas lo siguen | Elimina P-1/P-2: una sola regla en creación y edición |
| D-5 | El traslado se estima por distancia y modo de transporte; solo el override manual por tramo (`PlanPlace.travelMinutesToNext`) se persiste, los tramos calculados siguen derivándose | Reordenar es determinista: el override es una excepción visible, no estado oculto |
| D-6 | Un pin explícito de hora (y opcionalmente de día) corta la cadena | Es el escape hatch manual, y es visible |
| D-7 | El backfill deriva todo y descarta las horas viejas cargadas a mano | No hay usuarios reales; respetarlas produce itinerarios mixtos y peores |
| D-8 | El plan es multi-día sin límite, con rollover por ventana diaria | Sin ventana, un viaje largo termina a las 03:00 |

## Modelo de datos

Cuatro columnas nuevas, todas aditivas. El proyecto usa `hbm2ddl.auto=update` sin
migraciones (`JpaConfig.java:40`, `docs/setup.md:85`), así que se crean solas.

| Campo | Tabla | Tipo | Rol |
|-------|-------|------|-----|
| `Place.defaultDurationMinutes` | `places` | `Integer` nullable | Duración típica del lugar en el catálogo |
| `PlanPlace.durationMinutes` | `plan_places` | `Integer` nullable | Override de esta visita |
| `PlanPlace.transportModeToNext` | `plan_places` | `TransportMode` nullable | Override del tramo hacia la parada siguiente |
| `PlanPlace.travelMinutesToNext` | `plan_places` | `Integer` nullable | Override de minutos del tramo hacia la parada siguiente; `null` = calculado |
| `Plan.transportMode` | `plans` | `TransportMode` no nulo, default `WALK` | Modo por defecto del plan |
| `Plan.dayEndTime` | `plans` | `LocalTime` no nulo, default `23:00` | Fin de la ventana diaria |
| `PlanSettings.autoSchedule` | `plans` | `boolean` default `true` | Si reordenar recalcula las horas |

`Plan.eventTime` (ya existe) pasa a significar **hora de inicio de cada día**.
`PlanPlace.visitDate` y `PlanPlace.visitTime` pasan a estar **siempre poblados** por la derivación.

`TransportMode` es un enum nuevo: `WALK`, `BIKE`, `BUS`, `CAR`.

Duración por categoría, último fallback de la cascada:

| Categoría | Minutos | Categoría | Minutos |
|-----------|---------|-----------|---------|
| RESTAURANT | 90 | PARK | 60 |
| BAR | 60 | SHOPPING | 60 |
| CAFE | 45 | NIGHTLIFE | 120 |
| MUSEUM | 90 | CULTURE | 90 |
| SPORT | 90 | OTHER | 60 |

## Algoritmo de derivación

Función pura, sin acceso a repositorios: recibe el plan y las paradas ya ordenadas, y
devuelve fecha y hora por parada. Es la única fuente de verdad del horario.

```
día    = plan.eventDate            // Día 1
cursor = plan.eventTime            // inicio de la ventana

para cada parada en orden:
    dur = parada.durationMinutes
       ?? parada.place.defaultDurationMinutes
       ?? CATEGORY_DEFAULT[parada.place.category]

    si parada tiene hora fijada:
        si tiene día fijado: día = parada.pinnedDate
        cursor = parada.pinnedTime
    si no, si cursor + dur > plan.dayEndTime:
        día    = día + 1
        cursor = plan.eventTime

    parada.visitDate = día
    parada.visitTime = cursor
    cursor = cursor + dur + gap(parada, siguiente)   // la última no suma gap
```

Reglas de borde, todas obligatorias:

| Caso | Comportamiento |
|------|----------------|
| Pin de hora sin día | Usa el día que la cadena ya tenía |
| Pin de día sin hora | Reinicia ese día en `plan.eventTime` |
| Duración sola mayor que la ventana | Se deja desbordar, nunca se itera |
| Gap que cruza `dayEndTime` | La parada siguiente rueda al día siguiente |
| Última parada | No suma gap |
| Parada sin coordenadas | Gap de fallback de 15 min |
| Plan sin fecha | Sin derivación (la fecha pasa a ser obligatoria) |

## Traslado

```
distancia_calle = haversine(a, b) × 1.3          // calle vs línea recta
gap = clamp( round5(distancia_calle / velocidad × 60), 5, 90 )
```

Velocidades efectivas, que ya incluyen espera y estacionamiento para no sobre-prometer:

| Modo | Velocidad | Nota |
|------|-----------|------|
| A pie | 4.5 km/h | |
| Bicicleta | 14 km/h | |
| Colectivo | 16 km/h | espera incluida |
| Auto | 22 km/h | estacionar incluido |

Si el tramo tiene `travelMinutesToNext` cargado, se usa ese valor tal cual (piso de 1
minuto, sin tope de 90) y la fórmula no corre; el clamp 5-90 solo aplica a los tramos
calculados.

En la UI se presenta siempre como una estimación: "Traslado estimado" en el creador y "Unos 55 min
a pie" en el recorrido del detalle, donde un valor fijado a mano va sin el "Unos". No es ruteo real
y no debe presentarse como tal.

## Resumen del itinerario

Sobre la misma derivación, el plan expone un resumen de lectura rápida junto a los
chips de fecha/hora del header en el detalle, y debajo de la fecha en la vista pública:

```
5 paradas · 6 h 20 min · 12,4 km
```

| Componente | Definición |
|------------|------------|
| Paradas | Cantidad de paradas del itinerario ("1 parada" en singular) |
| Tiempo total | Suma de duraciones efectivas + minutos de traslado de cada tramo (la última parada no suma traslado). Formato "6 h 20 min"; "45 min" bajo la hora; "2 h" exacto |
| Distancia | Suma de distancia de calle por tramo (haversine × 1.3), formato "12,4 km" con coma decimal |

Reglas:

- Se computa en el dominio sobre la misma cascada y los mismos tramos que la derivación
  (no es una segunda fuente de verdad); vive en `PlanItinerarySummary` y llega al modelo
  como `itinerarySummary`.
- Llega **server-rendered** a las dos páginas. En el detalle se recalcula en el navegador al
  agregar, quitar, reordenar o arrastrar paradas y al cambiar un horario, con
  `itineraryHeadline()` de `lib/plan-schedule.js`: mismo factor de calle, mismo redondeo y mismo
  formato, así que el detalle y la vista compartida dicen siempre lo mismo.
- Un plan sin paradas no muestra el chip.
- Si algún tramo no tiene coordenadas en ambos extremos, se omite la distancia sin ocultar
  el chip (no se inventa geodesia).

## UX por pantalla

### Creación (`/explore`, panel de 3 pasos)

- **Paso 1**: nombre, descripción, **fecha (obligatoria, `min=hoy`)** y **hora de inicio**
  (default 10:00). La hora es opcional: si se borra, el paso 2 y el mapa muestran las mismas
  paradas con "Horario por definir", y el plan se crea con ellas. No pide fin de día: la ventana cierra siempre a las 23:00.
- **Paso 2**: cada parada muestra un chip con el rango calculado y la duración; los
  tramos entre paradas se editan en UNA sola línea: el selector de modo junto al input
  de minutos, cuyo placeholder muestra el default calculado (vacío = calculado por el
  servidor). Sin rótulo propio ni hint adicional. La lista se agrupa por día derivado.
  El pie muestra el total.

```
Día 1 · sáb 24/10
┌──────────────────────────────────────────────────────┐
│ 1  Café Tortoni     [Café]    10:00 – 10:45   ↑↓ ×   │
│      modo ▾  [12 min]                                │
│ 2  MALBA            [Museo]   10:57 – 12:27   ↑↓ ×   │
└──────────────────────────────────────────────────────┘
Día 2 · dom 25/10
┌──────────────────────────────────────────────────────┐
│ 3  Tigre            [Parque]  10:00 – 11:00   ↑↓ ×   │
└──────────────────────────────────────────────────────┘
3 paradas · 2 días · 3 h 15 min en lugares
```

- El separador de día se oculta cuando el plan entra en un solo día.

### Detalle (`/plans/{id}`)

- Mismos chips y agrupación por día en la lista del itinerario.
- La fecha por parada se muestra solo cuando difiere de `plan.eventDate`.
- Reordenar recalcula los horarios cuando `autoSchedule` está activo.
- Entre dos paradas del mismo día, al lado de la línea punteada, el modo y los minutos del tramo. La
  ficha del plan muestra el modo por defecto.
- El diálogo "Ver más" edita día, hora, duración, nota y, salvo en la última parada, el modo y los
  minutos del tramo. La hora de la fila es un botón que lo abre en ese campo.
- Un horario que no se puede cumplir se guarda igual y se avisa en la fila y en el diálogo: elegirlo
  puede ser el primer paso de un cambio más grande.
- Quitar una parada es de un toque, sin preguntar, porque se puede deshacer.
- "Editar plan" pide fecha y hora de inicio; el fin de día es el default fijo 23:00.
- Se corrige el permiso: el editor de horario usa `canEditPlan`, no `isPlanAdministrator`.

### ABM de lugares

- Campo "Duración típica" en `place-form.html`, junto a Opening Hours.
- `EditPlaceRequest` pasa de 11 a 12 campos: hay que actualizar el `NOPMD` existente,
  no silenciarlo. `PlaceAdminController.formFromQuery` mapea campo por campo y necesita
  la línea nueva.

### Vista pública

- Cada parada muestra rango horario y, si corresponde, el día.

## Criterios de Aceptacion

| # | Criterio |
|---|----------|
| AC-01 | Al crear un plan se pide una única fecha y una hora de inicio; el cierre de la jornada es el default fijo 23:00, sin input editable |
| AC-02 | La fecha del plan es obligatoria: sin fecha no se crea el plan |
| AC-03 | Cada parada del itinerario muestra un rango horario calculado (inicio–fin) |
| AC-04 | El horario se recalcula al agregar, quitar o reordenar paradas, al cambiar una duración y al cambiar la hora de inicio |
| AC-05 | La duración efectiva de una parada es: override de la visita, si no la del lugar, si no la de su categoría. La que se carga a mano va de 5 minutos a 24 horas (1440): fuera de eso se avisa en el campo y el servidor la rechaza con el motivo, también desde el admin. La del lugar se topea en 1440. Una duración guardada de antes fuera de esos límites no impide abrir el plan ni editar otros datos de la parada |
| AC-06 | El usuario puede fijar manualmente la hora, y opcionalmente el día, de una parada; las siguientes se recalculan desde ese pin. "Quitar horario fijo", que aparece solo en una parada fijada, la vuelve al horario calculado de una vez y dice cómo quedó; vaciar los dos campos, en cualquier orden, hace lo mismo. Con uno solo vacío, el campo pasa a mostrar lo calculado, igual que la fila |
| AC-07 | Una parada fijada manualmente se distingue visualmente de una derivada |
| AC-08 | Un itinerario que no entra en la ventana diaria continúa en el día siguiente |
| AC-09 | El itinerario se agrupa por día y el separador se omite cuando el plan dura un solo día |
| AC-10 | El plan tiene un modo de transporte por defecto y cada tramo puede sobrescribirlo |
| AC-11 | El traslado se estima por distancia y modo, se rotula como estimación y queda entre 5 y 90 minutos; un valor fijo cargado por el usuario se usa tal cual con piso de 1 minuto |
| AC-12 | El orden del itinerario es el orden de las paradas; las horas lo siguen y crear un plan ya no reordena por hora |
| AC-13 | Cambiar la fecha del plan corre el Día 1 y recalcula todas las fechas derivadas. Las paradas con día fijado se corren los mismos días, en el mismo guardado y sin perder hora, orden, duración ni nota, y la confirmación lo dice: "Las 2 paradas con horario fijo pasaron al 13/02.", o cuántos días se corrieron si ocupan varios. Volver a la fecha anterior deja todo como estaba. Si el plan no tenía fecha, o se cambia otro dato, no se corre nada (#71) |
| AC-14 | El resumen del plan muestra la hora de inicio real; un plan creado sin ella muestra "Sin hora" |
| AC-15 | Un editor puede editar duración, fecha y hora de una parada igual que el dueño |
| AC-16 | El ABM de lugares permite editar la duración típica del lugar |
| AC-17 | El backfill deja todos los planes existentes y los del seeder con horario derivado: ninguno con fecha y hora de inicio queda con paradas en "Horario por definir" |
| AC-18 | La vista pública muestra el rango horario y el día de cada parada |
| AC-19 | Los formatos de fecha y el copy están en español y son consistentes entre creación, detalle y vista pública; la vista pública y las tarjetas de plan escriben la fecha en palabras (13-PVP, AC-01) |
| AC-20 | Un plan existente que se edita conserva sus paradas, descripciones y orden |
| AC-21 | El header del detalle muestra el chip de resumen: cantidad de paradas, tiempo total (duraciones + traslados) y distancia de calle |
| AC-22 | La vista pública muestra el mismo chip de resumen |
| AC-23 | Un plan sin paradas no muestra el chip; un tramo sin coordenadas en algún extremo omite la distancia sin ocultar el chip |
| AC-24 | La hora de inicio es opcional al crear: sin ella las paradas se ven, conservan orden y notas y se guardan, con "Horario por definir" en lugar del rango |
| AC-25 | El resumen que recalcula el detalle es idéntico al de la vista compartida, también durante el arrastre y con traslados fijados a mano |
| AC-26 | En la ficha de una parada los campos siguen habilitados mientras se guarda: cada cambio espera su turno y sale con lo que dejó el anterior, también si ese falló; la respuesta no pisa lo que se está escribiendo. La ficha se guarda sola y lo dice: "Guardando…" y "Guardado", que se anuncia cuando se asienta y no en cada tecla. **Lo que no se guardó no se pierde sin avisar** (#81): queda escrito en su campo, con el motivo al lado y "Reintentar", también al cerrar y volver a abrir la ficha; mientras tanto el aviso se lee en la fila, desde donde se reintenta o, si el valor no sirve, se va a corregirlo, y salir de la página pregunta antes. Con la sesión vencida, lo escrito vuelve a su campo después de entrar de nuevo por el link del aviso, sin guardar y con "Reintentar": solo en esa pestaña y para la misma cuenta, y cerrar sesión lo borra (las reglas de 08-AUT AC-24). Si otra persona quitó la parada, el aviso devuelve la nota escrita. La ficha se abre en el acto con lo que ya está en la página, también con un guardado en viaje, y después consulta si hubo cambios: si no puede, lo dice. Con dos "Ver más" seguidos queda la última parada pedida. El nombre de un plan sorpresa se comporta igual |
| AC-27 | El recorrido del detalle muestra, entre dos paradas del mismo día, el modo y los minutos del tramo, los mismos que usa el horario y la hoja impresa. La ficha del plan muestra el modo por defecto. El costo estimado cobra cada tramo con su modo y, si no tiene, con el del plan |
| AC-28 | Una parada que empieza antes de que termine una anterior, o fijada antes de la fecha del plan, se guarda y muestra un aviso con el motivo y el nombre de la otra parada, para quien edita y para quien solo mira. El aviso se anuncia, no repite el de una parada calculada a partir de otra ya avisada y desaparece al arreglarlo. La vista pública y las hojas impresas marcan la superposición con esta misma regla (13-PVP AC-22). El campo Día tiene como mínimo la fecha del plan |
| AC-29 | Quien puede editar el plan cambia la nota de una parada (hasta 255 caracteres, como al crearlo; vacía la borra) y el modo de cada tramo, con "Según el plan" como opción. El campo de la nota dice que solo la leen quienes participan del plan; la vista pública no la muestra. El `PUT` sin nota conserva la que está |
| AC-30 | Quitar una parada ofrece "Deshacer" en el aviso: vuelve a su lugar con el horario fijado, la duración, la nota y el tramo que tenía, también después de varias bajas, en cualquier orden y si el plan pasa otra vez por ese lugar. Si mientras tanto alguien lo volvió a agregar, no se repite: el aviso dice que ya está en el recorrido. Con teclado el foco pasa a "Deshacer" y vuelve a la parada. Si falla, el aviso lo dice y ofrece reintentar |

## Escenarios de Test

### Tests Unitarios (`infrastructure/plan/PlanScheduleCalculatorTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-01 | Tres paradas en un día se encadenan con duración y traslado | AC-03, AC-11 |
| U-02 | La duración del lugar gana sobre el default de categoría | AC-05 |
| U-03 | El override de la visita gana sobre la duración del lugar | AC-05 |
| U-04 | Un pin de hora recalcula solo las paradas siguientes | AC-06 |
| U-05 | Un pin de día sin hora reinicia ese día en la hora de inicio | AC-06, AC-08 |
| U-06 | Una parada que no entra en la ventana rueda al día siguiente | AC-08 |
| U-07 | Una parada de duración mayor que la ventana desborda sin iterar | AC-08 |
| U-08 | El gap se calcula por modo y queda entre 5 y 90 minutos | AC-10, AC-11 |
| U-09 | Sin coordenadas se usa el gap de fallback | AC-11 |
| U-10 | La última parada no suma traslado | AC-03 |
| U-11 | Un plan de un solo día no genera separador de día | AC-09 |
| U-23 | El traslado fijo gana sobre la distancia y no se conea en 90 | AC-11 |
| U-24 | El traslado fijo tiene piso de 1 minuto y no necesita coordenadas | AC-11 |
| U-25 | El resumen suma duraciones efectivas y traslados de los tramos; la última parada no suma traslado | AC-21 |
| U-26 | El resumen replica la cascada de duración de la derivación | AC-21 |
| U-27 | Un tramo con traslado fijo y sin coordenadas omite la distancia | AC-23 |
| U-28 | La distancia usa el mismo factor de calle que el estimador de traslado | AC-21 |
| U-29 | Una sola parada y un itinerario vacío no producen errores | AC-23 |
| U-30 | El formateo del resumen es español: "6 h 20 min", "45 min", "12,4 km", "1 parada" | AC-21, AC-19 |
| U-31 | `PlanScheduleMirrorTest`: `lib/plan-schedule.js` usa el mismo factor de calle, radio, límites, velocidades y duraciones por categoría que la calculadora | AC-05, AC-25 |
| U-32 | `PlanPlaceServiceImplTest`: una duración fuera de 5 a 1440 minutos se rechaza sin tocar la parada; los dos extremos se guardan; editar otro dato conserva una duración vieja fuera de rango; la típica del lugar se topea | AC-05 |
| U-33 | `PlanPlaceServiceImplTest`: la nota se guarda, en blanco se borra y sin enviarla queda la que estaba | AC-29 |
| U-34 | `PlanPlaceServiceImplTest`: restaurar una parada la devuelve a su posición con todo lo que tenía, corre las siguientes, ajusta una posición que ya no existe y rechaza sin escribir | AC-30 |
| U-35 | `PlaceCostEstimatorTest`: el tramo sin modo propio cuesta lo del modo del plan | AC-27 |
| U-36 | `PlanTest` y `PlanServiceImplTest`: las paradas fijadas se corren lo mismo que el plan, hacia adelante y hacia atrás; sin fecha antes o después, o sin cambiarla, quedan donde estaban | AC-13 |
| U-37 | `PlanDateMoveNoticeTest`: el aviso para una parada, varias el mismo día, varias en distintos días y con cambio de año, sea entre las fechas nuevas o respecto de las anteriores | AC-13 |

### Tests de Integracion (`integration/PlanControllerIntegrationTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-01 | `POST /plans` con fecha, hora de inicio y paradas persiste el horario derivado | AC-01, AC-03 |
| I-02 | `POST /plans` sin fecha no crea el plan | AC-02 |
| I-03 | `POST /plans` respeta el orden enviado y no reordena por hora | AC-12 |
| I-04 | `PUT /plans/{id}` con nueva fecha corre las fechas de las paradas | AC-13 |
| I-05 | `POST /api/plans/{id}/places` calcula el horario de la parada nueva | AC-03 |
| I-06 | `POST /api/plans/{id}/places/reorder` recalcula con `autoSchedule` activo | AC-04 |
| I-07 | `PUT /api/plans/{id}/places/{id}` con pin recalcula las siguientes | AC-06 |
| I-08 | Un editor puede editar el horario de una parada | AC-15 |
| I-09 | El resumen del plan muestra la hora de inicio persistida | AC-14 |
| I-13 | `POST /plans` acepta `travelMinutesToNext` por tramo y lo persiste | AC-11 |
| I-14 | El header del detalle renderiza el chip de resumen con los totales | AC-21 |
| I-15 | La vista pública renderiza el mismo chip de resumen | AC-22 |
| I-16 | Un plan sin paradas no muestra el chip de resumen | AC-23 |
| I-17 | `POST /plans` con la hora de inicio vacía crea el plan con sus paradas en orden y sin horario | AC-24 |
| I-18 | El detalle entrega al navegador los minutos de traslado fijados a mano | AC-25 |
| I-19 | `PlanPlaceRestControllerTest`: `PUT` con -20 o 3000 minutos responde 400 con el motivo y no escribe | AC-05 |
| I-20 | `PlanPlaceRestControllerTest`: una nota de 255 caracteres se guarda, una de 256 responde 400 con el motivo | AC-29 |
| I-21 | `PlanPlaceRestControllerTest` y `PlanPlaceSecurityTest`: `POST /restore` devuelve la parada entera a su lugar, con datos inválidos no escribe y en un plan ajeno responde 404 | AC-30 |
| I-22 | El detalle muestra el modo del plan y quien no edita no recibe el botón de la hora ni el editor | AC-15, AC-27 |
| I-24 | `POST /plans/{id}` con otra fecha corre las paradas fijadas y lo dice; volver a la fecha anterior las restaura. Lo mismo desde el panel (`PlanAdminControllerIntegrationTest`) | AC-13 |

### Tests de Integracion (`infrastructure/plan/PlanScheduleBackfillTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-10 | El backfill completa duraciones y recalcula un plan existente | AC-17 |
| I-11 | Una segunda corrida no modifica nada (idempotente) | AC-17 |
| I-12 | El seeder deja los planes de demo con horario derivado (`DemoShowcaseSeederTest`: todas las paradas de los dos planes) | AC-17 |
| I-23 | Un plan con fecha, hora y duraciones cargadas pero sin horarios queda derivado; una segunda corrida no hace nada, tampoco en un plan sin hora | AC-17 |

### E2E (minimos)

| # | Test | Flujo | AC que cubre |
|---|------|-------|-------------|
| E-01 | `PlanScheduleE2E` | Crear plan con 3 paradas, ver chips calculados, reordenar y ver el recalculo | AC-01, AC-03, AC-04, AC-12 |
| E-02 | `PlanWizardE2E` (E01 a E03) | Crear sin hora de inicio y llegar al detalle con las paradas; hora inválida marcada en su paso; borrar la hora con paradas ya cargadas | AC-14, AC-24 |
| E-03 | `PlanDetailMapE2E.elResumenDelDetalleDiceLoMismoQueLaVistaCompartida` | Fijar un traslado, arrastrar una parada y soltarla: el resumen del detalle es el de la vista compartida en cada paso | AC-25 |
| E-04 | `PlanPlaceDetailE2E.anImpossibleVisitDurationIsExplainedAndNotSaved` | Cargar -20, 3000, 4 y 1441: el campo explica el límite, conserva lo escrito y nada viaja al servidor; 47 se guarda | AC-05 |
| E-05 | `PlanSavingE2E` (ficha y nombre) | Con las respuestas retenidas: editar dos campos seguidos, que falle el primero, abrir y reabrir la ficha, dos "Ver más" seguidos, una consulta que llega tarde o falla, una nota rechazada que sobrevive al cierre y se reintenta en la fila, una duración imposible que se corrige desde la fila, "Guardado", guardar con la sesión vencida y cambiar el nombre; todo lo confirmado queda guardado y nunca hay dos escrituras a la vez | AC-26 |
| E-05b | `PlanSignInAgainE2E` | La sesión vence con la ficha abierta: la nota vuelve en la ficha y la duración de otra parada en su fila, y las dos se guardan; otra persona del plan que entra en esa pestaña no ve nada, y cerrar sesión lo borra; en un plan que pasa dos veces por el mismo lugar, la nota queda en su parada | AC-26 |
| E-06 | `PlanStopsE2E` | Tramos iguales a los de la hoja impresa y costo con el modo del plan; hora y día que rompen el orden; nota y modo del tramo; vaciar día y hora en los dos órdenes; quitar el horario fijo, también con una falla; deshacer una y varias bajas, con teclado, con una falla, de un lugar repetido, de uno que otro volvió a agregar y de uno agregado de nuevo y vuelto a quitar; 320px | AC-06, AC-27 a AC-30 |
| E-07 | `PlanStopsE2E.cambiarLaFechaDelPlanCorreLasParadasFijadas` | Fijar una parada, cambiar la fecha desde la configuración: el aviso, la fila y la vista pública dicen el día nuevo; volver atrás la restaura | AC-13 |

## Plan de entrega

Cinco slices. Los dos primeros no tocan ninguna pantalla y ya arreglan los planes del
seeder, así que se pueden mergear solos.

| # | Slice | Contenido | Cierra | Costo |
|---|-------|-----------|--------|-------|
| 1 | Núcleo | enum `TransportMode`, columnas, cascada de duración, calculadora pura multi-día + gaps, tests U-01..U-11 | P-8 | ~2 días |
| 2 | Datos | duraciones en el seeder, ventana y modo en los planes de demo, runner de backfill, tests I-10..I-12 | P-7 | ~1 día |
| 3 | Creación | paso 1 con hora de inicio (fin de día fijo 23:00), paso 2 con chips, grupos por día, tramos y total, tests I-01..I-05 | P-1, P-3, P-4 | ~2-3 días |
| 4 | Detalle | chips y agrupación, recompute al reordenar, pin en el diálogo, fix de permiso de editor, tests I-06..I-09 | P-2, P-5, P-6 | ~2 días |
| 5 | Pulido | duración en el ABM y en el importador, copy en español, formatos de fecha unificados, vista pública | P-5 | ~1 día |

Total estimado: 8-9 días.

## Backfill

Pasada única al arrancar, con el mismo patrón que `PublicPlanDataSeeder`:

1. Busca planes donde alguna parada tenga `durationMinutes == null` o, con hora de inicio en el
   plan, `visitTime == null`.
2. Resuelve la duración por cascada y la persiste en la parada.
3. Recalcula la cadena completa del plan y guarda fecha y hora por parada.

Idempotente por construcción: después de la primera pasada no queda ninguno de esos `null`, así
que la segunda corrida no encuentra nada que hacer.

Según D-7, las horas cargadas a mano **se descartan**: la base es contenido de demo y
planes de prueba. Si más adelante hubiera datos reales, este es el punto a cambiar.

## Archivos a crear/modificar

| Archivo | Accion |
|---------|--------|
| `domain/plan/TransportMode.java` | Crear |
| `domain/plan/PlanScheduleCalculator.java` | Crear |
| `domain/plan/PlanItinerarySummary.java` | Crear (resumen: paradas, tiempo total, distancia) |
| `domain/plan/PlanSchedule.java` | Actualizar (hora de inicio, fin de día, modo) |
| `domain/plan/PlanSettings.java` | Actualizar (`autoSchedule`) |
| `domain/planplace/PlanPlace.java` | Actualizar (duración, modo y minutos del tramo) |
| `domain/place/Place.java` | Actualizar (duración típica) |
| `infrastructure/plan/PlanScheduleBackfill.java` | Crear |
| `infrastructure/PublicPlanDataSeeder.java` | Actualizar (duraciones, ventana, modo) |
| `infrastructure/planplace/PlanPlaceServiceImpl.java` | Actualizar (recalculo al agregar y reordenar) |
| `infrastructure/plan/PlanServiceImpl.java` | Actualizar (recalculo al crear y editar) |
| `presentation/plan/PlanController.java` | Actualizar (derivacion, ya no ordena por hora) |
| `presentation/plan/PlanPlaceRestController.java` | Actualizar (duracion y modo en el payload) |
| `presentation/plan/PlanRequest.java` | Actualizar (hora de inicio, fin de día, modo) |
| `presentation/plan/PlanPlaceRequest.java` | Actualizar (duracion, modo del tramo) |
| `presentation/place/EditPlaceRequest.java` | Actualizar (duracion tipica, NOPMD a 12) |
| `presentation/place/PlaceAdminController.java` | Actualizar (mapeo del campo nuevo) |
| `webapp/.../pages/places/list.html` | Actualizar (paso 1 y paso 2) |
| `webapp/.../pages/plans/detail.html` | Actualizar (chips, agrupacion, pin, permiso) |
| `webapp/.../pages/plans/public.html` | Actualizar (rango horario y dia) |
| `webapp/.../pages/admin/place-form.html` | Actualizar (duracion tipica) |
| `webapp/.../js/pages/places-list.js` | Actualizar (preview en vivo, tramos) |
| `webapp/.../js/pages/plans-detail.js` | Actualizar (chips, recompute, pin) |
| `webapp/.../js/lib/plan-schedule.js` | Crear (espejo de la calculadora para el preview) |
| `CONTEXT.md` | Actualizar (duracion, ventana diaria, modo de transporte) |
| `docs/specs/05-APL-FE.md` | Actualizar (AC-05 y AC-06 quedan superados) |

## Riesgos y fuera de alcance

| Riesgo | Mitigación |
|--------|------------|
| La calculadora existe en Java y en JS y pueden divergir | El cálculo de JS es solo preview; el guardado siempre usa el valor del servidor |
| El gap es una estimación sin ruteo real | Se rotula como estimación y los límites 5-90 acotan el error |
| `hbm2ddl.auto=update` no borra ni ensancha columnas | Las cuatro columnas son aditivas y nullable o con default |
| El backfill toca datos existentes | Es una pasada única e idempotente, documentada en D-7 |

Fuera de alcance: horarios de apertura del lugar (`Place.openingHours` es texto libre del
importador OSM), ruteo real con API externa, y notificaciones o recordatorios por horario.
