# Frontend Stack

This document explains the frontend stack of the project: **why** each piece
exists, **when** to use it, and the conventions the team must follow when
touching views.

## The golden rule

The server is the single source of truth. **All business logic lives in Java**
(domain / services). The frontend only renders, and rendering happens with
Thymeleaf + Tailwind: HTML produced by the server, styled with utility classes.

Vue.js adds client-side interactivity, and it follows one rule:

| I need to...                                              | Use                         | Because |
| :-------------------------------------------------------- | :-------------------------- | :------ |
| Render a page / reuse markup                              | Thymeleaf (templates)       | Views are server-rendered HTML |
| Style it                                                   | Tailwind (in the browser)   | Utility classes, no build step |
| Interactive forms / reactive state / component logic       | **Vue.js** (client-side)    | Reactive data binding, component model, progressive enhancement |

**Choice rule:** before adding interactive behavior, ask *"can the server answer
this?"*. If yes, use Thymeleaf and keep the logic in Java. Only when the state
belongs to the browser session (form submission, loading states, reactive UI)
use Vue. Never make Vue the platform , Thymeleaf is the foundation.

## 1. Thymeleaf , the views

- Templates live in `src/main/webapp/WEB-INF/templates/`, resolved by path:
  a controller returning `"pages/auth/login"` maps to
  `WEB-INF/templates/pages/auth/login.html`.
- Organization: `layouts/` (page chrome + `layout(content)` decorator),
  `components/` (reusable fragments), `pages/` (full pages grouped by feature).
- Pages opt into the layout: `th:replace="~{layouts/base :: layout(~{::main})}"`.
- Reusable regions are declared as fragments, e.g.
  `<div id="login-form-area" th:fragment="loginForm">`.
- The theme works in the browser: Thymeleaf's `ViewResolver` is configured with
  `TemplateMode.HTML` (natural templates , the file opens fine in a browser
  without the server).

## 2. Tailwind , the styles (in the browser)

- There is **no build step and no Node**: the vendored
  `@tailwindcss/browser` script (`resources/core/js/tailwind-browser.js`)
  scans the rendered DOM and generates the CSS on the fly.
- `layouts/base.html` loads it with `defer` and an inline script keeps `html { visibility:
  hidden }` until the **generated** stylesheet exists. The signal is the `! tailwindcss vX.Y.Z`
  banner in the `<style>` the compiler appends to `head`; the `@theme` source block in the page
  is not the generated CSS and says nothing about the utilities being ready.
- The compiler is requested with `fetchpriority="high"`: a `defer` script downloads last by
  default, and the page is waiting for it.
- After one second of waiting, a plain "Cargando…" notice covers the blank page. If the styles
  are not coming, the page is revealed without them: at once when the script fails to download,
  1 s after it loads without producing CSS, and 20 s in when the download hangs. That last limit
  is above what a slow 3G phone needs (3 to 13 s), so being slow is not enough to see the page
  unstyled.
- `brand.css` gives every `<svg>` without a `width` a fallback size, in a cascade layer declared
  before Tailwind's, so any size utility wins over it.
- Every Vue root also carries `v-cloak`: Vue templates are server-rendered and would otherwise
  paint their `v-if` blocks and `{{ }}` placeholders before `mount()`. It has its own limit: a
  leftover `v-cloak` is stripped 10 s after the page is revealed.
- Write utility classes directly in the Thymeleaf templates.
- The **production image** ships the utilities already compiled as `css/tailwind.css`
  (`scripts/compile-styles.sh`, [deployment.md](deployment.md)), without the compiler or the wait
  above. The script reads the class names from the templates, the page scripts and the Java sources,
  so write each class whole: a name glued together at run time (`'bg-' + color`) works in development
  and is missing in production.
