# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

PlanIt tiene dos usuarios principales con el mismo peso. Ninguna superficie debería sacrificar a uno por el otro.

- **Quien organiza la salida.** Arma el itinerario de un día en Buenos Aires para su grupo, lo comparte con un link y coordina a los demás (roles, invitaciones, solicitudes). Hoy ese plan vive en mensajes sueltos y nadie recuerda la hora.
- **Quien busca qué hacer.** Recorre los planes públicos, sigue a otros usuarios, guarda lo que le interesa y clona un plan para adaptarlo.

Audiencias secundarias:

- **Quien recibe el link**, casi siempre desde el celular y sin cuenta. Abre el itinerario y, si quiere, se suma.
- **Admin** de la plataforma: gestiona usuarios, lugares (con importación desde OpenStreetMap) y planes.

## Product Purpose

Elegir lugares reales de Buenos Aires, ordenarlos en un itinerario con horarios y compartirlo con un link, o partir del plan público de otra persona.

El proyecto es el trabajo práctico de Taller Web I (UNLaM) y también una pieza de portfolio. El éxito es doble: que la cátedra lo entienda y lo apruebe, y que quede presentable como trabajo propio fuera de la materia.

## Positioning

**Un link sin cuenta.** El itinerario completo de un plan público se abre desde cualquier celular, sin registrarse ni instalar nada. Es lo que el producto pone siempre adelante.

Lo sostienen, en segundo plano:

- El horario se deriva solo del orden, la duración de cada parada y el traslado, y se recalcula al reordenar.
- Un plan público se clona y queda como propio.
- El grupo se coordina dentro del mismo plan.

Límite de la afirmación: vale para planes **públicos**. El link de un plan privado lleva primero al login; ya con sesión, muestra un resumen y permite pedir acceso.

## Operating Context

- **Uso real:** organizar en desktop o celular, compartir por chat, consultar en la calle desde el teléfono. El plan también se imprime o se guarda como PDF para no depender de la conexión.
- **Evaluación:** demo de 12 minutos con seis oradores y un operador, según `docs/demo-script.md`. Ese guion cita textos de botones y etiquetas de la app: si cambia una etiqueta que aparece ahí, se actualiza el guion.
- **Proceso:** Trello es la fuente de verdad del proyecto y cada card se corresponde con una spec de `docs/specs/`. Ver `docs/agents/issue-tracker.md`.
- **Entorno:** `docker compose up` levanta la app en `http://localhost:8080` con hot reload de templates y JS.

## Capabilities and Constraints

**Lo que existe hoy**

- Explorar lugares en un mapa, con búsqueda y filtro por diez categorías.
- Crear planes de uno o varios días, reordenar paradas con mouse, teclado o táctil, fijar horarios a mano y cargar un presupuesto estimado por persona en ARS.
- "Sorprendeme": genera un plan privado con paradas variadas para una fecha.
- Compartir por link o código corto, invitar, pedir acceso, asignar el rol Editor, expulsar y banear.
- Feed de planes públicos ("Para vos" y "Siguiendo"), calificaciones de 1 a 5, guardados, seguidores, perfil y calendario.
- Notificaciones dentro de la app. No hay push.
- Tema claro y oscuro, persistido por usuario.

**Alcance geográfico**

Buenos Aires primero, otras ciudades después. Expandirse es una intención, no algo disponible, y no se promete como tal.

**Restricciones técnicas**

- Sin paso de build ni Node: Thymeleaf renderiza en el servidor, Tailwind compila en el browser y Vue suma interactividad. Las librerías están vendorizadas; Google Fonts es la única excepción remota. Ver `docs/frontend-stack.md` y `docs/guide-js.md`.
- La lógica de negocio vive en Java. El frontend renderiza.
- Sin JavaScript no hay hoja de utilidades de Tailwind, así que la página pierde su estilo.

**Terminología**

`CONTEXT.md` es el glosario. Usar Plan, Lugar, Itinerario, Participante, Editor, Guardados y Código corto con el sentido definido ahí.

**Deuda conocida**

- Quedan textos en inglés en el admin (títulos, tablas, botones y mensajes del servidor) y nombres de categoría crudos (`RESTAURANT`) en la ficha del lugar, el filtro de `/for-you` y la vista pública del plan.

## Brand Commitments

- **Nombre:** PlanIt. `Valhalla` es solo el nombre técnico del repo y no aparece en la interfaz.
- **Logo:** el vector actual de `src/main/webapp/resources/images/logo.svg`. El equipo probó un retrazado y volvió al original (`docs/specs/17-DIS.md`, AC-07).
- **No están fijados:** la paleta y las tipografías de `brand.css` describen el sistema vigente, pero no son un compromiso permanente. Un refinamiento las conserva; un rediseño puede reemplazarlas.
- **Voz actual:** español rioplatense con voseo. Es la convención del copy existente, no un compromiso confirmado como intocable.

## Evidence on Hand

- **Producto funcionando**, con datos sembrados para la demo (`.\scripts\gate.ps1 seed`): planes públicos, usuarios, calificaciones y notificaciones ficticios.
- **Catálogo propio** de lugares de Buenos Aires y 751 puntos de Palermo tomados de OpenStreetMap para la importación del admin.
- **Imágenes:** seis portadas ilustradas en `resources/images/plans/`, tres avatares en `resources/images/avatars/`, `og-image.png` y favicon.
- **Auditoría de la home:** `ui-audit-log.json` y `ui-audit-evidence/`, con las deducciones que quedaron abiertas.

No hay en el repo testimonios, métricas de uso, prensa ni clientes. No inventarlos. Los usuarios y las calificaciones de los seeders son de demostración y no sirven como prueba social.

## Product Principles

1. **El link es el producto.** La vista que recibe alguien sin cuenta, en un celular, merece tanto cuidado como la de quien armó el plan.
2. **Mirar no pide nada.** La cuenta se pide para crear, guardar o participar, nunca para leer un plan público.
3. **Organizar y descubrir pesan igual.** Un plan ajeno tiene que poder volverse propio, y uno propio tiene que poder ser descubierto.
4. **La app calcula, la persona ajusta.** Los horarios salen resueltos y se corrigen a mano solo cuando hace falta.
5. **Se afirma solo lo que existe.** Ni ciudades futuras presentadas como disponibles ni prueba social fabricada.

## Accessibility & Inclusion

**WCAG 2.2 AA** es el estándar para toda pantalla nueva o modificada, en tema claro y oscuro. No implica que las pantallas existentes ya lo cumplan.

Además, las specs y guías vigentes ya exigen:

- Uso desde 320 px de ancho sin scroll horizontal del documento.
- Reordenamiento de paradas también por teclado y en pantalla táctil.
- Botones de solo ícono con `aria-label`, y diálogos que reciben el foco al abrir y lo devuelven al cerrar (`docs/guide-js.md`, R10).
