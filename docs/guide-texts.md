# Guide: texts in two languages

Everything a person reads exists in Spanish and English. The page follows the browser; the switch in the
bar or the account menu wins over it and lasts a year (`VisitorLanguage`). What visitors write is never
translated.

`TranslationTest` fails when a text is missing in one language, when a key does not exist, and when a
file writes its own text. It only recognizes accents and some Spanish words, so `EnglishPagesE2E` also
opens the pages in English and fails on Spanish it finds on screen: add a new page to it.

## Where a text goes

| Written in | Goes in | Used as |
| :--- | :--- | :--- |
| Template | `src/main/resources/i18n/<topic>_es.properties` and `_en` | `[[#{topic.key}]]`, `th:title="#{topic.key}"` |
| Java | the same files | `Texts.get("topic.key", args...)` |
| Form annotation | the same files | `message = "{topic.key}"` |
| JavaScript | `resources/core/js/texts/<topic>.js` | `import t from './texts/<topic>.js'`, then `t.key` |

`<topic>` is the page or area (`auth`, `calendar`). A new file is picked up by itself. Every key starts
with its topic. Shared texts are in `layout` and `common`: look there before adding one. The sign-in and
sign-up pages (`auth`) and `bookmark-toggle.js` are the examples to copy.

## Rules

- **Data** goes in as `{0}`: `{0} places by {1}`. Never build a sentence by joining pieces: the order
  changes between languages.
- **Plurals:** `{0,number,#} {0,choice,0#places|1#place|1<places}`. In JavaScript, a function:
  `{ es: (n) => ..., en: (n) => ... }`.
- **Numbers:** `{0,number,#}` for counts, minutes and stop numbers; a bare `{0}` turns 1234 into
  `1,234`. It only takes a number: text goes in as `{0}`.
- **Straight apostrophes are not allowed** in `.properties`: write `’` (`Don’t`). A straight one eats the
  text after it. Date patterns are the exception; their key contains `.date.`.
- **A name in bold inside a sentence:** two keys, `.before` and `.after`, around the `<strong>`. Never
  `th:utext`.
- **Vue templates:** fixed text is `[[#{key}]]`. Text with Vue data comes from the script: return `t` from
  `setup()` and write `{{ t.stops(n) }}`.
- **Script that is not a module:** make it one, or pass the text in a `data-*` attribute, as
  `register.html` does.
- **`modulepreload`:** a page lists every module its scripts import, `texts/` included. `PageScriptsTest`
  says which one is missing.
- **Dates:** a pattern per language in a key (`common.date.day`), with `Languages.current()`. Name the
  month: `03/04` means two things. Times stay in 24 hours. In JavaScript, use `locale` from
  `lib/language.js` with `Intl`, `toLocaleString` and `localeCompare`.
- **Work that leaves the request** (a queued email) does not know the language: read the text before
  queueing it.
- **Sample data** has both languages in `sample-data/<city>.json`. Editing a sample place or plan keeps
  what the editor was reading and drops the other language.
- **Do not translate** log messages, exceptions only a developer sees, ids, classes, URLs or
  `data-testid`.
- **Do not change the Spanish.** The browser tests read it. If one is wrong, say so in the PR.

## Tests

Unit, integration and browser tests run in Spanish. `LanguageTest` and `LanguageE2E` cover English; add a
case there only for behavior, not for each text. A test that reads a text from a template file now reads
its key. A test that validates a form uses `new ValidationConfig().validator()`, as `AuthControllerTest`
does: with a plain `LocalValidatorFactoryBean` the message comes out as `{topic.key}`.

## Voice

Spanish is Argentine, with "vos": *Elegí*, *Probá*, *podés*. English is American, plain and short, with
contractions, and says *you*. Sentence case in both: *Create plan*, not *Create Plan*. Errors say what
happened and what to do, without *please* or *sorry*. English buttons start with a verb.

## Word list

| Spanish | English |
| :--- | :--- |
| Plan, plan sorpresa | Plan, surprise plan |
| Lugar, catálogo | Place, catalog |
| Parada, recorrido, itinerario | Stop, itinerary, itinerary |
| Horario fijo | Fixed time |
| Tramo, cómo se trasladan | Leg, how you get around |
| Dueño, editor, participante | Owner, editor, participant |
| Invitación, solicitud | Invitation, request to join |
| Sumarse / unirse | Join |
| Salir del plan | Leave the plan |
| Banear, quitar el baneo | Ban, unban |
| Público, privado | Public, private |
| Desactivado, activado | Deactivated, active |
| Clonar | Clone |
| Guardar un plan, Guardados | Save, Saved |
| Calificación, calificar | Rating, rate |
| Seguir, Siguiendo, seguidores | Follow, Following, followers |
| Planes públicos, Mis planes | Public plans, My plans |
| Explorar lugares | Explore places |
| Sorprendeme | Surprise me |
| Presupuesto, por persona, gratis, sin estimar | Budget, per person, free, not estimated |
| Iniciar sesión / Ingresar, Cerrar sesión, Crear cuenta | Sign in, Sign out, Create account |
| Correo, contraseña | Email, password |
| Administración, panel de admin | Admin, admin panel |
| Aviso, notificación | Notice, notification |
| Hoja para imprimir | Print sheet |
| Eliminar, quitar, deshacer | Delete, remove, undo |
| Probá de nuevo / Intentá de nuevo | Try again |
| El link | The link |
