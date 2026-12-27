---
name: PlanIt
description: Una hoja de ruta para la salida, con cada parada, su hora y su dirección.
colors:
  primary: "#004aad"
  primary-deep: "#003d8e"
  secondary: "#6681fc"
  ink: "#111827"
  surface: "#ffffff"
  page: "oklch(96.7% 0.003 264.542)"
  surface-inset: "oklch(98.5% 0.002 247.839)"
  text-body: "oklch(44.6% 0.03 256.802)"
  text-label: "oklch(37.3% 0.034 259.733)"
  text-meta: "oklch(55.1% 0.027 264.364)"
  border: "#adb5bd"
  border-interactive: "#7c848c"
  star: "#cb6e06"
  star-hover: "#a35200"
  danger: "oklch(50.5% 0.213 27.518)"
  danger-surface: "oklch(93.6% 0.032 17.717)"
  success: "oklch(52.7% 0.154 150.069)"
  success-surface: "oklch(96.2% 0.044 156.743)"
  category-restaurant: "#e74c3c"
  category-bar: "#9b59b6"
  category-cafe: "#d96d0c"
  category-museum: "#3498db"
  category-park: "#1f8c50"
  category-shopping: "#9f7700"
  category-nightlife: "#0fa294"
  category-culture: "#34495e"
  category-sport: "#e91e63"
  category-other: "#6f8588"
  dark-page: "#030712"
  dark-surface: "#111827"
  dark-card: "#1f2937"
  dark-control: "#374151"
  dark-border: "#374151"
  dark-text: "#f9fafb"
  dark-text-muted: "#d1d5db"
  dark-text-faint: "#9ca3af"
  dark-link: "#60a5fa"
  dark-danger: "#f87171"
  dark-star: "#f59e0b"
  dark-star-hover: "#fcd34d"
typography:
  display:
    fontFamily: "Bree Serif, Georgia, Times New Roman, serif"
    fontSize: "3.75rem"
    fontWeight: 700
    lineHeight: 1.25
  headline:
    fontFamily: "Bree Serif, Georgia, Times New Roman, serif"
    fontSize: "1.875rem"
    fontWeight: 700
    lineHeight: 1.2
  wordmark:
    fontFamily: "Bree Serif, Georgia, Times New Roman, serif"
    fontSize: "1.25rem"
    fontWeight: 700
    lineHeight: 1.4
  page-title:
    fontFamily: "Josefin Sans, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "1.5rem"
    fontWeight: 600
    lineHeight: 1.333
  title:
    fontFamily: "Josefin Sans, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "1.125rem"
    fontWeight: 600
    lineHeight: 1.556
  body:
    fontFamily: "Josefin Sans, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "1rem"
    fontWeight: 400
    lineHeight: 1.5
  body-small:
    fontFamily: "Josefin Sans, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "0.875rem"
    fontWeight: 400
    lineHeight: 1.429
  label:
    fontFamily: "Josefin Sans, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "0.875rem"
    fontWeight: 500
    lineHeight: 1.429
  meta:
    fontFamily: "Josefin Sans, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "0.75rem"
    fontWeight: 400
    lineHeight: 1.333
  time:
    fontFamily: "ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace"
    fontSize: "1rem"
    fontWeight: 600
    lineHeight: 1.5
rounded:
  sm: "4px"
  md: "6px"
  lg: "8px"
  xl: "12px"
  2xl: "16px"
  full: "9999px"
spacing:
  xs: "4px"
  sm: "8px"
  md: "16px"
  lg: "24px"
  xl: "32px"
  section: "64px"
  section-lg: "112px"
components:
  button-cta:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.surface}"
    rounded: "{rounded.lg}"
    padding: "12px 20px"
  button-cta-hover:
    backgroundColor: "{colors.primary-deep}"
    textColor: "{colors.surface}"
  button-app:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.surface}"
    rounded: "{rounded.md}"
    padding: "8px 16px"
  button-ghost:
    backgroundColor: "transparent"
    textColor: "{colors.secondary}"
    rounded: "{rounded.lg}"
    padding: "0 12px"
    height: "44px"
  button-neutral:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.text-label}"
    rounded: "{rounded.md}"
    padding: "6px 12px"
  link:
    textColor: "{colors.primary}"
  navbar:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.surface}"
    height: "72px"
  navbar-link-current:
    textColor: "{colors.secondary}"
  input:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.ink}"
    rounded: "{rounded.md}"
    padding: "8px 12px"
  place-card:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.ink}"
    rounded: "{rounded.lg}"
    padding: "14px 16px"
  place-card-time:
    textColor: "{colors.primary}"
    typography: "{typography.time}"
  plan-card:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.ink}"
    rounded: "{rounded.lg}"
  chip-neutral:
    backgroundColor: "{colors.page}"
    textColor: "{colors.text-body}"
    rounded: "{rounded.full}"
    padding: "4px 10px"
  badge-success:
    backgroundColor: "{colors.success-surface}"
    textColor: "{colors.success}"
    rounded: "{rounded.full}"
    padding: "2px 8px"
  badge-danger:
    backgroundColor: "{colors.danger-surface}"
    textColor: "{colors.danger}"
    rounded: "{rounded.full}"
    padding: "2px 8px"