- To upgrade, replace the vendored file with a newer build and set the same version in
  `scripts/compile-styles.sh`:
  ```shell
  curl -o src/main/webapp/resources/core/js/tailwind-browser.js \
    https://cdn.jsdelivr.net/npm/@tailwindcss/browser@4.3.3/dist/index.global.js
  ```

## 3. Vue.js , client-side interactivity

Vue (`resources/core/js/vue.global.prod.js`) handles interactive forms and reactive UI. Each page
mounts its own Vue app independently, using Thymeleaf to render initial HTML and Vue to enhance it.
The layout does not load it: a page that mounts an app asks for it inside its `<main>`, before the
script or module that reads the `Vue` global. When only modules read it, the tag carries `defer`, as
those of Leaflet and Lucide do: deferred scripts still run in order and before the modules, and the
page is shown without waiting for them. An inline script needs the tag without `defer`.
`PageScriptsTest` fails when a page uses Vue without loading it, or loads it without using it.

### Conventions used in this project

**Progressive enhancement.** Forms keep their native `th:action` / `method="POST"`
so they work without JavaScript. Vue enhances them with loading states and
reactive UI. The server handles all business logic:

```html
<div id="login-app" th:attr="data-error=${error}">
  <form @submit.prevent="submit" action="#" th:action="@{/admin/validate-login}" method="POST">
    <input v-model="email" name="email" type="email" />
    <button :disabled="loading">Sign in</button>
  </form>
</div>

<script th:src="@{/js/vue.global.prod.js}"></script>
<script>
  const { createApp, ref } = Vue;

  createApp({
    setup() {
      const data = document.getElementById('login-app').dataset;
      const email = ref('');
      const error = ref(data.error || '');
      const loading = ref(false);
      const form = ref(null);
      const submit = () => {
        if (loading.value) return;   // guards Enter as well as a second click
        loading.value = true;
        form.value.submit();         // POST nativo del browser
      };
      return { email, error, loading, form, submit };
    }
  }).mount('#login-app');
</script>
```

**Server data enters through `data-*` on the root.** Thymeleaf writes the attribute, the
browser decodes it, and `setup()` reads `dataset`. Never `[[${...}]]` inside `<script>`: that
is HTML-escaped text, so `&` arrives as `&amp;` and a newline ends the string literal. See
[guide-js.md](guide-js.md) R3.

**Error handling.** The server returns the page with `error` in the model, the template puts
it on the root as `data-error`, and Vue renders it with `v-if="error"`. No client-side HTML
parsing needed.

**Loading states.** Vue's reactive `loading` property disables buttons and shows
feedback during submission , no round-trip flicker. The handler checks the flag too, because
`:disabled` alone does not stop a submit fired by Enter.

**Each page is independent.** Every template mounts its own Vue app. Pages
without interactivity don't load Vue at all. Vue is optional per page.

### When to use Vue vs plain JS vs Thymeleaf

| Scenario | Approach |
| :--- | :--- |
| Render data from server | Thymeleaf (`th:text`, `th:field`) |
| Style with utility classes | Tailwind (in templates) |
| Simple form with no errors/loading | Plain HTML (no JS needed) |
| Form with loading state / inline errors | Vue (`v-model`, `@submit`, `ref`) |
| Timer / clock / reactive updates | Vue (`ref()`, `setInterval`) |
| Complex multi-step form | Vue component with multiple `ref()` |
| Shared state across components | Add Pinia (when needed) |

## 4. Development live reload

`jetty:run` starts a controller that answers `GET /reload/version` with
a token built from the boot id plus signatures of:

- `WEB-INF/templates/**/*.html`
- `resources/core/js/**/*.js`

`layouts/base.html` polls it in an inline loop; when the token changes it
reloads the page. **Templates and vendored JS reload live; Java changes still
require a `mvn clean jetty:run` restart.** The controller is inert in the
Docker WAR (it detects it is not running from a source checkout).

### Static assets outside live reload

