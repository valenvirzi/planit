# Guide: JavaScript in the View Layer

The contract for every line of JavaScript in this project, whether it lives in a `.html`
template or in a `.js` file. It exists because the view layer accumulated four
conventions at once, and one of them broke a page in production-ish conditions: an inline
`[[${...}]]` inside a plain `<script>` emitted `&amp;` into a JS string and a raw newline
that ended the literal, so the page's whole Vue app died with a `SyntaxError` and nobody
could save a place.

That is not a style preference. R3 and R7 each prevent a defect that already happened here;
the rest exist so the next one is not invisible.

**Enforced by:** `.\scripts\gate.ps1 js -Strict` in CI, which is the same checker the local
`.\scripts\gate.ps1 js` runs -- see [the gate](#the-gate).

Related: [guide-vue.md](guide-vue.md) for the Thymeleaf + Vue view structure,
[guide-css-js.md](guide-css-js.md) for the no-framework alternative. Those two describe
*what a view looks like*; this one describes *how its JavaScript is written*.

## Scope

| Path | Status |
| :--- | :--- |
| `src/main/webapp/WEB-INF/templates/**/*.html` | covered, inline `<script>` included |
| `src/main/webapp/resources/core/js/**/*.js` | covered, `pages/` and `lib/` included |
| `vue.global.prod.js`, `tailwind-browser.js`, `lucide.min.js`, `leaflet.js` | vendored, excluded |

## The rules

### R1 -- One API: Composition, via `setup()`

All page code uses `setup()` with `ref`/`computed`/`watch`. There is no `data()` left in the
tree: the eight Options API views were converted in phase 4, the largest last.

```js
createApp({
  setup() {
    const places = ref([]);
    return { places };
  }
}).mount('#explore-app');
```

Why: state is declared where it is created, a template ref is a variable instead of
`this.$refs`, and it is the only form whose state can be tested without mounting a
component.

One habit worth copying from the conversion: when a view reads six fields off its own
`data-*` root, share `const field = (key) => ref(data[key] || '')` instead of writing six
identical `ref` lines. It is shorter than the `data()` object it replaced.

Two things stay plain `let` rather than `ref`: handles the page does not render, such as a
Leaflet map, its markers and the index of the row being dragged. A ref there only wraps the
object in a reactive proxy nobody reads.

### R2 -- One root per page, named after the view

The mount target is `#<view>-app`: `#place-form-app`, `#users-app`, `#explore-app`,
`#place-import-app`. Not `#app`.

Mount exactly one app per page. A fragment that mounts is a bug: the host page owns the
lifecycle of the subtree.

The root id is not free decoration: it is a structural selector in the E2E page objects
(`#explore-app > aside`), so renaming one is a coordinated change -- the template, the module
and every page object that anchors on it, in the same commit.

### R3 -- Server data enters through `data-*`, never as an inline expression

**Never** `[[${...}]]` or `[(${...})]` inside `<script>`. Thymeleaf renders those as
escaped HTML text, not as a JavaScript literal: `&` becomes `&amp;`, and a newline in the
value ends the string and kills the page's script.

```html
<!-- no: placeForm.description comes from a <textarea>, so newlines are normal -->
<script>
  description: '[[${placeForm.description}]]'
</script>

<!-- yes: the attribute is HTML-escaped by the browser's own parser and read back decoded -->
<div id="place-form-app" th:attr="data-description=${placeForm.description}"></div>
<script>
  const data = document.getElementById('place-form-app').dataset;
  const description = data.description;
</script>
```

`th:inline="javascript"` with the comment form is the accepted alternative when the value
really must sit in a literal -- it is what `layouts/base.html` does for the dev-reload
token. Prefer `data-*`: it keeps the template free of JavaScript syntax.

**Text rendered by the server inside a Vue root carries `v-pre`.** Vue compiles the HTML it
finds under the mounted element, so a plan named `{{ ... }}` is code, not text, in the browser
of everyone who opens it. Thymeleaf's escaping does not help: braces are not special in HTML.

```html
<!-- no -->
<h3 th:text="${plan.name}"></h3>
<!-- yes: v-pre on the element, or on an ancestor with no Vue directives -->
<h3 v-pre th:text="${plan.name}"></h3>
<!-- yes, when the element needs directives: v-pre turns them off, so the text goes inside -->
<h2 ref="heading" v-show="!renaming"><span v-pre th:text="${plan.name}"></span></h2>
```

Guarded by `VueServerTextTest`, which follows included fragments, with no exceptions for text
that looks safe.

There is one case `data-*` cannot carry: an **object graph**. A `data-*` attribute holds a
string, so a list of places reaches a module only through a serializer the controller does
not need to own. The accepted form is one seed object on `window`, assigned by a
`th:inline` literal, with the module reading it and defaulting every field:

```html
<script th:inline="javascript">
  window.PUBLIC_PLAN_SEED = { stops: /*[[${itineraryPlaces}]]*/ [] };
</script>
<script type="module" th:src="@{/js/pages/plans-public.js}"></script>
```

```js
const stops = (window.PUBLIC_PLAN_SEED || {}).stops || [];
```

Four pages use it (`PLAN_DETAIL_SEED`, `PLACE_IMPORT_SEED`, `PUBLIC_PLAN_SEED`, `PLAN_DRAFT_SEED`). It is the
same handoff as `data-*`, one scope wider, and it stays confined to the template: the
module never reads Thymeleaf.

Gate: **JS01**.

### R4 -- Inline scripts stop at 20 lines

Under 20 lines, inline is right: the behaviour belongs to the markup that uses it. Over
that, the template has become a page whose JavaScript happens to live in HTML, and it
moves to `/js/pages/<view>.js`:

```html
<script type="module" th:src="@{/js/pages/place-import.js}"></script>
```

Modules are native ES modules. No bundler, no npm, no build step -- the project vendors
its libraries and compiles Tailwind in the browser on purpose, and none of that changes.

Gate: **JS06**.

### R5 -- `const`, or `let` when it is reassigned

No `var`. Code targets ES2020: arrow functions, optional chaining, `async`/`await`. Vue 3
already sets the browser floor, so nothing here needs transpiling.

Gate: **JS02**.

### R6 -- One request helper

`/js/lib/api.js` is the only place that writes `fetch`. It adds the CSRF header from the
`_csrf` metas (or from the hidden `_csrf` input when the page does not have the metas), turns
an expired session into a sentence instead of a JSON parse error, and raises one error type
that carries the status:

```js
export class ApiError extends Error { /* message, status */ }
export async function apiFetch(url, { method, body, headers, signal } = {}) { /* ... */ }
```

`apiFetch` returns the `Response`, so the caller keeps its own `.json()` / `.text()`. It
throws `ApiError` in three cases:

- the session ended, as status 401. An expired session answers `/api/*` with the login page and
  **status 200**, redirected or not, which is what used to reach the user as a parse error. Any
  redirect counts, whatever its final status: a session closed elsewhere repeats a `GET` as a guest,
  who may get a 404. A write gets a 403 instead, because its CSRF token went away with the session:
  with no body, or with the page Jetty adds to a `POST`. So a 403 with an HTML body is an ended
  session for a write, and a refusal like any other for a `GET`, which carries no token;
- any other `!response.ok`, with the API's `message` when the body has one, or the status otherwise.
  An error page from the server or a proxy is here: `text/html` alone does not mean the login;
- there was no response at all: `status` is 0 and the message is "Sin conexión. Probá de nuevo.",
  ready to be shown. The browser's own `TypeError` travels as `cause`.

The public plan view inherits `headContent` without the CSRF metas, so `csrfToken()` falls back
to the hidden `_csrf` input its bookmark form already carries. That is what lets
`bookmark-toggle.js` use the API there without duplicating the token in `<head>`.

An aborted request is **not** wrapped, and neither is a mistake in the call itself: an
`AbortError` arrives with its own name and a caller that cancels on purpose can still tell a
cancel from a failure:

```js
try {
  const response = await apiFetch(url, { signal: controller.signal });
} catch (failure) {
  if (failure.name === 'AbortError') return;   // superseded by a newer request
  error.value = failure.status === 401 ? failure.message : 'No se pudo cargar.';
}
```

That is why `pages/place-import.js` uses it too, `AbortController` and all. The one direct
`fetch` left in the tree is not API traffic: `layouts/base.html` polls `/reload/version`,
exists only under the `dev` profile, and has no CSRF, no JSON and no error surface to
normalize. It stays as it is.

Callers branch on `error.status`: `409` is a product answer, `401` already carries the
right copy, everything else gets the page's own sentence.

Manual review rule; no gate id.

### R7 -- Build DOM, never markup

Two sinks, both real:

```js
// no: Leaflet parses a string popup as HTML, and place names come from
// the admin ABM and the OSM importer, neither of which sanitizes them
marker.bindPopup('<strong>' + place.name + '</strong>');

// yes
marker.bindPopup(el('div', {}, [el('strong', { text: place.name })]));
```

`innerHTML` follows the same rule: assigning a literal is fine, assigning data is not.
`textContent` is the only way a value becomes text.

`el(tag, props, children)` in `/js/lib/dom.js` is the one constructor for new code, and the
only file under `pages/` and `lib/` that calls `document.createElement`. The name of the
text prop is `text` -- it sets `textContent`:

```js
el('a', {
  class: 'text-primary fw-medium d-inline-block mt-1',
  href: directionsUrl(place),
  target: '_blank',
  rel: 'noopener',
  text: 'Cómo llegar'
})
```

Every other prop becomes an attribute, `dataset` is merged, and `null`/`undefined` props
**and children** are skipped, so `cond ? el('br') : null` is a conditional node.

Gate: **JS03**, **JS05**.

### R8 -- Errors render inline, never `alert()`

A `v-if` block bound to an `error` ref. `alert()` blocks the thread, cannot be styled, and
reads as a browser failure rather than a product message.

```js
try {
  await apiFetch(url, { method: 'POST', body });
} catch (failure) {
  error.value = failure.message;
}
```

A module with no error surface of its own does not invent one: it dispatches a `CustomEvent`
and the host page renders it. `add-to-plan.js` emits `plan-error`; `pages/places-list.js`
feeds that into the same banner as its own failures.

The server-rendered bookmark toggle uses the global toast `#bookmark-alert` that
`layouts/base.html` mounts once. `bookmark-toggle.js` writes the sentence there and rolls the
optimistic icon back; `/explore` keeps its own banner because Vue already owns that surface.
A server-rendered view with no place of its own for the sentence calls `window.planitToast(message)`
(`toasts.js`), as `pages/notifications.js` and `share-plan.js` do.

Every `await` on a request sits inside a `try`, and the loading flag is cleared in the
`catch` as well: a spinner that never stops is a worse failure than the original error.

Gate: **JS04**.

### R9 -- Submits are guarded

An in-flight flag, bound to `:disabled`, on every submit that leaves the page. Two native
POSTs to `/plans` because the button was clickable is a data defect, not a UX nit.

Note that a `:disabled` binding alone does not stop a form submit fired by Enter; the
handler checks the flag too.

### R10 -- Accessibility floor

Not a full audit -- four things, because they are cheap and their absence is severe:

1. Icon-only buttons carry `aria-label`.
2. `@click` on a non-interactive element carries `role`, `tabindex="0"` and `@keydown.enter`
   / `@keydown.space`.
3. A dialog moves focus into itself on open and returns it to the trigger on close.
4. `v-for` always has a stable `:key` -- an id, never the array index.

### R11 -- No remote origin at runtime

Libraries are vendored under `/js/` and `/css/`. A remote `<script src>` or stylesheet
`<link>` breaks offline runs, defeats any future CSP, and puts the supply chain on someone
else's release schedule. It also fails silently in the worst way: a missing stylesheet is a
page that renders, just wrong.

Every one of them is local now: Leaflet's script and stylesheet,
Lucide, Vue and the Tailwind browser build. Font Awesome was not vendored --
`plans/detail` draws its 16 glyphs with the Lucide library every other page already uses.

There are no exceptions. The web fonts live in `resources/css/fonts/` and `fonts.css` declares
them with `font-display: swap`: while one is on its way, the text reads in the system font.

Gate: **JS07**.

## File layout

```
src/main/webapp/resources/core/js/
  pages/places-list.js     the Places view: map, filters, plan panel      [shipped]
  pages/plans-detail.js    one plan's map, itinerary and catalogue        [shipped]
  pages/place-import.js    the OSM importer                              [shipped]
  pages/plans-public.js    the read-only public plan map                 [shipped]
  pages/place-form.js      the place form: map pin, coordinate errors     [shipped]
  pages/plan-edit.js       admin plan edit: keeps unsaved parts on submit [shipped]
  pages/profile-edit.js    el perfil propio: selector de avatar y aviso al salir sin guardar [shipped]
  pages/notifications.js   la bandeja sin recargar: marcar, abrir un grupo, borrar, paginar [shipped]
  bookmark-toggle.js       server-rendered bookmark toggle + rollback    [shipped]
  theme-toggle.js          "Cambiar tema" sin recargar: lo guarda en la cuenta o, si falla, envía el form [shipped]
  lib/api.js               csrfToken(), apiFetch(), ApiError, signInUrl() [shipped]
  lib/dom.js               el()                                          [shipped]
  lib/confirm-dialog.js    asks before a form with `data-confirm-title`, and for a reason with `data-confirm-reason` (components/confirm-dialog.html) [shipped]
  lib/places-map.js        buildMarker(), stopName(), directionsLink(), categoryIcon*() [shipped]
  lib/map-labels.js        los textos propios de Leaflet, en castellano   [shipped]
  lib/map-keyboard.js      en todo mapa: Escape cierra el globo, el foco vuelve al pin y Espacio activa como Enter [shipped]
  lib/map-gestures.js      letOneFingerScroll(): un dedo desplaza la página, dos mueven el mapa [shipped]
  lib/map-picker.js        los mapas de lugares del panel: createMap(), createPoiLayer() con sus grupos, normalizeName() [shipped]
  lib/opening-hours.js     readableHours(): los horarios de OSM en castellano, solo para mostrar [shipped]
  lib/category-colors.js   categoryColor(): token de color por categoría  [shipped]
  lib/category-labels.js   categoryLabel(): nombre en castellano de la categoría [shipped]
  lib/plan-schedule.js     preview del horario: espeja la calculadora del servidor; también los tramos y los conflictos del detalle [shipped]
  lib/save-failure.js      ErrorText y SaveFailure: el aviso de lo que no se guardó, con el link para entrar de nuevo [shipped]
  lib/private-share.js     usePrivateShare(): el diálogo que pregunta antes de compartir un plan privado [shipped]
  lib/read-more.js         initReadMore(): "Ver más" solo cuando el texto se corta [shipped]
  lib/print-sheet.js       renderPrintSheet(): los días y las notas de la hoja impresa, al día con lo que se edita en el detalle; markPrintOverlaps(): las paradas superpuestas [shipped]
  lib/submit-once.js       submitOnce(): un doble clic manda una sola vez un `<form data-submit-once>` [shipped]
  lib/kept-form.js         keepForm(): lo escrito vuelve al form si el envío se rechazó por una página vieja o una sesión cerrada [shipped]
  lib/kept-drafts.js       keepDrafts(), takeDrafts(): lo mismo para lo que se guarda sin formulario, al irse a entrar de nuevo [shipped]
  lib/plan-draft.js        savePlanDraft(), loadPlanDraft(): el plan a medio armar de /explore, por pestaña y por cuenta [shipped]
  lib/password-fields.js   largo y coincidencia de una contraseña nueva, avisados antes de enviar (`data-password-form`) [shipped]
  <vendored>.js            vue.global.prod.js, tailwind-browser.js, lucide.min.js, leaflet.js
```

`lib/api.js`, `lib/dom.js`, `lib/places-map.js` and `lib/category-colors.js` are live; the four
extracted views import from them, and `bookmark-toggle.js` imports `lib/api.js`. Nothing under
`WEB-INF/templates` builds a node by hand any more:
`document.createElement` appears once in the tree, inside `el()`. A classic script cannot
`import`, so `lib/` is only usable from a module.

**A page announces what its modules import.** Next to a page's module script there is one
`<link rel="modulepreload">` per imported module, the imports of its imports included, and the layout
announces those of its own scripts. Without the list the browser finds them one round at a time.
Adding or removing an `import` means updating the pages that load that module: `PageScriptsTest`
compares each list with the real imports and names the page and the modules when they differ.
Addresses always go through `@{/js/...}`, never written by hand
([why](frontend-stack.md#static-assets-outside-live-reload)).

`lib/category-colors.js` is the single reader of the category tokens: it maps each `PlaceCategory`
to its `--category-*` custom property (declared in `brand.css`) and resolves it with
`getComputedStyle` at runtime, so no view carries a hex. Both maps import it — `places-list.js` for
the marker badges and `place-import.js` for the importer's circle markers.

`lib/places-map.js` is the answer to "how is a place drawn on a map", and it replaced three
hand-built copies of the same `L.divIcon` + `L.marker` pair and three copies of the
directions URL: the category icon as a Lucide name, an SVG element or markup
(`categoryIconName`, `categoryIconNode`, `categoryIconHtml`), the "Cómo llegar" link built
from the place's name and address, or its coordinates when it has no address (`directionsUrl`,
`directionsLink`; `Directions.java` is the same rule for the server templates), and `buildMarker()`,
which returns a marker that is **not** added to a map -- callers chain
`.addTo(map).bindPopup(popup)`. Its `name` option is required, and without it the call throws:
Leaflet makes the pin a focusable button with no name. A place's pin carries the place's name, a
stop's pin what `stopName()` returns ("Parada 1: MALBA"). Its `badge` option is a DOM Element, not markup: Leaflet 1.9
appends an `Element` passed as `divIcon({ html })`, which is why no view hands Leaflet HTML
any more. The two icon tables that used to live in `plans-detail.js` and `places-list.js`
are the one table here.

`lib/kept-form.js` keeps what someone typed when the server refuses a form because the page went
stale or the session closed. `layouts/base.html` loads it everywhere, so a form only opts in:

- `<form data-keep-form>` keeps its named, visible fields on submit and puts them back, once, when the
  form with the same `action` opens after the refusal. Each field gets `input` and `change`, and a
  toast says it, only if something came back different from what the page shows. Any other page that
  follows the submit means it was processed, and forgets it.
- A form of a signed-in person **must** carry `data-keep-owner` with the account id
  (`th:data-keep-owner="${owner.id}"`): with another account in the same tab nothing is shown.
- State outside a visible field (a hidden value, a list Vue owns) goes through the function, called
  after the page's own listeners are ready, instead of `data-keep-form`:
  `keepForm(form, { save: () => value, restore: (value) => {} })`. `value` has to survive JSON.
  `restore` returns `false` when `value` is what the page already shows, so that alone shows no toast; any
  other return counts as recovered. `pages/profile-edit.js` is the example.
- Passwords, files and hidden fields are never kept, and neither is a secret in `save`. It lives in
  this tab's `sessionStorage`, one form at a time, and signing out clears it. Only native submits: a
  form sent with `apiFetch` never leaves the page, so it has nothing to recover.

`lib/kept-drafts.js` covers the case that is left: an `apiFetch` page whose session ended, where signing in
means leaving. `keepDrafts(path, owner, drafts)` when the person follows the sign-in link, and
`takeDrafts(path, owner)` once when the page opens again. It shares the slot, and so the rules, of
`kept-form.js`. `pages/plans-detail.js` is the only user.

`lib/plan-draft.js` is the third and last case: the plan wizard of `pages/places-list.js`, whose draft is
saved on every change and survives until the plan exists, someone discards it or signs out. It has a
slot of its own, because a reload or a visit to another page must not forget it.

Vendored files follow their serving path: a script goes in `resources/core/js/` and a
stylesheet in `resources/css/`, because `/js/*` and `/css/*` are what the templates request.
A vendored stylesheet's relative `url()` targets go beside it -- `leaflet.css` asks for
`url(images/marker-icon.png)`, so Leaflet's five PNGs sit in `resources/css/images/` next to
it.

Naming: files `kebab-case.js` matching their view, functions `camelCase`, event handlers
prefixed `on`, module-level constants `UPPER_SNAKE`, `data-*` attributes `kebab-case`.

## The gate

```powershell
.\scripts\gate.ps1 js            # report only; exit 0
.\scripts\gate.ps1 js -Strict    # exit 1 on any FAIL rule; what CI runs
.\scripts\js-check.ps1 -Strict   # the checker on its own
```

A grep gate, not a linter: it reads templates and project JS, never touches the files, and
matches the shapes below. It is deliberately narrow -- a rule that needs a parser stops
being cheap enough to trust. It walks `resources/core/js` recursively, so a module under
`pages/` or `lib/` is checked exactly like a template's inline script.

| Rule | Severity | Catches |
| :--- | :--- | :--- |
| **JS01** | FAIL | `[[${`, `[[@{`, `[(${`, `[(@{` inside a `<script>` without `th:inline="javascript"` |
| **JS02** | FAIL | `var` declarations (comments excluded) |
| **JS03** | FAIL | `bindPopup(` opening with a quoted string, line break included |
| **JS04** | FAIL | `alert(` outside comments |
| **JS05** | FAIL | `innerHTML` assigned anything but a literal |
| **JS06** | INFO | an inline `<script>` over 20 lines |
| **JS07** | FAIL | a `<script src>` or stylesheet `<link>` on an `http(s)://` origin |

INFO rules never fail the gate, with or without `-Strict`: they mark structure to fix when
the file is open anyway, not defects. A FAIL rule, on the other hand, is a red build --
CI runs the gate with `-Strict`.

### What the gate cannot see

- `bindPopup(popupText)` -- the popup expression assigned to a variable first. The gate reads
  the call site, so it cannot tell a node from a string there. `pages/plans-detail.js` hid the
  tree's last HTML popup this way until phase 4; review R7 by eye on any marker code.
- `v-for` without `:key`, focus handling, `role`/`tabindex`: R10 is review-only.
- `@import` and `url()` inside a stylesheet: JS07 reads HTML tags, so a remote asset pulled
  in by CSS is invisible to it.
- Anything inside `v-html`, `insertAdjacentHTML` or a `data:` URL.
- `Vue.createApp` with `data()`: R1 is review-only. The tree has none left, but the gate
  would not see one coming back.
- A remote asset the gate cannot read: it matches `<script src>` and stylesheet `<link>` tags
  in templates, so a URL assembled in JavaScript or injected by another script still gets
  through. The shapes it does read are FAIL since phase 6, so the regression path that
  matters -- a new page copying an old CDN tag -- is closed.

### Current debt

The contract landed on a baseline of **72 FAIL, 21 INFO** -- every FAIL row was the backlog.
Each phase lowers it; this table is the live count.

| Rule | Findings | Where |
| :--- | ---: | :--- |
| JS01 | 0 | shipped in phase 1 |
| JS02 | 0 | shipped in phase 4: `avatar-picker`, `layouts/base`, `landing`, `navbar-menu` |
| JS03 | 0 | shipped in phase 1 |
| JS04 | 0 | shipped in phase 2 |
| JS05 | 0 | preventive: no `innerHTML` in the tree today |
| JS06 | 6 | `layouts/base` 31 and 73 lines, `navbar-menu` 36, `landing` 26 and 42, `plans/detail` 27 |
| JS07 | 0 | shipped in phase 5: Leaflet js + css, Bootstrap 5.3 and Lucide all local. FAIL since, so a reintroduced CDN tag is a red build |

**0 FAIL, 6 INFO.** The `lint` job in `.github/workflows/ci.yml` runs the gate with
`-Strict` in its `Frontend JS contract` step, before the Maven build, so a FAIL rule is a
red build; the six INFOs above are the whole remaining report.

Phase 3 paid back what phases 1 and 2 borrowed: the four big views carried 1164 lines of
inline JavaScript between them (`places/list` 532, `plans/detail` 322, `place-import` 215,
`public` 95) and JS06 does not flag any of them now.

Phase 4 left inline scripts that are all structurally large, such as the navbar menu and two
sections of the landing page. The avatar picker has since moved to `pages/profile-edit.js`. They are not "ordinary
pages" waiting for a move; each is a self-contained component, and extracting it means giving
it a module of its own. `login` and `home` left the budget by declaring their state in
`setup()` instead of a `data()` object.

The 42 `var` declarations in those four scripts closed in the same phase: the bindings are
`const`, and `let` only where the value is assigned again -- the nine loop counters plus the
`stored`/`inOpener` accumulators. Nothing about the behavior changed, which is why the sweep
was worth doing before the components move: the extract is a move, and a move on top of a
rewrite is two changes to review at once.

## Migration order

Each phase is independently shippable and independently reviewable.

| Phase | Work | State |
| :--- | :--- | :--- |
| 0 | This document + the gate | shipped: 72 FAIL, report only |
| 1 | Fix every JS01 and JS03: `data-*` bridge, DOM popups | shipped: FAIL 72 -> 50 |
| 2 | Ship `lib/api.js`, migrate the API `fetch` calls, replace the 8 `alert()`s with an inline error surface | shipped: JS04 0, FAIL 50 -> 42 |
| 3 | Extract `places/list`, `plans/detail`, `place-import`, `plans/public` to `pages/`; ship `lib/dom.js` and consolidate every popup on it | shipped: JS06 11 -> 7 |
| 4 | Convert the 8 remaining Options API views to `setup()`: `place-form`, `places`, `user-form`, `users`, `login`, `new-user`, `home`, `plans-detail.js`. Rename each root to `#<view>-app`, E2E page objects included | shipped: R1 and R2 satisfied, JS06 7 -> 4 |
| 5 | Vendor Leaflet (js + css); extract `buildMarker()` to `lib/places-map.js`; resolve the Bootstrap/Font Awesome conflict in `plans/detail` | shipped: JS07 10 -> 0, every asset served from `/js/` or `/css/` |
| 6 | Flip CI to `.\scripts\gate.ps1 js -Strict` | shipped: `Frontend JS contract` step in the `lint` job, 0 FAIL. JS07 promoted from INFO to FAIL, so a remote asset is a red build, not a report |

## Two things that are not JavaScript, but block the claims above

1. **The site does not work without JavaScript.** `layouts/base.html` sets
   `html { visibility: hidden }` and only an inline script reveals it, with no `<noscript>`
   fallback. For that reason, rule 3 of guide-vue.md ("the form still posts when the script
   fails to load") and rule 1 of guide-css-js.md are both false today. Either add the
   `<noscript>` un-hide or stop claiming progressive enhancement in the guides.
2. **A `defer` on an inline `<script>` is ignored.** `layouts/base.html` puts `defer` on
   inline scripts; the attribute only orders *external* scripts, so the ordering those
   comments describe is not the ordering the browser applies.
