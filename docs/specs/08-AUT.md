# [AUT] Auth de Usuarios (login, registro, recuperación de password)

> Trello: https://trello.com/c/AhEeTyf7
> **Note:** This is an SDD proposal. Implementation may change based on team decisions.

## Objetivo

Los usuarios finales crean su propia cuenta, inician sesión y recuperan su contraseña en
`/auth/**`, separado del flujo admin (`/admin/**`). El login de usuario vive en
`/auth/login`, no en `/admin/login`. Las rutas protegidas de usuario (`/places`, `/plans`)
sin sesión redirigen a `/auth/login`.

## Pre-requisitos

- [LOG] completado (Spring Security, sesiones, `User`, `LoginService.register`)
- **Modifica AC-07 de 01-LOG**: `/places` y `/plans` pasan de redirigir a `/admin/login`
  a redirigir a `/auth/login`. `/admin/**` sigue siendo admin-only.
- Los correos salen por el mismo SMTP que las invitaciones (`EmailConfiguration`, variables `SMTP_*`
  y `APP_BASE_URL`). Cómo se configura, y qué pasa sin SMTP, está en `docs/setup.md`, sección Email.

## Criterios de Aceptacion

| # | Criterio |
|---|----------|
| AC-01 | Un visitante puede crear cuenta desde `/auth/register` con email + password. Queda activa inmediatamente con rol `USER`, y el registro deja la sesión abierta (cae en `/explore`, sin pasar por `/auth/login`) |
| AC-02 | El email debe ser válido y la password mínimo 8 caracteres. Errores visibles en el form, uno solo por campo y siempre el mismo. Si la contraseña es corta o las dos no coinciden se avisa antes de enviar, en el campo y sin perder lo escrito; el servidor lo comprueba igual. El foco va al primer campo por corregir |
| AC-03 | Un email ya registrado no puede volver a registrarse (error en `/auth/register`). El aviso ofrece "Iniciá sesión con ese correo": lleva al login con el correo escrito y el mismo destino, sin poner el correo en la dirección |
| AC-04 | Login en `/auth/login` con email + password correctos de una cuenta activa → inicia sesión y redirige a `/` (usuario `USER`). Un `ADMIN` va a `/admin/home` |
| AC-05 | Login con credenciales inválidas → "Correo o contraseña inválidos." en `/auth/login`, igual en `/admin/login`. Con la contraseña correcta de una cuenta desactivada, el mismo form dice que la cuenta lo está (01-LOG, AC-05). El correo escrito vuelve al form, exista o no la cuenta, y el foco va a la contraseña. El correo no viaja en la dirección y se muestra una sola vez; la contraseña no vuelve nunca |
| AC-06 | Un `POST` sin un token CSRF vigente → 403, y no se repite solo después de entrar. Si lo mandó una página, el 403 es una página de PlanIt que dice qué pasó y lleva de vuelta: la sesión se cerró → iniciar sesión (en `/admin/**`, por el login de admin) y volver a la página donde se estaba, nunca a la dirección del `POST`; la sesión sigue pero la página quedó vieja → volver a abrirla; login, registro o recuperación → el form otra vez, con su destino; login o registro con la sesión ya iniciada → continuar; contraseña nueva → abrir de nuevo el link del correo; cerrar sesión → el botón para cerrarla, o que ya estaba cerrada. Funciona sin JavaScript. A un script le llega el 403 sin cuerpo |
| AC-07 | Recuperación de contraseña: en `/auth/login`, "¿Olvidaste tu contraseña?" lleva a `/auth/forgot-password`. Se escribe el correo y, si es de una cuenta activa, le llega un link para elegir una contraseña nueva. El link dura 30 minutos y sirve una sola vez; el correo y las pantallas lo dicen. Las cuentas `ADMIN` recuperan por el mismo camino |
| AC-08 | Con un correo bien escrito la respuesta es siempre la misma pantalla: "Si hay una cuenta con ese correo, te mandamos un link…", el correo que se escribió y qué hacer si no llega. No cambia si no hay cuenta, si está desactivada, si ya se mandó otro hace menos de un minuto o si el correo no pudo salir. Uno mal escrito vuelve al form con el error en el campo |
| AC-09 | `/auth/logout` invalida la sesión y redirige a `/auth/login` |
| AC-10 | Las rutas `/auth/**` están abiertas a **quien no sea admin**: un anónimo puede alcanzarlas sin sesión (si no nadie podría registrarse) y un `USER` las usa entera; un `ADMIN` que las cruce es redirigido a `/admin/home` |
| AC-11 | Rutas protegidas de usuario (`/plans`, `/plans/**`) sin sesión → redirigen a `/auth/login` (no a `/admin/login`). Si lo que se abrió es una página, el login la lleva como destino y entrar o crear la cuenta termina ahí (AC-15). Un pedido que no abre una página (un `POST`, la API, un `fetch`, una ruta que no contesta a `GET`) va al login sin destino. Una URL que ningún controller atiende responde 404, no el login |
| AC-12 | `/admin/**` requiere rol `ADMIN` **sin excepción**, `/admin/home` incluido. Solo `/admin/login` y `/admin/validate-login` quedan abiertos, porque son el punto de entrada. Sin sesión, una página de `/admin/**` pasa por `/admin/login` y vuelve a la que se abrió, también después de un login fallido |
| AC-13 | Navbar sin sesión: link "Login" → `/auth/login` y "Register" → `/auth/register`. Con sesión: logout. Los items de menú (brand, "Users", "Explore", "Plans") se deciden por el **área** visitada: la variante admin solo dentro de `/admin/**`, la de usuario en el resto, aunque la sesión sea de `ADMIN`. El logout sigue decidido por rol |
| AC-14 | Un `ADMIN` que entre a `/admin/**` funciona normal; un `USER` y un `ADMIN` que cruzan la línea entre las dos superficies (**no** un anónimo: `/admin/login` tiene que seguir rindiendo) son devueltos a su propio home, no con un 403. Quien no es `ADMIN` y abre cualquier dirección de `/admin/**` lee ahí "Esa sección no está disponible para tu cuenta.", una sola vez y con la misma respuesta exista o no esa dirección; el `ADMIN` que vuelve de `/auth/**` y lo que pide un script no llevan aviso. Por lo mismo, un destino dentro de `/admin/**` solo se sigue si quien entra es `ADMIN`: el resto va directo a su landing |
| AC-15 | El destino (`?redirect=`) sobrevive a cada salto: los links entre login y registro, los dos links de acceso del navbar, un login fallido, un registro con errores de validación, uno con el email duplicado y la ida y vuelta por la recuperación de contraseña (el link que llega por correo no lo lleva). Entrar o crear la cuenta termina en ese destino; con sesión activa, `/auth/login` también lo sigue. Solo se aceptan rutas internas (`LoginRedirects.isSafeInternalPath`): con cualquier otra cosa el parámetro se descarta y manda el landing. Las páginas de login y registro no son un destino |
| AC-16 | Si el destino es un plan compartido (`/plans/{id}/public`), login y registro explican por qué se está ahí. Plan público: lo nombran y dicen qué sigue (sumarse, clonar o solo volver). Plan privado: "Este plan es privado. Iniciá sesión o creá una cuenta para ver el resumen y pedir acceso.", sin el nombre ni ningún otro dato. Plan inexistente u otra página: sin aviso y sin error. Un plan desactivado cuenta como inexistente (25-PABM, AC-14) |
| AC-17 | Abrir el link no lo gasta ni inicia sesión: muestra de qué cuenta es y pide la contraseña nueva dos veces. El token sale de la dirección apenas se abre |
| AC-18 | La contraseña nueva tiene mínimo 8 caracteres, como en el registro y el perfil, y las dos tienen que coincidir. Los errores se ven en el campo, antes de enviar y sin perder lo escrito, y el link sigue sirviendo |
| AC-19 | Guardar la contraseña nueva reemplaza la anterior, gasta el link, cierra **todas** las sesiones de la cuenta, avisa por correo que la contraseña cambió y termina en `/auth/login` con "Cambiaste tu contraseña. Ingresá con la nueva." |
| AC-20 | Un link vencido, usado, reemplazado por otro más nuevo o mal copiado muestra "Este link venció o ya se usó" con un botón para pedir otro (HTTP 410). Lo mismo si después de pedirlo la cuenta se desactivó, cambió de correo o cambió de contraseña por otro camino |
| AC-21 | Sale como mucho un correo por minuto para cada cuenta. El último link que salió es el único que vale |
| AC-22 | Sin SMTP, el link queda en el log solo en desarrollo; en cualquier otro despliegue el log avisa que falta configurar el correo, sin el link |
| AC-23 | Login, registro y recuperación abren con el foco en su campo principal. No se le saca a quien ya lo movió, y en una pantalla táctil solo se pone en un campo por corregir. Vale para toda página que use `autofocus` (`layouts/base.html`) |
| AC-24 | Lo que se había escrito en el registro, en la recuperación o en el perfil vuelve al form cuando se lo abre después de un envío rechazado por AC-06 o por una sesión cerrada, y un aviso lo dice solo si volvió algo distinto de lo que la página muestra. Vive solo en esa pestaña. Nunca incluye contraseñas ni campos ocultos, se borra al guardar bien y al cerrar sesión, y no se le muestra a otra cuenta |
| AC-25 | Hasta 20 envíos cada 10 minutos por visitante en cada uno de estos forms: los dos logins, el registro y la recuperación. El siguiente recibe un 429 con "Demasiados intentos" y no llega a probar la contraseña ni a crear la cuenta. Se cuenta por la dirección que anota el proxy, no por cuenta: bloquear una cuenta dejaría a cualquiera afuera de la suya. Apagado en desarrollo |