With live reload, scripts and stylesheets keep their plain address (`/js/lib/api.js`) and are
revalidated on every load (`Cache-Control: no-cache`), and templates are read again on every request.

Anywhere else, `BaseWebConfig` puts a version in the path (`/js/<version>/lib/api.js`), the browser
keeps the file for a year without asking again, and the template cache is on.

- There is one version for everything under `/js` and `/css`, computed at startup from the files
  (`AssetVersion`): it changes when one of them changes, not on every restart.
- Templates write `@{/js/...}` and get the version for free. The relative `import` of a module and
  the relative `url()` of a stylesheet carry it, because it is part of the path. **Never write
  `/js/...` by hand**: the same module would load twice, each copy with its own state
  (`PageScriptsTest` checks it).
- A version that is not the current one answers 404, which is not cached. The plain address still
  works and is revalidated.
- Images and `manifest.json` have no version: avatar and cover addresses are stored in the database
  and posted in forms.

To see the app this way from a checkout, turn live reload off with `-Dlive.reload=false` (or the
environment variable `LIVE_RELOAD=false`):

```shell
mvn jetty:run -Pdev "-Dlive.reload=false"
```

The version is computed at startup, so an edited file needs a restart in this mode.

## 5. Testing the stack

- **Unit tests** (`presentation`): Mockito , controllers use simple redirects,
  no branching on request headers.
- **MockMvc integration**: MockMvc tests verify redirects and view names.
  No custom header logic to test.
- **E2E (Playwright, real browser)**: Standard navigation assertions.
  `mvn test -Dtest=LoginViewE2E` runs them and requires PostgreSQL + the app up
  (`docker compose up -d`).

## 6. Vendored assets (pinned versions)

| File                                        | Source                                   | Size      |
| :------------------------------------------ | :--------------------------------------- | :-------- |
| `resources/core/js/tailwind-browser.js`     | `@tailwindcss/browser` 4.3.3 (jsdelivr)  | ~282 KB   |
| `resources/core/js/vue.global.prod.js`      | Vue.js 3.5.13 (jsdelivr)                 | ~158 KB   |
| `resources/core/js/leaflet.js`              | Leaflet 1.9.4 (unpkg)                    | ~147 KB   |
| `resources/css/leaflet.css`                 | Leaflet 1.9.4 (unpkg)                    | ~15 KB, plus `resources/css/images/` for its relative `url()` targets |
| `resources/css/fonts/josefin-sans-*.woff2`  | Josefin Sans v34, variable 400-700 (Google Fonts) | 28 KB latin, 21 KB latin-ext |
| `resources/css/fonts/bree-serif-*.woff2`    | Bree Serif v18 (Google Fonts)            | 10 KB latin, 7 KB latin-ext |

The two font families are declared in `resources/css/fonts.css` and licensed under the SIL OFL 1.1
(`resources/css/fonts/*-OFL.txt`). `latin-ext` is a file of its own with its `unicode-range`: the
browser downloads it only for a name that needs it. There is no italic: the only slanted text is in
the printed sheet, which uses the system font. The layout preloads the body font and nothing else.
To upgrade, open the `css2` address of Google Fonts for `Bree+Serif` and
`Josefin+Sans:wght@400..700` in a current browser, download the files it lists and copy their
`unicode-range`.

Font Awesome was dropped in favour of the vendored Lucide
(`resources/core/js/lucide.min.js`): a whole webfont for 16 glyphs, when the icon
set for the map and the category markers was Lucide already. Two icon languages in
one `<head>` is what the "Bootstrap / Font Awesome conflict" in
[guide-js.md](guide-js.md) referred to.

Bootstrap 5.3 was vendored too, for `plans/detail` only. It left with the design polish: its
unlayered reboot and `!important` utilities beat Tailwind and kept a second palette alive.
Dialogs are native `<dialog>` elements, and the shared pieces live in `brand.css`.

Pin upgrades: change one at a time, re-run the E2E suite, and update this table.