---

# Design System: PlanIt

## Overview

**Creative North Star: "La Hoja de Ruta"**

PlanIt se ve como la hoja que alguien arma para que el grupo la siga: una lista de paradas, cada una con su hora adelante, su nombre y su dirección. La fila de parada es la unidad del sistema. El hero del landing la muestra en su forma más limpia, el detalle del plan le suma las herramientas de edición y la hoja impresa es su versión literal.

El carácter es claro, práctico y cercano. Una barra casi negra encabeza páginas blancas y grises. La slab robusta de los titulares y la sans geométrica del resto dan una voz reconocible sin adornos. El azul de marca aparece donde hay algo para hacer. El color abundante queda para las categorías de lugar y las portadas ilustradas de los planes, donde sirve para distinguir.

El sistema rechaza dos parecidos. No es una landing SaaS genérica: nada de degradados violetas, vidrio esmerilado, tarjetas flotantes ni métricas gigantes. Tampoco es un panel administrativo: las tablas densas y el gris sobre gris no salen del área de admin.

**Key Characteristics:**

- Paradas en filas numeradas o con hora, siempre en el orden del recorrido.
- Barra casi negra, idéntica en tema claro y oscuro.
- Azul pleno solo en la acción principal.
- Slab en la marca y los titulares del landing, sans en todo lo demás.
- Superficies planas definidas por un borde de 1px.
- Color de categoría como dato, nunca como decoración.

## Colors

Neutros fríos y un azul profundo que marca la acción; diez colores de categoría trabajan aparte, como leyenda de mapa. Los tokens viven en `src/main/webapp/resources/css/brand.css`. Los neutros son la escala `gray` por defecto de Tailwind, a propósito.

### Primary