## Escenarios de Test

### Tests Unitarios (`presentation/auth/AuthControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-01 | `showLogin()` devuelve vista `pages/auth/user/login` | n/a |
| U-02 | `showLogin()` con `error` agrega atributo `error` al model | AC-05 |
| U-03 | `showRegister()` devuelve vista `pages/auth/user/register` con form vacío | n/a |
| U-04 | `register()` con datos válidos → inicia sesión y redirige a `/explore` | AC-01 |
| U-05 | `register()` con email inválido → error de validación en `email` | AC-02 |
| U-06 | `register()` con password < 6 chars → error de validación en `password` | AC-02 |
| U-07 | `register()` con email duplicado → vuelve a `register` con error, y el login siguiente trae ese correo una sola vez | AC-03 |
| U-11 | `register()` con destino interno → inicia sesión y redirige a ese destino | AC-15 |
| U-12 | `register()` con llaves en el destino → van escapadas (en una vista `redirect:` serían variables) | AC-15 |
| U-13 | `register()` con destino externo → landing | AC-15 |
| U-14 | `showLogin()` con sesión activa y destino → redirige al destino | AC-15 |
| U-15 | `showLogin()` hacia un plan privado → el model solo dice que es privado | AC-16 |
| U-16 | `showLogin()` hacia un plan inexistente → formulario sin aviso, con el destino intacto | AC-15, AC-16 |
| U-21 | Contraseña vacía, con espacios o corta → un solo error, siempre el mismo | AC-02 |

La recuperación tiene sus propias clases: `infrastructure/user/RecoverPasswordServiceTest.java` (lo
que pasa fuera de la request), `infrastructure/email/PasswordResetNotifierTest.java` (los correos y
el log) y `domain/user/PasswordResetTest.java`.

| # | Test | AC que cubre |
|---|------|-------------|
| U-08 | El correo no se busca dentro de la request, así que la respuesta no depende de si tiene cuenta | AC-08 |
| U-09 | Un correo que no pudo salir se anota sin el link ni el destinatario | AC-08 |
| U-10 | Una falla en segundo plano o la cola de correos llena no cambian la respuesta, y el cierre de las sesiones no depende de que salga el aviso | AC-08, AC-19 |
| U-17 | Sin SMTP: en desarrollo el link va al log; si falta cualquiera de las dos condiciones, solo un aviso sin el link | AC-22 |
| U-18 | Con SMTP: el link usa `APP_BASE_URL` y el correo dice cuánto dura; el aviso de contraseña cambiada | AC-07, AC-19 |
| U-19 | Alcanza con configurar `SMTP_HOST` para que los correos salgan | AC-22 |
| U-20 | Un link vence media hora después de pedirlo | AC-07 |

### Página vieja o sesión cerrada (`integration/StalePageTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-36 | Un form protegido sin sesión → "Tu sesión se cerró" con el login que corresponde y la vuelta a la página del form, con query string y acentos | AC-06 |
| I-37 | Una página de otro sitio, o que no se puede abrir → el login sin destino | AC-06 |
| I-38 | Con sesión → "La página quedó vieja" y el link a esa página; en el login, "Ya iniciaste sesión" y el destino | AC-06 |
| I-39 | Login (los dos), registro y recuperación → el form otra vez con su destino; el login trae el correo y nunca la contraseña | AC-06, AC-15 |
| I-40 | Contraseña nueva → abrir de nuevo el link del correo, sin repetir lo escrito en la página | AC-06 |
| I-41 | Cerrar sesión sin sesión → "Tu sesión ya estaba cerrada"; con sesión → el botón que sí la cierra | AC-06 |
| I-42 | El envío rechazado no guarda nada | AC-06 |
| I-43 | La API y los pedidos de un script siguen recibiendo el 403 sin cuerpo | AC-06 |

### Límite de intentos (`integration/SignInLimitTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-44 | Pasado el límite, cada form responde 429 y dice que hay que esperar; a los 10 minutos vuelve a andar | AC-25 |
| I-45 | Inventar el principio de `X-Forwarded-For` no reinicia la cuenta, y otro visitante no la comparte | AC-25 |
| I-46 | Abrir el form no se limita nunca | AC-25 |

### Tests de Integracion (`integration/AuthControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-01 | `GET /auth/register` → 200, vista registro | n/a |
| I-02 | `POST /auth/register` válido → redirige a `/explore` con la sesión ya abierta (la misma sesión alcanza `/plans` sin loguearse de nuevo) | AC-01, AC-04 |
| I-03 | `POST /auth/register` email duplicado → 200, vista registro con error | AC-03 |
| I-04 | `POST /auth/validate-login` credenciales válidas → redirige a landing de usuario | AC-04 |
| I-05 | `POST /auth/validate-login` credenciales inválidas → redirige a `/auth/login?error=true` | AC-05 |
| I-06 | `POST /auth/validate-login` de una cuenta desactivada con su contraseña → el login, sin `error=true`, dice que está desactivada, una sola vez; en `/admin/login` también. Con otra contraseña, la misma respuesta que un correo sin cuenta | AC-05 |
| I-07 | `POST /auth/validate-login` sin CSRF → 403 | AC-06 |
| I-34 | Login fallido y volver al form → el correo está escrito, el destino sigue y la página es la misma con una cuenta que no existe; al abrirla otra vez ya no está. En `/admin/login` también (`LoginControllerTest`) | AC-05, AC-15 |
| I-10 | `POST /auth/logout` → redirige a `/auth/login`, sesión invalidada | AC-09 |
| I-11 | Cada ruta que mapea un controller y no es pública, sin sesión → redirige a `/auth/login`; una URL sin controller (`/nope`, `/places`) → 404 | AC-11 |
| I-12 | `GET /plans` sin sesión → redirige a `/auth/login` | AC-11 |
| I-13 | `GET /admin/users` sin sesión → redirige a `/admin/login` (sin cambios) | AC-12 |
| I-14 | `GET /auth/login` sin sesión → el navbar tiene link a `/auth/register` | AC-13 |
| I-15 | `GET /` con sesión `USER` → el navbar tiene form de logout a `/auth/logout` | AC-13 |
| I-16 | `GET /admin/users` con la sesión creada por `POST /auth/validate-login` de un `ADMIN` → 200, no 403: el login por el form de usuario lo deja en `/admin/home` y con los permisos admin intactos | AC-04, AC-14 |
| I-17 | `GET /auth/forgot-password` → 200, vista recuperación con el form ya bound (el botón `#btn-recover` renderiza) | n/a |
| I-18 | `GET /explore` con sesión `ADMIN` → navbar de usuario (link a `/explore`, sin link a `/admin/users`) | AC-13 |
| I-19 | `GET /admin/home` con sesión `ADMIN` → navbar admin (link a `/admin/users`, sin link a `/explore`) | AC-13 |

El destino y su aviso tienen su propia clase, `integration/SharedPlanLoginTest.java`:

| # | Test | AC que cubre |
|---|------|-------------|
| I-20 | `GET /auth/login` y `/auth/register` con destino → va en el form, en el link a la otra página y en los del navbar; el navbar de cualquier página lleva la vuelta también en "Crear cuenta gratis" | AC-15 |
| I-21 | `POST /auth/register` con destino → redirige ahí, con su query string | AC-15 |
| I-22 | `POST /auth/register` con error de validación o email duplicado → conserva destino y aviso | AC-15, AC-16 |
| I-35 | `POST /auth/register` con email duplicado → el aviso lleva al login con el destino, y ese login trae el correo | AC-03, AC-15 |
| I-23 | `POST /auth/validate-login` fallido con destino que trae query string → vuelve entero en `redirect` | AC-15 |
| I-24 | Destino externo, `//`, con `\` o con caracteres de control → se descarta en login y registro | AC-15 |
| I-25 | Destino a un plan público → aviso con el nombre y lo que sigue | AC-16 |
| I-26 | Destino a un plan privado → aviso sin ningún dato; plan inexistente u otra página → sin aviso | AC-16 |

La vuelta a la página protegida que se abrió sin sesión, `integration/ReturnAfterLoginTest.java`:

| # | Test | AC que cubre |
|---|------|-------------|
| I-27 | Abrir una página protegida (`/plans`, `/plans/calendar`, `/profile`, `/notifications`, …) sin sesión y entrar → esa página, con su query string | AC-11, AC-15 |
| I-28 | El login que se abre lleva la página en el form y en el link a registro; crear la cuenta también termina en ella | AC-11, AC-15 |
| I-29 | `POST`, `PUT`, `HEAD`, la API y un `GET` a una ruta que no lo contesta → login sin destino | AC-11 |
| I-30 | Lo que pide un script, o una dirección que no es una ruta interna segura → login sin destino | AC-11, AC-15 |
| I-31 | Una página que no existe → 404, no el login | AC-11 |
| I-32 | Una página de admin sin sesión → `/admin/login` y de vuelta a ella, también después de un login fallido; sin destino, `/admin/home` | AC-12 |
| I-33 | Un destino de `/admin/**` para quien no es `ADMIN` → su landing, por los dos logins | AC-14 |

La recuperación también, `integration/PasswordRecoveryTest.java`, con un reloj que se puede adelantar
y un buzón en memoria en lugar del SMTP:

| # | Test | AC que cubre |
|---|------|-------------|
| R-01 | El link llega por correo y no aparece en la pantalla; la contraseña de siempre sigue sirviendo | AC-07 |
| R-02 | Correo con cuenta, sin cuenta, con cuenta desactivada y pedido dos veces → la misma pantalla | AC-08 |
| R-03 | Correo mal escrito → error en el campo | AC-08 |
| R-04 | Dos pedidos en el mismo minuto → un solo correo, y ese link sigue vivo | AC-21 |
| R-05 | Pedir otro pasado el minuto → el anterior deja de servir | AC-20, AC-21 |
| R-06 | La cuenta de la plataforma no recibe links | AC-07 |
| R-07 | Abrir el link: dirección limpia, sin el token en el HTML, `Referrer-Policy: no-referrer`, `Cache-Control: no-store`, sin iniciar sesión y sin gastarlo | AC-17 |
| R-08 | Link vencido → 410 con el botón para pedir otro; a los 29 minutos todavía sirve | AC-20 |
| R-09 | Link alterado o `/auth/reset-password` sin link → la misma pantalla que uno vencido | AC-20 |
| R-10 | Cuenta desactivada, con otra contraseña o con otro correo después del pedido → el link ya no sirve | AC-20 |
| R-11 | La contraseña nueva entra, la anterior no, y sale el aviso por correo | AC-19 |
| R-12 | Un `ADMIN` recupera igual | AC-07 |
| R-13 | Contraseña corta, demasiado larga o que no coincide → error en el campo, y el link sigue sirviendo | AC-18 |
| R-14 | El mismo link en otra pestaña, después de usarlo → 410; dos usos a la vez → uno solo gana | AC-19, AC-20 |
| R-15 | Se cierran todas las sesiones de la cuenta, también la que abrió el registro; las de otras personas no | AC-19 |
| R-16 | Con una sesión iniciada en el mismo navegador también se termina en el login | AC-19 |
| R-17 | Se puede eliminar un usuario con un link pendiente | n/a |
| R-18 | Los dos forms sin CSRF → 403 | AC-06 |
| R-19 | El destino va y vuelve por la recuperación; uno externo se descarta | AC-15 |

### Tests de Seguridad (`integration/SecurityConfigTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| S-01 | `GET /auth/login`, `/auth/register`, `/auth/forgot-password` sin sesión → 200 | AC-10 |
| S-02 | `GET /admin/users` con rol `USER` → redirige a `/` (su propio home), no 403 | AC-12, AC-14 |
| S-03 | `GET /admin/login` sin sesión → 200 (flujo admin intacto) | AC-12 |
| S-04 | `GET /places` con sesión `USER` → 200 | AC-11 |
| S-05 | `POST /auth/register` sin CSRF → 403 | AC-06 |
| S-06 | `GET /admin/home` con rol `USER` → redirige a `/`; con rol `ADMIN` → 200 | AC-12 |
| S-07 | `GET /auth/register` y `/auth/forgot-password` con rol `ADMIN` → redirige a `/admin/home` | AC-10, AC-14 |
| S-08 | `GET /auth/register` y `/auth/forgot-password` con rol `USER` → 200 | AC-10 |
| S-09 | `POST /admin/validate-login` sin CSRF → 403 (el handler compartido no convierte un fallo de CSRF en un redirect) | AC-06 |

### Tests de Integracion (`integration/AdminAreaNoticeTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-44 | `USER` en cualquier dirección de `/admin/**`, exista o no, abierta o mandada con un form → el feed con el aviso, que se muestra una vez | AC-14 |
| I-45 | Lo que pide un script no deja aviso, y sin token conserva su 403; un `ADMIN` en `/auth/**` y un anónimo en `/admin/**` siguen igual, sin aviso | AC-06, AC-12, AC-14 |

### E2E (`UserAuthViewE2E.java`)

Happy path completo, más los errores que un usuario puede alcanzar desde el navegador. La
integración sigue siendo la capa que cubre los rechazos que el navegador impide (ver la nota
sobre el email mal formado).

| # | Test | Flujo | AC que cubre |
|---|------|-------|-------------|
| E-01 | `shouldRegisterAndLandSignedInOnTheExplorePage` | `/auth/register` → crear cuenta → `/explore` con la sesión ya abierta (navbar de usuario completo) | AC-01, AC-04 |
| E-02 | `shouldChooseANewPasswordFromTheMailedLink` | pedir el link → abrirlo → una corta y una que no coincide, avisadas sin enviar → guardar → la sesión del otro dispositivo se cierra → login con la nueva → `/explore` | AC-07, AC-17, AC-18, AC-19 |
| E-03 | `shouldSignOutAndReturnToLogin` | registro (sesión abierta) → navbar "Logout" → `/auth/login` con el aviso de sesión cerrada | AC-09 |
| E-04 | `shouldTellTheUserTheEmailIsAlreadyRegistered` | registrar un email que ya existe → alerta en el form → "Iniciá sesión con ese correo" → login con el correo escrito → el destino | AC-03, AC-15 |
| E-05 | `shouldRejectAPasswordShorterThanEightCharacters` | password de 7 chars → error de campo sin enviar nada ni perder lo escrito; el foco queda en la contraseña | AC-02 |
| E-06 | `shouldNotSendAMalformedEmailToTheServer` | email mal formado → el navegador lo rechaza, el request no sale | AC-02 |
| E-07 | `shouldTellTheUserTheCredentialsAreWrong` | registro → logout → login con password incorrecta → alerta en `/auth/login?error=true`; el correo sigue escrito y el foco en la contraseña | AC-05 |
| E-08 | `shouldAnswerTheSameWhenTheEmailHasNoAccount` | recuperación con un correo sin cuenta → "Si hay una cuenta con ese correo…" | AC-08 |
| E-09 | `PublicPlanViewE2E` | link de un plan en celular → "Unirme al plan" → "Registrate acá" → un error de validación → cuenta creada → vuelve al plan (13-PVP, E-02) | AC-15, AC-16 |
| E-10 | `shouldOfferAnotherLinkWhenTheOneOpenedWasAlreadyUsed` | el link abierto en dos pestañas → la primera lo usa → la segunda y volver a abrirlo dicen "Este link venció o ya se usó" → "Pedir otro link" | AC-20 |
| E-11 | `shouldReturnToTheProtectedPageAfterSigningUpAndAfterSigningIn` | `/plans/calendar` sin sesión → login → "Registrate acá" → cuenta creada → `/plans/calendar`; en otro navegador, `/plans/calendar` → login → `/plans/calendar` | AC-11, AC-15 |
| E-12 | `shouldWarnAboutPasswordsThatDoNotMatchBeforeSending` | contraseñas distintas → aviso en el campo sin enviar nada → corregirla → cuenta creada | AC-02 |
| E-13 | `FirstLoadE2E` | con los estilos retenidos, el foco llega al mostrarse la página; no se le saca a quien ya lo movió; en pantalla táctil solo va al campo por corregir | AC-23 |
| E-14 | `shouldRecoverWhatWasTypedWhenThePageWentStale` | registro con la página vieja → "La página quedó vieja" → volver al form sin esperar a que termine de cargar → todo escrito menos las contraseñas → cuenta creada | AC-06, AC-24 |
| E-15 | `shouldKeepTheProfileChangesWhenTheSessionEnds` | perfil a medio editar con la sesión terminada → "Tu sesión se cerró" → login → el perfil con los cambios sin guardar; otra cuenta en la misma pestaña no los ve | AC-06, AC-24 |
| E-16 | `shouldTellADeactivatedAccountOnlyWithItsPassword` | cuenta desactivada: con otra contraseña, el error de siempre; con la suya, que está desactivada, y al recargar no se repite | AC-05 |
| E-17 | `shouldExplainThatThePanelIsNotForThisAccount` | un `USER` abre `/admin/users` y una dirección del panel que no existe → el feed con el mismo aviso, que al recargar no se repite | AC-14 |
| E-18 | `shouldOnlySayTheProfileWasRecoveredWhenSomethingCameBack` | perfil enviado sin cambios con la sesión terminada → login → sin aviso; con otro avatar elegido → vuelve y el aviso lo dice | AC-24 |

E-02 y E-10 no leen el correo: `ResetDatabase.seedPasswordReset` guarda por JDBC un link de token
conocido, así que la app no tiene ninguna puerta para los tests.

E-03 y E-07 asertan el texto que renderiza la vista, no la URL. Un assert de path pasa igual
contra la página de error, así que no distingue un logout de un fallo de login.

E-02 y E-07 hacen logout antes de volver a loguearse: el registro ya abre la sesión, y una
sesión viva haría inútil el intento de login.

El navbar del ADMIN en `/explore` (AC-13, la otra mitad del cambio) vive en
`PlacesViewE2E#shouldShowTheUserNavbarToAnAdminBrowsingTheExplore`: su arrange ya es
"sesión admin parada en /explore", que es exactamente el escenario reportado.

## Notas / decisiones de diseño

- **Dos superficies disjuntas por rol (AC-10/12/14)**: `/admin/**` es de `ADMIN` y `/auth/**` es de
  `USER`, así que cruzar la línea con sesión abierta devuelve al principal a su propio home. Hay
  tres excepciones, y las tres son forzosas: `/admin/login` y `/admin/validate-login` quedan
  `permitAll()` porque son el punto de entrada de la sesión de admin, y `/auth/register` +
  `/auth/forgot-password` tienen que quedar abiertas para anónimos porque nadie puede registrarse
  estando adentro. "Público" en la cadena 1 significa entonces "abierto a quien **no** sea admin",
  que es lo que expresa `isAnonymous() or hasRole('USER')`: un `permitAll()` plano también
  autorizaría al `ADMIN`, que es justo lo que la regla viene a negar.
- **`/admin/home` era el agujero**: estaba en `authenticated()`, así que un `USER` común entraba al
  home del admin (200). Ahora cae bajo el `hasRole("ADMIN")` de `/admin/**`.
- **Cruce de línea: redirect, no 403 (AC-14)**: `HomeOnAccessDeniedHandler`
  (`infrastructure/security`) devuelve al principal a `LoginRedirects.landingFor(auth)`, la misma
  regla que ya define dónde aterriza una sesión recién iniciada. Un 403 con la página de error
  genérica le decía "no tenés permiso" sin decirle por dónde seguir, y en el caso inverso le
  mostraba el mismo error por haber tipeado mal una URL. Solo se instala en las cadenas 1 y 2: la
  cadena 3 (`/`, `/places`, `/plans`, `/api/**`) contesta 403. El aviso de quien no es admin viaja como
  atributo flash hasta el feed, donde lo muestra el toast del layout. No mira la dirección pedida: así no
  cuenta cuáles existen.
- **El handler tiene que respetar CSRF**: `CsrfFilter` corre antes que los filtros de
  autorización, así que un POST sin token va directo al `AccessDeniedHandler` sin pasar por
  `ExceptionTranslationFilter` (el orden de los filtros lo decide `CsrfFilter`, no el orden del
  DSL). Si el handler redirigiera ahí, un login sin token contestaría 302 y el AC-06 mudaría de
  signo sin que nadie lo decidiera; por eso las excepciones `CsrfException` se delegan a
  `StalePageHandler`, que contesta siempre 403. Lo fijan `S-05` y `S-09`.
- **La página del 403 la dibuja el handler (AC-06)**: el pedido se corta en un filtro, antes de que
  llegue a Spring MVC, y sin eso la página la ponía Jetty, en inglés. `SecurityPages` le da a la
  vista lo que el DispatcherServlet le habría dado; lo comparte con el 404 sin sesión. La página a la
  que se vuelve sale del `Referer`, solo si es de este sitio, interna y se puede abrir. La salida es
  un link al form y no el form ya abierto: así la dirección, el token y el foco son los de siempre.
- **Lo escrito lo guarda el navegador (AC-24)**: `js/lib/kept-form.js`, con el contrato en
  `docs/guide-js.md`. El servidor no conserva nada de un envío rechazado.
- **El POST de login de `/auth` no filtra por rol**: un `ADMIN` que llegue a
  `POST /auth/validate-login` sigue autenticando y aterriza en `/admin/home` con sus permisos
  intactos, aunque la página `/auth/login` ya no le sea alcanzable. Es lo que sobrevive del AC-14
  viejo y lo comprueba `I-16`: `UsernamePasswordAuthenticationFilter` autentica y corta la cadena
  antes de que corra la autorización, así que negar el endpoint por rol exigiría un success handler
  por cadena. No se hizo a propósito: el resultado observable (un admin en su home) ya es el
  correcto, y el endpoint no expone nada que el admin no pueda ver ya.
- **Recuperación, la misma respuesta (AC-08)**: todo lo que depende de si el correo tiene cuenta
  (buscarla, guardar el link, mandar el correo) corre en `mailExecutor`, fuera de la request. Así la
  pantalla no cambia y tampoco lo que tarda. La cola tiene techo: si se llena, el correo se descarta
  y queda en el log.
- **Recuperación, el link (AC-07/20/21)**: el token son 32 bytes de `SecureRandom` y en la base solo
  está su SHA-256. La tabla `password_resets` tiene una fila por usuario, así que pedir otro link
  pisa al anterior, y usarlo es un único `DELETE` que cuenta filas: de dos usos a la vez, uno borra
  y el otro no. La fila guarda además una huella del correo y la contraseña que tenía la cuenta; si
  cambian desde el perfil o el panel de admin, la huella no coincide y el link deja de servir sin
  que esos caminos sepan que existe. Hibernate crea la tabla sola (`hbm2ddl=update`) y la FK borra en
  cascada con el usuario.
- **Recuperación, la dirección (AC-17)**: el primer `GET` pasa el token a la sesión del servidor y
  redirige a `/auth/reset-password` sin parámetros. No queda en el historial, en un form ni en el
  `Referer`. Abrirlo no lo gasta porque muchos correos siguen los links antes que la persona.
- **Recuperación, terminar en el login (AC-19)**: no inicia sesión. Escribir la contraseña recién
  elegida confirma que quedó bien guardada, y la app mantiene un solo camino para entrar después de
  cerrar todas las sesiones. `UserSessions` las busca por correo en el `SessionRegistry`, y
  `ProgrammaticSignIn` registra ahí también la que abre el registro.
- **Recuperación, quién puede (AC-07)**: cualquier cuenta activa. Un admin recupera por el mismo
  camino, porque recibe el correo en su casilla; si abre el link con su sesión de admin iniciada
  vuelve a su home (AC-10), así que primero tiene que salir. La cuenta de la plataforma
  (`PlanDiscovery.PLANIT_EMAIL`) existe solo para firmar planes y no recibe links.
- **Recuperación, mínimo 8 (AC-18)**: es el del cambio de contraseña del perfil (11-PROF). El del
  registro sigue siendo 6 (AC-02). El máximo son los 72 bytes que admite BCrypt.
- **Landing post-login (AC-04)**: `USER` → `/explore`; `ADMIN` → `/admin/home` (por rol). Es la
  misma regla que ahora decide dónde aterriza el registro (AC-01). Apuntaba a
  `/plans`, que ningún controller sirve: el login terminaba en la página de error devuelta con
  HTTP 200, así que el destino roto era invisible. `/` sí existe (`LandingController`) y es
  público. `/plans` sigue sin construirse: es el trabajo de 03-PLN, no de este spec.
- **El destino es un dato del model, no `param.redirect` (AC-15)**: `AuthController` valida el
  parámetro una sola vez y lo deja como `destination`; el form, los links entre las dos páginas y
  el navbar leen ese atributo. El navbar lo usa solo donde `currentPath` es null (login y
  registro).
- **El correo que vuelve al form (AC-03/05)**: `LoginEmail` lo deja en la sesión y la página de login
  que sigue lo lee y lo olvida. En la dirección quedaría en el historial y en los logs. Lo que se
  guarda es lo que se escribió, sin mirar si hay una cuenta.
- **El foco al abrir (AC-23)**: el navegador atiende `autofocus` con la página todavía cubierta
  mientras compilan los estilos, y lo que no se ve no toma el foco. `layouts/base.html` lo repone al
  mostrarla, una sola vez para todas las páginas.
- **Qué se considera abrir una página (AC-11)**: `ReturningLoginEntryPoint` agrega el destino solo a
  un `GET` que el navegador declara como navegación (`Sec-Fetch-Mode: navigate`). Por HTTP sin
  cifrar el navegador no manda ese header; ahí alcanza con que acepte `application/xhtml+xml`, que
  un `fetch` de la app no pide. `LoginOrNotFoundEntryPoint` decide antes si la ruta existe y si
  contesta a ese pedido.
- **La acción elegida viaja dentro del destino (AC-16)**: `/plans/{id}/public?intent=join|clone`.
  `intent` no es un parámetro de login: es parte de la ruta de vuelta, así que ningún salto tiene
  que conocerlo. Lo interpreta la vista pública del plan (13-PVP, AC-14).
- **Privado se distingue de inexistente (AC-16)**: quien no tiene sesión puede saber que un id
  corresponde a un plan privado, decisión de producto. Es lo único que se le dice.
- **Registro = entrar (AC-01)**: `POST /auth/register` no manda al login: crea la cuenta y abre
  la sesión en la misma request con `infrastructure/security/ProgrammaticSignIn`, y el destino lo
  decide `LoginRedirects.afterLogin`, la misma regla que un login normal. Detalles que no son
  opcionales: el contexto **no se persiste solo** (`SecurityContextHolderFilter` de Spring
  Security 6 sólo carga y limpia, guardar es trabajo de cada mecanismo de autenticación), así que
  hace falta el `SecurityContextRepository.saveContext(...)` explícito; y hace falta
  `request.changeSessionId()` para replicar la protección contra session fixation que el form de
  login aplica por filtro (si no, la sesión anónima que trajo el form sería la sesión
  autenticada). También se guarda `loginTime`, por paridad con `CustomAuthenticationSuccessHandler`.
- **Navbar por área, no por rol (AC-13)**: la variante admin del navbar (brand → `/admin/home`,
  link "Users") se renderiza sólo dentro de `/admin/**`. Un `ADMIN` en `/explore` o `/plans` ve el
  navbar de usuario (Explore/Plans/avatar). La condición vive en un solo atributo de model,
  `showAdminNav` (`CurrentUserControllerAdvice`, rol **y** path), porque la plantilla no puede
  expresar bien ese OR combinando `sec:authorize` con `th:if`: los items de menú usan
  `th:if`/`th:unless` sobre ese atributo y los formularios de logout siguen con `sec:authorize`
  por rol — `/auth/logout` está cerrado para `ADMIN` (cadena 1), así que el logout de un admin
  apunta a `/admin/logout` aunque los links de al lado sean los del usuario.
- **Registro (AC-01/02/03)**: solo email + password, con un DTO propio,
  `presentation/shared/RegisterRequest` (`@NotBlank` + `@Email` en email, un mínimo de 8 en
  password). **No** se reusa `NewUserRequest`: ese pide `firstName`/`lastName` y su `@NotBlank`
  está ejercitado por un test del flujo admin, así que reutilizarlo cambiaría el contrato de la
  vista admin. El service es `LoginService.register(email, password)`, que crea rol `USER` activo.
- **Email mal formado (AC-02)**: el input de `register.html` es `type="email"`, así que el
  navegador no envía el request: la rama `@Email` del DTO es inalcanzable desde la UI y solo la
  ejercitan `U-05` e `I-03`. `E-06` verifica el rechazo del navegador, que es lo que el usuario
  ve. El password, en cambio, no tiene `minlength`, así que sí llega al server y `E-05` lo cubre
  de punta a punta.
- **S-04 sin implementar**: el spec pide `GET /places` con sesión `USER` → 200, pero `/places` no
  lo sirve ningún controller. Con el 404 real (`GlobalExceptionHandler`)
  una URL sin mapear responde 404, así que el 200 que pedía S-04 ya no es obtenible. Corregirlo
  es parte del trabajo de `/plans`.
- **404 real**: `GlobalExceptionHandler` devuelve 404 para `NoHandlerFoundException` y
  `NoResourceFoundException`, y 500 para el catch-all. Antes respondía 200 en ambos casos
  renderizando `pages/error`, lo que volvía indistinguible una URL inexistente de una válida.
  Efecto directo sobre este spec: las aserciones que sólo miran la URL ya no pueden pasar por
  alto una página de error, porque el status y el body-travel son lo que las distingue.

## Referencia de Implementacion

> Los pasos a continuación son guía de implementación, no reemplazan los acceptance criteria de arriba.

### 1. Arquitectura de seguridad: 3 filter chains

Un solo `formLogin` no soporta dos login pages. Se separa en tres `SecurityFilterChain`
ordenadas (todo en `config/SecurityConfig.java`):

| Chain | `securityMatcher` | loginPage / processingUrl | logout | Ruta éxito |
|-------|-------------------|---------------------------|--------|------------|
| 1 (`@Order(1)`) | `/auth/**` | `/auth/login` / `/auth/validate-login` | `/auth/logout` → `/auth/login?logout=true` | según rol |
| 2 (`@Order(2)`) | `/admin/**` | `/admin/login` / `/admin/validate-login` | `/admin/logout` → `/admin/login?logout=true` | `/admin/home` |
| 3 (default) | resto | `/auth/login` / `/auth/validate-login` | `/auth/logout` → `/auth/login?logout=true` | según rol |

- Las 3 comparten el mismo `UserDetailsService`, `PasswordEncoder` y `SessionRegistry`
  (sin límite de sesiones por cuenta; todas registradas, 01-LOG AC-13).
- Chain 3: `/` y `/share/**` permitAll (no cambia), `/places/**`, `/plans/**`, resto
  `authenticated()`.
- Un `AuthenticationSuccessHandler` común: si `authorities` incluye `ROLE_ADMIN` →
  `/admin/home`, si no → `/` (AC-04).
- Chain 2 queda con la config actual de LOG (solo cambia el `securityMatcher`).
- `usernameParameter` de las cadenas 1 y 3 es `"username"`, no `"email"`: el input de
  `pages/auth/user/login.html` declara `name="username"` (con `id="email"`), mientras que las
  cadenas admin usan `name="email"`. La UI y los tests usan el selector `#email`; el nombre del
  parámetro que viaja al servidor es otro.

Ref de la estructura:

```java
@Configuration
@EnableWebSecurity
public class SecurityConfig {

  @Bean
  @Order(1)
  public SecurityFilterChain authFilterChain(HttpSecurity http, SessionRegistry registry) throws Exception {
    http.securityMatcher("/auth/**")
        .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
        .formLogin(form -> form
            .loginPage("/auth/login")
            .loginProcessingUrl("/auth/validate-login")
            .usernameParameter("username")
            .passwordParameter("password")
            .successHandler(roleAwareSuccessHandler())
            .failureUrl("/auth/login?error=true")
            .permitAll())
        .logout(logout -> logout
            .logoutUrl("/auth/logout")
            .logoutSuccessUrl("/auth/login?logout=true")
            .invalidateHttpSession(true)
            .deleteCookies("JSESSIONID"))
        .sessionManagement(s -> s.maximumSessions(-1).sessionRegistry(registry));
    return http.build();
  }

  // chain 2 = /admin/** (config actual de LOG)
  // chain 3 = default (formLogin /auth/login)
}
```

### 2. AuthController (`presentation/auth/AuthController.java`)

- `GET /auth/login` — vista `pages/auth/user/login`, atributo `error` si `?error=true` (patrón de LOG).
- `GET /auth/register` — vista `pages/auth/user/register` con form.
- Las dos reciben `?redirect=` y dejan en el model `destination` y, si es un plan compartido,
  `planIsPrivate`, `planName` y `planIntent` para `components/plan-notice.html` (AC-15, AC-16).
- `POST /auth/register` — valida `RegisterRequest` (`@NotBlank` + `@Email` en email,
  un mínimo de 8 en password) → `LoginService.register(email, password)` (crea rol `USER`
  activo) → `ProgrammaticSignIn.signIn(...)` y redirige al landing que fija `LoginRedirects`
  (`/explore` para `USER`). El registro entra con la sesión abierta, no manda al login. Email
  duplicado / fallo → vuelve a `register` con error; el correo repetido queda para el login (AC-03).

`PasswordRecoveryController` (`presentation/auth/`):

- `GET /auth/forgot-password` — vista `pages/auth/user/forgot-password`.
- `POST /auth/recover` — valida `RecoverPasswordRequest` (`@Email`); mal formado → vuelve al form.
  Bien formado → `RecoverPasswordService.requestLink(email)` y vista `recovery-sent`, siempre.
- `GET /auth/reset-password?token=` — guarda el token en la sesión y redirige a la misma ruta sin él.
- `GET /auth/reset-password` — vista `reset-password`, o `reset-link-expired` con 410.
- `POST /auth/reset-password` — valida `ResetPasswordRequest` →
  `RecoverPasswordService.resetPassword(token, password)` → `/auth/login?reset=true`.

### 3. Recuperación (`infrastructure/user/`)

- `RecoverPasswordService` — coordina: manda los correos por `mailExecutor` y cierra las sesiones.
- `PasswordResetTokens` — la parte transaccional: emitir, reconocer y gastar un link.
- `PasswordResetRepository` y `PasswordResetNotifier` son interfaces de `domain/user/`; las
  implementaciones están en `infrastructure/user/` y `infrastructure/email/`.

`UserService.rotatePassword(id)` no participa: es la acción del panel de admin.

### 4. Templates

| Archivo | Contenido |
|---------|-----------|
| `WEB-INF/templates/pages/auth/user/login.html` | Form POST `/auth/validate-login` (email/password + CSRF), link "¿Olvidaste tu contraseña?" → `/auth/forgot-password`, aviso de contraseña cambiada (`?reset=true`), link "Register" → `/auth/register`. Patrón de `login.html` admin |
| `WEB-INF/templates/pages/auth/user/register.html` | Form POST `/auth/register` (email/password + CSRF + validación), link a login |
| `WEB-INF/templates/pages/auth/user/forgot-password.html` | Form POST `/auth/recover` (email + CSRF) |
| `WEB-INF/templates/pages/auth/user/recovery-sent.html` | La respuesta única de AC-08 y qué hacer si el correo no llega |
| `WEB-INF/templates/pages/auth/user/reset-password.html` | Form POST `/auth/reset-password` (contraseña nueva y confirmación + CSRF) |
| `WEB-INF/templates/pages/auth/user/reset-link-expired.html` | El link que ya no sirve, con el botón para pedir otro (AC-20) |
| `components/navbar.html` | Sin sesión → "Login" → `/auth/login`, "Register" → `/auth/register`. Con sesión → logout según rol (`/auth/logout` para USER, `/admin/logout` para ADMIN) |

De los templates del flujo admin, `pages/auth/login.html` suma el campo oculto `redirect` (AC-12);
`new-user.html` no se toca.

## Archivos a crear/modificar

| Archivo | Accion |
|---------|--------|
| `config/SecurityConfig.java` | Actualizar (3 filter chains + success handler por rol) |
| `presentation/auth/AuthController.java` | Crear |
| `presentation/auth/PasswordRecoveryController.java` | Crear |
| `presentation/shared/RegisterRequest.java`, `RecoverPasswordRequest.java`, `ResetPasswordRequest.java` | Crear (DTOs del flujo público) |
| `domain/user/PasswordReset.java`, `PasswordResetRepository.java`, `PasswordResetNotifier.java` | Crear |
| `infrastructure/user/RecoverPasswordService.java`, `PasswordResetTokens.java`, `PasswordResetRepositoryImpl.java`, `JpaPasswordResetRepository.java` | Crear |
| `infrastructure/email/SmtpPasswordResetNotifier.java`, `LoggingPasswordResetNotifier.java`, `EmailConfiguration.java` | Crear/Actualizar |
| `infrastructure/security/UserSessions.java`, `ProgrammaticSignIn.java` | Crear/Actualizar |
| `templates/pages/auth/user/*.html` (login, register, forgot-password, recovery-sent, reset-password, reset-link-expired) | Crear |
| `templates/components/navbar.html` | Actualizar (links `/auth/*`, logout por rol) |
| `presentation/auth/AuthControllerTest.java`, `integration/AuthControllerTest.java`, `integration/SecurityConfigTest.java` | Crear/Actualizar |
| `docs/specs/01-LOG.md` | Actualizar nota: AC-07 parcialmente reemplazado (AC-11 de este spec) |