- **Azul de Ruta** (#004aad): la acción principal, los links sobre fondo claro, la hora en la fila de parada del landing y la banda del título en el detalle del plan. Con texto blanco mide 8.13:1.
- **Azul de Ruta Profundo** (#003d8e): el hover de la acción principal. En CSS es `color-mix(in srgb, var(--primary) 82%, black)`.

### Secondary

- **Azul Señal** (#6681fc): orienta sobre la barra oscura (marca, sección vigente, botón ghost), dibuja el anillo de foco y rellena los avatares sin foto. Como fondo lleva siempre texto Tinta de Barra (5.16:1).

### Neutral

- **Tinta de Barra** (#111827): la barra de navegación, los titulares y todo texto sin un color propio, que lo hereda de `body`.
- **Papel** (#ffffff): tarjetas, formularios y bandas claras.
- **Mesa** (`gray-100`): el fondo de página, y las bandas alternas del landing.
- **Papel Interior** (`gray-50`): el panel dentro de una tarjeta y las cabeceras de tabla.
- **Texto** (`gray-600`), **Etiqueta** (`gray-700`) y **Dato Menor** (`gray-500`): cuerpo, rótulos de formulario y metadatos. Dato Menor va solo sobre blanco: sobre Mesa baja a 4.39:1.
- **Borde de Ficha** (#adb5bd): el contorno de tarjetas en tema claro.
- **Borde Accionable** (#7c848c, `--field-border`): el contorno cuando el borde es lo que avisa que la caja responde: campos, casillas, botones neutros y las filas del FAQ. Mide 3.8:1 sobre blanco.

### Estados y datos

- **Ámbar de Estrella** (#cb6e06, `--star`): solo calificaciones. Mide 3.64:1 sobre blanco y 3.31:1 sobre Mesa; con el mouse encima baja a #a35200. La estrella llena es sólida y la vacía es un contorno en Borde Accionable (`--star-empty`): se distinguen por la forma y no solo por el color.
- **Peligro** (`red-700` sobre `red-100`) y **Éxito** (`green-700` sobre `green-100`): avisos y badges de estado.

### Categorías

Un color por valor de `PlaceCategory`: Restaurante #e74c3c, Bar #9b59b6, Café #d96d0c, Museo #3498db, Parque #1f8c50, Compras #9f7700, Noche #0fa294, Cultura #34495e, Deporte #e91e63 y Otros #6f8588. El ícono blanco mide al menos 3:1 sobre todos; un color nuevo tiene que cumplirlo y separarse de los otros nueve. Se usan en pines del mapa, el canto izquierdo de la ficha de lugar y su etiqueta. El JS los lee desde el token con `categoryColor()`.

### Tema oscuro

La página baja a #030712, las secciones a #111827 y las tarjetas suben a #1f2937, con controles en #374151. El texto va de #f9fafb a #9ca3af. Los links usan #60a5fa, porque el Azul de Ruta mide 1.81:1 sobre la tarjeta oscura; `.text-primary` ya hace ese cambio solo. Los anillos de selección pasan a Azul Señal y los textos de peligro a #fca5a5. La estrella vuelve al ámbar claro (#f59e0b, #fcd34d con el mouse encima) y la vacía queda en #9ca3af, más apagada que la llena. La marca y las categorías no cambian de valor; la etiqueta de categoría (`.place-category-label`) mezcla su color con el texto en los dos temas, 55% en claro y 45% en oscuro, porque ocho de los diez colores puros no llegan a 4.5:1 como letra.

### Named Rules

**Regla del azul único.** Toda acción principal usa el Azul de Ruta. `blue-600` no es un color de PlanIt.

**Regla de la acción sola.** Una vista muestra una sola acción rellena por zona. Los demás destinos son links de texto, ghost o botones neutros.

**Regla de la leyenda.** Una categoría tiene el mismo color en toda la app, y siempre viene acompañada de su ícono o su nombre.

## Typography

**Display Font:** Bree Serif (respaldo Georgia, Times New Roman, serif)
**Body Font:** Josefin Sans (respaldo system-ui, Segoe UI, sans-serif)
**Label/Mono Font:** la pila monoespaciada del sistema

**Character:** Bree Serif es una slab amable y con cuerpo, cercana a un rótulo pintado. Josefin Sans es geométrica y abierta, y mantiene liviana la información. La monoespaciada aparece solo en la hora de la fila de parada y en las contraseñas generadas del admin.

### Hierarchy

- **Display** (700, 3.75rem, 1.25): el titular del hero. Baja a 3rem desde 640px y a 2.25rem en celular, con un máximo de 18 caracteres por línea.
- **Headline** (700, 1.875rem, 1.2): los titulares de sección del landing, 1.5rem en celular. El cierre de la página sube a 3rem.
- **Wordmark** (700, 1.25rem, 1.4): "PlanIt" en la barra. No achicarlo.
- **Page title** (600, 1.5rem, 1.333): el título de las vistas de la app, en sans.
- **Title** (600, 1.125rem, 1.556): el nombre de un plan en su tarjeta y los subtítulos.
- **Body** (400, 1rem, 1.5): lectura, con un máximo de 60 caracteres por línea en el landing. La bajada del hero usa 1.125rem.
- **Body small** (400, 0.875rem, 1.429): direcciones, descripciones y texto de apoyo.
- **Label** (500, 0.875rem, 1.429): rótulos de campo, filtros y botones compactos.
- **Meta** (400, 0.75rem, 1.333): fecha, cantidad de lugares y autor.
- **Time** (600, 1rem, 1.5): la hora de una parada en el hero del landing.

### Named Rules

**Regla de la voz de marca.** Bree Serif se reserva para la marca, los titulares del landing y las iniciales de los avatares. Los títulos de vistas, formularios y tablas van en Josefin Sans.

**Regla de las cifras alineadas.** Lo que se compara en columna alinea sus números: la hora que encabeza una fila va en monoespaciada, y los importes y contadores, en cifras tabulares.

## Layout

La grilla parte de una escala de 4px. Los valores que más se repiten son 8px entre controles, 16px entre tarjetas, 20px a 32px dentro de una tarjeta y 24px entre bloques. El margen lateral de página es de 16px.

El ancho depende de la tarea:

- **28rem:** formularios de acceso, centrados en la página.
- **48rem:** lectura y listas personales (ficha de lugar, perfil, notificaciones, FAQ).
- **64rem:** feed y calendario.
- **72rem:** landing y plan público, que debajo de 1024px baja a 48rem.
- **80rem:** Mis planes, con una columna lateral de 20rem.
- **Ancho completo:** `/explore` y el detalle del plan, donde manda el mapa.

El landing tiene dos ritmos verticales: 64px para las secciones de apoyo, y 80px para el hero y el cierre, que suben a 112px desde 1024px. El feed pasa de una a dos columnas en 640px y a tres en 1024px.

El plan público pone el recorrido primero. Desde 1024px lleva las paradas a la izquierda y una columna de 24rem con el mapa, el resto y las acciones; debajo de ese ancho es una sola columna en el mismo orden, con las acciones en una barra pegada al borde inferior.

El detalle del plan es un tablero de tres columnas (ficha, mapa, recorrido) que se apila debajo de 1024px. En `/explore`, debajo de 768px, el mapa ocupa la pantalla y los paneles se abren desde pestañas inferiores.

Los cortes generales son 640, 768 y 1024px. La barra mide 48px en celular y 72px desde 768px, donde además queda fija; su alto vive en `--nav-h` y todo lo que se apila debajo lo lee de ahí. Con la letra del navegador agrandada la barra envuelve y `--nav-h` publica el alto que quedó. El resto cede en dos pasos, siempre en rem: debajo de 20rem los renglones envuelven y los márgenes se achican, y debajo de 15rem lo que iba al lado baja a su propio renglón. Un corte en px no acompaña a los de Tailwind.

## Elevation & Depth

El sistema es plano. El borde de 1px define cada superficie en reposo y el tono separa los niveles: Mesa, Papel, Papel Interior. En oscuro el trabajo lo hace casi todo el tono. La sombra es una respuesta: aparece cuando algo flota sobre la página, reacciona al cursor o se está arrastrando.

### Shadow Vocabulary

- **Respuesta** (`0 3px 10px rgb(0 0 0 / 0.06)`): hover de una fila de parada que es link, con 2px de elevación.
- **Flotante** (`0 8px 30px rgb(0 0 0 / 0.2)`): avisos temporales.
- **Diálogo** (`0 18px 44px rgb(0 0 0 / 0.35)`): modales del detalle del plan y la pregunta antes de descartar un borrador, sobre un fondo negro al 45%.
- **Arrastre** (`0 14px 30px rgb(0 0 0 / 0.18)`): la parada levantada, con contorno de 2px.
- **Pin** (`0 2px 6px rgb(0 0 0 / 0.3)`): marcadores del mapa, para despegarlos de la cartografía.

### Named Rules

**Regla del borde primero.** Una tarjeta en reposo se reconoce por su borde. Si necesita sombra para existir, le falta borde.

**Regla de la respuesta honesta.** Solo se levanta lo que lleva a otro lado. Una fila de lectura no reacciona al cursor.

## Shapes

Las esquinas son suaves y crecen con el tamaño de la pieza:

- **4px:** acciones compactas dentro de filas y tablas.
- **6px:** campos y botones de la app.
- **8px:** tarjetas, filas de parada y botones de llamada a la acción.
- **12px:** filas del FAQ, notificaciones y avisos.
- **16px:** contenedores grandes, como el panel del hero, los diálogos y el mapa del detalle.
- **Círculo o píldora:** avatares, pines, chips, pestañas del feed y botones de solo ícono sobre portadas.

Los contornos son de 1px. Un canto izquierdo más grueso tiene un significado fijo: 4px a 5px en el color de la categoría en una ficha de lugar, y 3px en Azul de Ruta en el bloque de presupuesto. En el recorrido, una línea punteada de 2px une las paradas.

Los íconos son de Lucide, con trazo de 2px en la app y 1.5px en el landing, y heredan el color del texto. El landing los declara inline como `<svg>` y no carga `lucide.min.js`. Las portadas de plan son ilustraciones vectoriales planas en la gama azul, con acentos terracota.

## Components

### Buttons

Directos y sin efectos: un relleno, un texto corto y, si ayuda, un ícono de 16px adelante.

- **Llamada a la acción** (`.btn-cta`): Azul de Ruta, texto blanco en 600, 8px de radio y 44px de alto mínimo. En hover oscurece a Azul de Ruta Profundo, al presionar se reduce al 98% y el foco dibuja el anillo de 2px.
- **Acción de app** (`.btn-app`): Azul de Ruta, texto blanco en 500, 6px de radio y 44px de alto. Es la acción principal de formularios, tarjetas y listas. `--sm` la baja a 36px dentro de filas y tarjetas, y con el dedo vuelve a 44px. `--icon` la deja cuadrada.
- **Ghost** (`.btn-ghost`): contorno y texto Azul Señal sobre la barra. En hover toma un tinte del 18%.
- **Neutro** (`.btn-app--neutral`): Papel con Borde Accionable y texto Etiqueta, para compartir, imprimir o limpiar filtros. En hover pasa a Papel Interior.
- **Link** (`.btn-link`): Azul de Ruta, 500 y subrayado visible también en reposo. Mide 44px de alto.
- **Destructivo** (`.btn-app--danger`): texto rojo con borde rojo claro. No usa relleno pleno.
- **Link suelto** (`.link .link--alone`): el que va solo en su renglón o cierra una frase corta ("Registrate acá", "Cómo llegar"). Con el dedo ocupa 44px de alto; con mouse, el del texto. Dentro de un párrafo va `.link` sola.
- **Sobre una portada** (`.cover-action`): círculo de 36px con solo el ícono, 44px con el dedo. El estado guardado sale de `aria-pressed`.
- **Deshabilitado:** opacidad entre 50% y 60%, con el envío bloqueado también en el código.

### Chips

- **Categoría en una parada:** píldora gris con texto normal. En oscuro usa el tono de control para separarse de la tarjeta.
- **Estado** (`.badge-app` con `--ok`, `--info`, `--warn` o `--danger`): píldora con fondo pastel y texto oscuro del mismo tono.
- **Visibilidad:** Azul de Ruta al 10% con texto Azul de Ruta en el landing, y badge verde o gris en Mis planes. Nunca con relleno pleno de marca, porque se confunde con un botón.
- **Dato del plan:** bloque de 8px de radio con un rótulo mínimo sobre su valor, dentro de la ficha del detalle.

### Cards / Containers

- **Tarjeta de plan:** portada ilustrada de 160px, nombre, descripción de hasta tres líneas, metadatos y "Clonar plan" al pie, separado por un filete (`.plan-card`, `-cover`, `-footer`). Compartir y guardar flotan arriba a la derecha, en ese orden. Toda la tarjeta es un link y se eleva 4px en hover. Es la misma en el feed, Mis planes, Guardados y el perfil público; cambian las acciones del pie.
- **Panel** (`.panel`): Papel, borde de 1px y 8px de radio, sin sombra. No se anida dentro de otra tarjeta.
- **Tarjeta de formulario:** un panel con 8px de radio y 32px de relleno, hasta 28rem de ancho.
- **Contenedor del hero:** 16px de radio, con un panel interior de 8px.

### Inputs / Fields

- **Estilo** (`.field`): Papel, Borde Accionable de 1px, 6px de radio y 44px de alto (`--sm`, 36px; con el dedo, 44px al lado de un `.btn-app--sm`). El rótulo (`.field-label`) va arriba, siempre visible.
- **Foco:** el borde pasa a azul y suma el anillo de 2px.
- **Error:** un aviso (`.notice--danger`) encima del formulario, o texto rojo debajo del campo, enlazado con `aria-describedby` y con `aria-invalid` en el campo.
- **Interruptor de visibilidad** (`.switch`): gris apagado y Azul de Ruta encendido, con el estado escrito al lado.

### Navigation

- **Barra:** Tinta de Barra en ambos temas. A la izquierda, logo y "PlanIt" en Azul Señal. A la derecha, links blancos al 90% en 500, de 44px de alto.
- **Sección vigente:** texto Azul Señal y subrayado de 2px permanente, señalada con `aria-current`.
- **Con sesión:** suma buscador de personas, campana con contador rojo, avatar y cambio de tema. Debajo de 1024px esos destinos pasan al menú y el contador, al botón que lo abre; en la variante de admin, debajo de 768px. El menú le suma a un admin el paso entre el sitio y el panel.
- **Barra angosta sin sesión:** una sola fila desde 320px. Si el nombre no entra al lado de los links, la marca deja solo el logo; los dos links quedan. Si la persona agrandó la letra del navegador, los links bajan de renglón.
- **Pestañas del feed** (`.pill`): píldoras. La activa va en Azul de Ruta y la inactiva en Papel.

### Fila de parada

Es la pieza que identifica a PlanIt. El marco común es `.place-card`: borde de 1px, 8px de radio y relleno de 14px por 16px. Adentro, cada vista compone lo suyo.

- **Landing:** hora en monoespaciada Azul de Ruta, nombre en 600 con la dirección debajo, y chip de categoría.
- **Detalle del plan:** número en círculo afuera de la fila, nombre, chips de categoría y costo, y el rango horario con un ícono de reloj. Una línea punteada une las paradas.
- **Vista pública:** número en círculo Azul de Ruta (`.stop-number`), nombre, horario en monoespaciada a la derecha, y debajo la categoría con la dirección y "Cómo llegar". En celular el horario baja a su propia línea. Entre dos paradas, una flecha alineada con los números lleva el traslado; en un plan de varios días, cada jornada tiene su título.

Quien puede editar ve una manija de seis puntos. Al arrastrar, la fila se levanta, las demás bajan al 55% de opacidad y los horarios se recalculan en vivo. También se reordena con teclado.

### Ficha de lugar y pines

En `/explore`, cada lugar es una tarjeta con canto izquierdo del color de su categoría y foto a la derecha. En tema oscuro, un filtro oscurece solo los azulejos del mapa y la línea del recorrido pasa a #60a5fa; los pines no cambian, y los popups y el crédito pasan a la tarjeta oscura. El pin es un círculo de 32px con borde blanco, el color de la categoría y su ícono en blanco. En el recorrido de un plan, el pin lleva el número de la parada en Tinta de Barra sobre blanco, con el color de la categoría como anillo.

### Aviso temporal

Aparece abajo a la derecha, con un borde de 1px Azul de Ruta (Azul Señal en oscuro), 12px de radio y una barra de 3px que muestra el tiempo restante. El foco de sus botones es el anillo del sitio.

### Movimiento

Las respuestas duran entre 100 y 200ms. Los paneles de `/explore` se deslizan en 200ms. El landing revela sus bloques en 900ms con `cubic-bezier(0.32, 0.72, 0, 1)`, y sin JavaScript se ven completos. Con `prefers-reduced-motion` se apagan los revelados y la animación del reordenamiento.

### Deriva a migrar

No hay deriva conocida: ningún uso vigente contradice este documento.

## Do's and Don'ts

### Do:

- **Do** usar el Azul de Ruta (#004aad) para la acción principal y oscurecerlo en hover (#003d8e).
- **Do** partir de `.place-card` para mostrar una parada, con su orden y su horario visibles.
- **Do** leer los colores de categoría desde los tokens `--category-*`, junto con su ícono o su nombre.
- **Do** definir las tarjetas con un borde de 1px y reservar la sombra para lo que flota, reacciona o se arrastra.
- **Do** dejar que el foco lo dibuje la regla global de `brand.css` (2px, #6681fc, separado 2px). No se apaga con `outline-none` sin reponerlo. Sobre un mapa suma una línea por fuera, Tinta de Barra en claro y blanca en oscuro: el azul solo no llega a 3:1 sobre el agua ni la tierra.
- **Do** partir de las piezas compartidas (`.btn-app`, `.field`, `.panel`, `.badge-app`, `.notice`, `.plan-card`, `.table-app`) antes de repetir utilidades.
- **Do** mantener 44px de alto mínimo en los controles de navegación y las acciones principales y, con pantalla táctil, en todo lo que se toca: botones `--sm`, links sueltos, zoom del mapa. Si el dibujo es más chico, como la manija de una parada, crece solo el área.
- **Do** resolver el tema oscuro con los tokens `--dark-*` y comprobar AA en los dos temas.

### Don't:

- **Don't** achicar un `.btn-app--sm` con `pointer: coarse` ni darle una altura propia en una página.
- **Don't** usar `blue-600` ni `gray-900` como acción principal, ni volver a cargar Bootstrap.
- **Don't** poner texto blanco sobre Azul Señal (#6681fc): mide 3.44:1. Lleva Tinta de Barra.
- **Don't** usar el Azul de Ruta como texto sobre superficies oscuras: mide 1.81:1. Ahí va #60a5fa.
- **Don't** componer formularios, tablas ni títulos de la app en Bree Serif.
- **Don't** sumar degradados. El único es el del titular del hero, de negro a gris.
- **Don't** armar pantallas que parezcan una landing SaaS genérica, con violetas, vidrio esmerilado, tarjetas flotantes o métricas gigantes.
- **Don't** llevar las tablas densas y el gris sobre gris del admin a las vistas de usuario.
- **Don't** dar relleno pleno de Azul de Ruta a un chip de estado, porque se lee como un botón.
