# [LOG] Login & Seguridad

> Trello: https://trello.com/c/AuMX9RgJ/1-log-login-seguridad
> **Note:** This is an SDD proposal. Implementation may change based on team decisions.

## Objetivo

El sistema gestiona autenticación y registro de usuarios con Spring Security. Los usuarios pueden registrarse, iniciar sesión, cerrar sesión. La sesión se invalida al hacer logout. Las rutas protegidas redirigen a login si no hay sesión.

## Pre-requisitos

- Project running with `mvn jetty:run` or `mvn verify` (auto-starts Jetty)
- PostgreSQL (prod) or HSQLDB (tests)
- [LOG] is the base (no other card depends on it)

## Criterios de Aceptacion

| # | Criterio |
|---|----------|
| AC-01 | Un usuario nuevo puede registrarse con email + password |
| AC-02 | El email debe ser válido y la password mínimo 8 caracteres |
| AC-03 | Un email ya registrado no puede volver a registrarse |
| AC-04 | Un usuario registrado puede iniciar sesión con email + password correctos |
| AC-05 | Login con credenciales inválidas muestra "Correo o contraseña inválidos.", igual con un correo sin cuenta. Solo quien pone la contraseña correcta de una cuenta desactivada lee "Tu cuenta está desactivada: mientras siga así no podés ingresar."; ese aviso se muestra una vez y no viaja en la URL |
| AC-06 | Al hacer logout, la sesión se invalida y redirige a /admin/login |
| AC-07 | Rutas protegidas: `/plans` redirige a `/auth/login` sin sesión; `/admin/home` y `/admin/users` siguen redirigiendo a `/admin/login`. Después de entrar se vuelve a la página que se abrió (08-AUT, AC-11 y AC-12) |
| AC-08 | Rutas públicas (/, /admin/login, /share/**) no requieren sesión |
| AC-09 | El header muestra el email del usuario logueado |
| AC-10 | El header muestra link de login cuando no hay sesión |
| AC-11 | POST sin token CSRF devuelve 403 Forbidden |
| AC-12 | Endpoints /api/** no requieren CSRF |
| AC-13 | Una cuenta puede tener la sesión abierta en varios dispositivos a la vez, sin límite: entrar en uno no cierra los demás. Todas quedan registradas, así se pueden cerrar desde afuera (AC-19). En el navegador que la perdió, lo público se sigue abriendo como invitado (13-PVP, AC-21) y lo protegido va al login, que explica una vez que la sesión se cerró y después vuelve a esa página, también si lo que se hizo fue enviar un form. Si esa dirección solo recibe forms (la de un form que volvió con errores), el login no la guarda para volver |
| AC-14 | En `/admin/users`, rotar una contraseña y eliminar una cuenta piden confirmación: dice a quién (nombre y correo) y qué cambia, y "Cancelar" tiene el foco |
| AC-15 | `/admin/users` busca por "nombre apellido" o correo sin distinguir acentos ni mayúsculas, filtra por rol y estado, dice cuántos hay y muestra 25 por página. Editar, activar, desactivar, rotar la contraseña y eliminar vuelven a la misma página de resultados |
| AC-16 | Crear, editar, activar, desactivar y eliminar un usuario lo confirman con un aviso. La contraseña generada, al crear o al rotar, dice de quién es ("Contraseña nueva de {correo}") y se muestra una sola vez; nunca viaja en la URL. Un usuario que no existe vuelve al listado con "No encontramos ese usuario." |
| AC-17 | El form de usuario marca cada campo rechazado con su motivo, pone el foco en el primero y conserva lo demás |
| AC-18 | Desactivar una cuenta cierra en el momento sus sesiones abiertas y no la deja volver a entrar. Sus planes públicos salen de los listados (25-PABM, AC-12), pero el link los sigue mostrando, quienes participan los conservan, y sumarse o clonarlos funciona como antes; el nombre de quien los creó queda sin link a un perfil que no abre (11-PROF, AC-26). La confirmación dice las dos cosas y cuántos planes públicos tiene la cuenta, con el foco en "Cancelar", y el aviso posterior lo repite. Reactivarla los devuelve a los listados |
| AC-19 | Cambiar la propia contraseña cierra las demás sesiones de la cuenta y deja la que se está usando (11-PROF, AC-08). Si un admin le genera una contraseña nueva a una cuenta, la elimina, o le cambia el correo o el rol, se cierran todas; editar solo el nombre no cierra ninguna. Si la cuenta es la del propio admin, sigue adentro donde hizo el cambio y se cierran las demás. Recuperar la contraseña las cierra todas (08-AUT, AC-19) |

## Escenarios de Test

### Tests Unitarios (`presentation/login/LoginControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| U-01 | `showLogin()` devuelve vista `pages/auth/login` | n/a |
| U-02 | `showLogin()` con error agrega atributo `error` al model | AC-05 |
| U-03 | `showNewUser()` devuelve vista `pages/auth/new-user` con `NewUserRequest` vacío | n/a |
| U-04 | `register()` con datos válidos → redirige a `/admin/login` | AC-01 |
| U-05 | `register()` con email duplicado → vista `new-user` con error | AC-03 |
| U-06 | `register()` con email inválido → binding result tiene error en `email` | AC-02 |
| U-07 | `register()` con password < 6 chars → binding result tiene error en `password` | AC-02 |
| U-08 | `showHome()` devuelve vista `pages/home` | n/a |
| U-09 | `adminIndex()` redirige a `/admin/login` | AC-07 |

### Tests de Integracion (`integration/LoginControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-01 | `GET /` → returns landing page | AC-07 |
| I-02 | `GET /admin/login` → 200, vista login | n/a |
| I-03 | `GET /admin/new-user` → 200, vista registro | n/a |
| I-04 | `POST /admin/register` con datos válidos → redirige a `/admin/login` | AC-01 |
| I-05 | `POST /admin/register` con email duplicado → 200, vista registro con error | AC-03 |
| I-06 | `POST /admin/register` con email inválido → 200, vista registro con error de validación | AC-02 |
| I-07 | `POST /admin/register` con password corta → 200, vista registro con error de validación | AC-02 |
| I-08 | `POST /admin/validate-login` con credenciales válidas → redirige a `/admin/home` | AC-04 |
| I-09 | `POST /admin/validate-login` con credenciales inválidas → redirige a `/admin/login?error=true` | AC-05 |
| I-10 | `GET /admin/home` sin sesión → redirige a `/admin/login` | AC-07 |
| I-11 | `GET /admin/home` con sesión → 200, vista home | AC-09 |
| I-12 | `POST /admin/logout` → redirige a `/admin/login?logout=true`, sesión invalidada | AC-06 |
| I-13 | `POST /api/something` sin CSRF → no devuelve 403 (CSRF exempt) | AC-12 |
| I-14 | `POST /admin/validate-login` sin CSRF → 403 Forbidden | AC-11 |
| I-15 | `POST /admin/validate-login` con email inexistente → redirige a `/admin/login?error=true` | AC-05 |
| I-16 | `GET /admin/login` sin sesión → 200 con link de login en la navbar | AC-10 |
| I-17 | `shouldTrackEverySessionOfAUser`: login 2 veces con el mismo usuario → las dos sesiones quedan activas y registradas | AC-13 |
| I-25 | `aSessionClosedElsewhereExplainsItAtLoginAndKeepsThePage` (`ReturnAfterLoginTest`) | AC-13 |
| I-26 | `aClosedSessionStillOpensWhatIsPublic` (`ReturnAfterLoginTest`) | AC-13 |
| I-27 | `aFormSentFromAClosedSessionGoesToItsLogin`: también en `/admin` (`ReturnAfterLoginTest`) | AC-13 |
| I-33 | `aFormSentFromAClosedSessionComesBackToItsPage`: a la página del form, no a la dirección del `POST` (`ReturnAfterLoginTest`) | AC-13 |
| I-34 | `aScriptDoesNotUseUpTheExplanation`: el pedido de un script no gasta el aviso del login (`ReturnAfterLoginTest`) | AC-13 |
| I-43 | `aFormSentFromAnAddressThatOnlyTakesFormsDoesNotComeBackToIt`, `aClosedSessionDoesNotRepeatAnAddressThatOnlyTakesForms`, `aClosedSessionStillRepeatsWhatNoControllerServes` (`ReturnAfterLoginTest`) | AC-13 |

### Sesiones de una cuenta (`integration/AccountSessionsTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-35 | `aNewLoginLeavesTheOtherDevicesSignedIn`, `theAdminLoginAllowsSeveralDevicesToo` | AC-13 |
| I-36 | `changingYourPasswordClosesTheOtherDevicesOnly`, `aRejectedChangeClosesNothing` | AC-19 |
| I-37 | `theDeviceThatChangedItCanBeClosedLater`: un cambio posterior desde otro dispositivo también cierra la que hizo el primero | AC-13, AC-19 |
| I-38 | `theSessionOpenedBySigningUpIsClosedLikeAnyOther` | AC-13, AC-19 |
| I-39 | `aPasswordSetByAnAdminClosesEveryDevice`, `aDeletedAccountIsClosedEverywhere` | AC-19 |
| I-40 | `aNewEmailOrRoleClosesEveryDevice`, `editingOnlyTheNameClosesNothing` | AC-19 |
| I-41 | `anAdminWhoChangesTheirOwnPasswordStaysSignedIn`, `anAdminWhoChangesTheirOwnEmailStaysSignedInWithTheNewOne` | AC-19 |
| I-42 | `closingAnAccountWithoutOpenSessionsJustWorks` | AC-19 |

### Listado y form de usuarios (`integration/AdminListsIntegrationTest.java`, `integration/UserControllerTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-18 | `usersAreFoundByFullNameOrEmailWithoutAccents`: "jose nandubay" encuentra a José Ñandúbay, y un comodín es un carácter más | AC-15 |
| I-19 | `deactivatedAndNamelessUsersStayInTheList` | AC-15 |
| I-20 | `aPagePastTheEndIsTheLastOne` | AC-15 |
| I-21 | `theUsersListShowsWhatIsAppliedAndOffersToClearIt` | AC-15 |
| I-22 | `aUserActionReturnsToTheSameResults` | AC-15 |
| I-23 | `shouldSendSuccessToastsAndEmailFlashOnUserMutations` | AC-16 |
| I-24 | `shouldShowPerFieldErrorsWhenSubmittingEmptyUserForm` | AC-17 |

### Cuentas desactivadas (`integration/DeactivatedAccountTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| I-28 | `itsOpenSessionsStopWorkingAtOnce`: tampoco un form ya abierto, y las demás sesiones siguen | AC-18 |
| I-29 | `itsPublicPlansLeaveEveryListAndComeBack`: `/for-you` (también buscando y en "Siguiendo"), `/explore`, la ficha de un lugar y el sitemap | AC-18 |
| I-30 | `theLinkKeepsWorkingWithoutALinkToTheProfile` | AC-18 |
| I-31 | `itCanStillBeJoinedClonedAndKeptAsSaved` | AC-18 |
| I-32 | `theAdminReadsWhatHappensBeforeAndAfter` | AC-18 |

Los textos según cuántos planes públicos tiene la cuenta: `presentation/user/UserDeactivationTextsTest`.

### Tests de Seguridad (`integration/SecurityConfigTest.java`)

| # | Test | AC que cubre |
|---|------|-------------|
| S-01 | `GET /plans/calendar` sin sesión → redirige a `/auth/login` y recuerda a dónde volver | AC-07 |
| S-02 | `GET /plans` sin sesión → redirige a `/auth/login` | AC-07 |
| S-03 | `GET /share/abc123` sin sesión → 404 (permitido pero no mapeado; 403 significaría que la cadena de seguridad lo rechazó) | AC-08 |
| S-04 | `GET /` sin sesión → 200 (landing page, público) | AC-08 |

### E2E (mínimos, solo happy path completo)

| # | Test | Flujo | AC que cubre |
|---|------|-------|-------------|
| E-01 | — | *borrado*: `shouldShowPlanItInTheNavbar` repetía el brand del navbar que ya verifica `BrandingViewE2E` | n/a |
| E-02 | `shouldShowErrorWhenSigningInWithAnUnknownUser` | Login con usuario desconocido → mensaje de error | AC-05 |
| E-03 | — | *borrado*: `shouldNavigateToHomeWhenUserExists` era subconjunto de E-05 (mismas 3 aserciones y nada más). Sus AC quedaron en E-05. | AC-04, AC-09 → E-05 |
| E-04 | `shouldRegisterAUserAndSignInSuccessfully` | Admin crea usuario → se loguea con la password generada → home | AC-01, AC-04 |
| E-05 | `shouldLogoutAndReturnToLoginPage` | Login → Home → Logout → vuelve a `/admin/login` con el aviso de sesión cerrada | AC-04, AC-06, AC-09 |
| E-06 | `UserViewABME2E.shouldRotateAPasswordOnlyAfterConfirmingWhoseItIs` | Enter o Escape en la pregunta cancelan y la contraseña sigue sirviendo; al aceptar se muestra la nueva, con el correo de su dueño | AC-14, AC-16 |
| E-07 | `UserViewABME2E.shouldKeepTheSearchWhileEditingAndDeactivating` | Busca y filtra, edita y desactiva, confirmando: cada acción vuelve a la búsqueda con su aviso; "Limpiar" muestra a todos | AC-15, AC-16, AC-18 |
| E-08 | `UserViewABME2E.shouldPointAtTheRejectedFieldAndKeepTheRest` | Un correo ya registrado vuelve marcado y con el foco, sin perder el resto | AC-17 |
| E-09 | `UserViewABME2E.shouldSayWhenTheUserDoesNotExist` | Editar un usuario inexistente → listado con el mensaje | AC-16 |

## Notas de implementación (desviaciones acordadas vs este spec)

- **Registro admin-only**: AC-01/02/03 se implementaron solo en el flujo admin — `/admin/login`,
  `/admin/new-user` y `/admin/register` requieren rol `ADMIN` (SecurityConfig). El auto-registro
  público del spec quedó descartado por decisión de equipo (commit `e80d1c3`); el login final para
  usuarios será otra card. Por eso `adminIndex()` (U-09) redirige a `/admin/login`. **AUT
  (08-AUT.md) revierte esa decisión**: el auto-registro público volvió en `/auth/register`
  (solo email + password) y el login de usuarios quedó en `/auth/login`.
- **AC-07 reemplazado parcialmente por [AUT]** (08-AUT.md): `/places` y `/plans` sin sesión pasan
  a redirigir a `/auth/login` (AC-11 de 08-AUT). `/admin/**` sigue redirigiendo a `/admin/login`.
- **`email` como username**: los forms de login usan el campo visible `#email` en las 3 cadenas,
  pero el parámetro que viaja es distinto. Las cadenas admin (2 y 3) usan
  `usernameParameter("email")`; la cadena de usuarios (1, `/auth/validate-login`) usa
  `usernameParameter("username")`, que es lo que el `input` de `pages/auth/user/login.html`
  declara. La UI (Vue) y los tests/E2E usan `#email`.
- **AC-13 (cambio de decisión)**: antes había una sola sesión por cuenta y la última cerraba la
  anterior; entrar desde el celular sacaba a la persona de la computadora. `SecurityConfig` declara
  `maximumSessions(-1)`: sin límite, pero declarado, porque es lo que anota cada sesión en el
  `SessionRegistry`. El `HttpSessionEventPublisher` (registrado en `MyServletInitializer`) saca del
  registro las que terminan. Qué ve una sesión cerrada desde afuera lo decide
  `ClosedSessionStrategy`; el aviso viaja por la sesión nueva (`ClosedSession`), no por la URL. Si
  una dirección se puede abrir lo dice `ReturningLoginEntryPoint`, también para `StalePageHandler`.
- **AC-19**: `UserSessions` busca las sesiones por correo. El principal incluye el hash de la
  contraseña, así que después de cambiarla la sesión que quedó abierta sigue registrada con el
  anterior; buscando por igualdad no se la encontraría.
- **AC-05**: `SecurityConfig` hace revisar primero la contraseña y después si la cuenta está activa,
  al revés que Spring. El aviso va por la sesión (`DeactivatedAccount`).
- **Dos cadenas, dos superficies**: `/admin/**` es el ABM de usuarios y `/auth/**` es el
  self-service. Ambas existen y ambas llevan cobertura completa de lo que les corresponde, pero
  no los mismos escenarios: un usuario self-service no puede editar ni borrar cuentas, así que
  `shouldEditExistingUser` y `shouldDeactivateAndThenDeleteUser` no tienen contraparte en `/auth`.
  Editar, desactivar, borrar, listar y recuperar clave son de `/admin`; registrarse, recuperar
  clave propia y el logout de usuario son de `/auth`. Además son **disjuntas por rol** desde AUT:
  `/admin/**` es de `ADMIN` y `/auth/**` es de `USER`, y cruzar la línea con sesión abierta devuelve
  al principal a su home (`/admin/home` para el admin, `/` para el user; quien abre una página del
  panel sin ser admin va al feed, con un aviso). Antes `/admin/home`
  estaba en `authenticated()` y dejaba entrar a cualquier `USER`; y `/admin/users` contestaba 403
  con la página de error genérica. Ver 08-AUT.md (AC-10/12/14) y `HomeOnAccessDeniedHandler`.
- **Logout simétrico**: las dos cadenas pasan `?logout=true` al login
  (`SecurityConfig` líneas 51 y 95) y las dos vistas lo renderizan. Antes solo `/auth` lo hacía:
  el logout de admin era mudo y su E-05 solo podía assertar el path, que no distingue un logout
  de cualquier otro motivo de volver al login. El aviso de admin lo lee Vue de
  `location.search` y el de `/auth` lo lee Thymeleaf de `${param.logout}`, porque cada vista ya
  tenía un motor distinto; lo que se igualó es el comportamiento observable, no la implementación.
- **404 real**: `GlobalExceptionHandler` responde 404 ante `NoHandlerFoundException` y
  `NoResourceFoundException`, y 500 ante el catch-all. Antes respondía 200 en los tres casos
  renderizando `pages/error`, así que una URL inexistente era indistinguible de una válida.
  Esto reescribe S-03: `/share/abc123` es público pero ningún controller lo mapea, así que la
  respuesta correcta es 404, no 200. El test afirma además el atributo `error` del model para
  dejar claro que el 404 lo produce el handler y no la página de error del contenedor. Sin
  sesión también: una URL sin mapear fuera de `/admin/**` responde ese 404 en vez del login
  (`LoginOrNotFoundEntryPoint`, ver `docs/error-handling.md`).
- **El navbar ya no promete `/plans`**: el item "Planes" se quitó porque la ruta no tiene
  controller, así que con el 404 real pasó a ser un link visible a una página inexistente.
  Apuntarlo a `/` no lo arreglaba: el rótulo diría "Planes" y llevaría a la landing. 03-PLN
  repone el item junto con la página. `/places` nunca llegó a tener link.
- Tests extra con respecto a este spec: U-09, I-12, I-13, I-15, I-16, I-17 y E-05.
- Tests de [AUT] (08-AUT.md), que no viven en este spec: escenarios U-01..U-10 e I-01..I-13 en
  `presentation/auth/AuthControllerTest` e `integration/AuthControllerTest`, la recuperacion de
  clave en `integration/PasswordRecoveryTest` e `infrastructure/user/RecoverPasswordServiceTest`, y
  E-01..E-08 en `e2e/UserAuthViewE2E`.

## Referencia de Implementacion

> Los pasos a continuación son guía de implementación, no reemplazan los acceptance criteria de arriba.

### 1. Add Spring Security dependencies

File: `pom.xml`

```xml
<dependency>
    <groupId>org.springframework.security</groupId>
    <artifactId>spring-security-web</artifactId>
    <version>6.5.11</version>
</dependency>
<dependency>
    <groupId>org.springframework.security</groupId>
    <artifactId>spring-security-config</artifactId>
    <version>6.5.11</version>
</dependency>
<dependency>
    <groupId>org.thymeleaf.extras</groupId>
    <artifactId>thymeleaf-extras-springsecurity6</artifactId>
    <version>3.1.5.RELEASE</version>
</dependency>
```

`spring-security-crypto` already exists in pom.xml, do NOT add it again.

### 2. Create SecurityConfig

File: `src/main/java/com/valhalla/config/SecurityConfig.java`

```java
package com.valhalla.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf
                .ignoringRequestMatchers("/api/**")
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/share/**").permitAll()
                .requestMatchers("/api/**").permitAll()
                .requestMatchers("/css/**", "/js/**", "/images/**").permitAll()
                .requestMatchers("/admin/home").authenticated()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/admin/login")
                .loginProcessingUrl("/admin/validate-login")
                .defaultSuccessUrl("/admin/home")
                .failureUrl("/admin/login?error=true")
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/admin/logout")
                .logoutSuccessUrl("/admin/login?logout=true")
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID")
            )
            .sessionManagement(session -> session
                .maximumSessions(-1)
            );
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```

### 3. Update BaseWebConfig (remove SessionInterceptor)

File: `src/main/java/com/valhalla/config/BaseWebConfig.java`

**a)** Remove the import:
```java
// DELETE this line:
import com.valhalla.presentation.shared.SessionInterceptor;
```

**b)** Remove the interceptor registration from `addInterceptors()`:
```java
@Override
public void addInterceptors(InterceptorRegistry registry) {
    // DELETE these lines:
    // registry
    //   .addInterceptor(new SessionInterceptor())
    //   .addPathPatterns("/admin/home", "/admin/users", "/admin/users/**");

    // KEEP the DevReloadInterceptor block (if present)
    if (isLiveReload()) {
        registry
            .addInterceptor(new DevReloadInterceptor(devReloadController()))
            .addPathPatterns("/**");
    }
}
```

### 4. Update BaseWebConfig (add Thymeleaf Security dialect)

File: `src/main/java/com/valhalla/config/BaseWebConfig.java`

```java
import org.thymeleaf.extras.springsecurity6.dialect.SpringSecurityDialect;

// In templateEngine() method, add this line:
@Bean
public SpringTemplateEngine templateEngine() {
    SpringTemplateEngine templateEngine = new SpringTemplateEngine();
    templateEngine.setTemplateResolver(templateResolver());
    templateEngine.setEnableSpringELCompiler(true);
    templateEngine.addDialect("sec", new SpringSecurityDialect());  // ADD THIS
    return templateEngine;
}
```

### 5. Create UserDetailsService

File: `src/main/java/com/valhalla/infrastructure/security/CustomUserDetailsService.java`

```java
package com.valhalla.infrastructure.security;

import com.valhalla.domain.user.User;
import com.valhalla.domain.user.UserRepository;
import java.util.Collections;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Autowired
    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));

        return new org.springframework.security.core.userdetails.User(
            user.getEmail(),
            user.getPassword(),
            Boolean.TRUE.equals(user.getActive()),
            true, true, true,
            Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + user.getRole()))
        );
    }
}
```

### 6. LoginService compatibility note

The existing `LoginService` interface and `LoginServiceImpl` are **already compatible** with Spring Security. Do NOT rewrite LoginServiceImpl. Just add `CustomUserDetailsService` (step 5) which Spring Security uses internally.

### 7. Add validation to NewUserRequest

File: `src/main/java/com/valhalla/presentation/shared/NewUserRequest.java`

```java
package com.valhalla.presentation.shared;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class NewUserRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, message = "Password must be at least 8 characters")
    private String password;

    // Getters and setters
}
```

### 8. Update LoginController

File: `src/main/java/com/valhalla/presentation/login/LoginController.java`

```java
package com.valhalla.presentation.login;

import com.valhalla.domain.login.LoginService;
import com.valhalla.presentation.shared.NewUserRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

@Controller
public class LoginController {

    private static final String VIEW_LOGIN = "pages/auth/login";
    private static final String VIEW_NEW_USER = "pages/auth/new-user";
    private static final String REDIRECT_LOGIN = "redirect:/admin/login";
    private static final String ATTR_NEW_USER_DATA = "newUserData";

    private final LoginService loginService;

    @Autowired
    public LoginController(LoginService loginService) {
        this.loginService = loginService;
    }

    @GetMapping("/admin/login")
    public ModelAndView showLogin(@RequestParam(required = false) String error) {
        Map<String, Object> model = new ModelMap();
        if (error != null) {
            model.put("error", "Invalid email or password");
        }
        return new ModelAndView(VIEW_LOGIN, model);
    }

    @GetMapping("/admin/new-user")
    public ModelAndView showNewUser() {
        Map<String, Object> model = new ModelMap();
        model.put(ATTR_NEW_USER_DATA, new NewUserRequest());
        return new ModelAndView(VIEW_NEW_USER, model);
    }

    @PostMapping("/admin/register")
    public ModelAndView register(
        @Valid @ModelAttribute(ATTR_NEW_USER_DATA) NewUserRequest newUserData,
        BindingResult bindingResult
    ) {
        if (bindingResult.hasErrors()) {
            return renderNewUserWithError(newUserData);
        }
        try {
            loginService.register(newUserData.getEmail(), newUserData.getPassword());
            return new ModelAndView(REDIRECT_LOGIN);
        } catch (Exception e) {
            return renderNewUserWithError(newUserData, "Email is already registered");
        }
    }

    @GetMapping("/admin/home")
    public ModelAndView showHome() {
        return new ModelAndView("pages/home");
    }

    @GetMapping("/admin")
    public ModelAndView adminIndex() {
        return new ModelAndView(REDIRECT_LOGIN);
    }

    private ModelAndView renderNewUserWithError(NewUserRequest newUserData) {
        return renderNewUserWithError(newUserData, "Invalid registration data");
    }

    private ModelAndView renderNewUserWithError(NewUserRequest newUserData, String message) {
        Map<String, Object> model = new ModelMap();
        model.put(ATTR_NEW_USER_DATA, newUserData);
        model.put("error", message);
        return new ModelAndView(VIEW_NEW_USER, model);
    }
}
```

### 9. Update templates

#### 9.1 Header fragment

File: `src/main/webapp/WEB-INF/templates/fragments/header.html`

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org"
      xmlns:sec="http://www.thymeleaf.org/extras/spring-security">
<body>
    <div th:fragment="header" class="bg-gray-800 text-white p-4">
        <nav class="container mx-auto flex justify-between items-center">
            <a th:href="@{/admin/home}" class="text-xl font-bold">PlanIt</a>
            <div sec:authorize="isAuthenticated()" class="flex items-center gap-4">
                <span sec:authentication="name">user</span>
                <form th:action="@{/admin/logout}" method="post" class="inline">
                    <input type="hidden" th:name="${_csrf.parameterName}" th:value="${_csrf.token}">
                    <button type="submit" class="bg-red-500 hover:bg-red-600 px-3 py-1 rounded">
                        Logout
                    </button>
                </form>
            </div>
            <div sec:authorize="!isAuthenticated()">
                <a th:href="@{/admin/login}" class="bg-blue-500 hover:bg-blue-600 px-3 py-1 rounded">
                    Login
                </a>
            </div>
        </nav>
    </div>
</body>
</html>
```

#### 9.2 Login template

File: `src/main/webapp/WEB-INF/templates/pages/auth/login.html`

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <title>Login</title>
    <script src="https://cdn.tailwindcss.com"></script>
</head>
<body class="bg-gray-100 min-h-screen flex items-center justify-center">
    <div class="bg-white p-8 rounded-lg shadow-md w-full max-w-md">
        <h1 class="text-2xl font-bold mb-6 text-center">Login</h1>

        <div th:if="${error}" class="bg-red-100 border border-red-400 text-red-700 px-4 py-3 rounded mb-4"
             th:text="${error}"></div>

        <form th:action="@{/admin/validate-login}" method="post">
            <input type="hidden" th:name="${_csrf.parameterName}" th:value="${_csrf.token}">
            <div class="mb-4">
                <label for="username" class="block text-gray-700 font-medium mb-2">Email</label>
                <input type="email" id="username" name="username"
                       class="w-full px-3 py-2 border border-gray-300 rounded focus:outline-none focus:border-blue-500"
                       required>
            </div>
            <div class="mb-6">
                <label for="password" class="block text-gray-700 font-medium mb-2">Password</label>
                <input type="password" id="password" name="password"
                       class="w-full px-3 py-2 border border-gray-300 rounded focus:outline-none focus:border-blue-500"
                       required>
            </div>
            <button type="submit"
                    class="w-full bg-blue-500 hover:bg-blue-600 text-white font-medium py-2 px-4 rounded">
                Login
            </button>
        </form>

        <p class="mt-4 text-center text-gray-600">
            Don't have an account? <a th:href="@{/admin/new-user}" class="text-blue-500 hover:underline">Register</a>
        </p>
    </div>
</body>
</html>
```

#### 9.3 Registration template

File: `src/main/webapp/WEB-INF/templates/pages/auth/new-user.html`

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <title>Register</title>
    <script src="https://cdn.tailwindcss.com"></script>
</head>
<body class="bg-gray-100 min-h-screen flex items-center justify-center">
    <div class="bg-white p-8 rounded-lg shadow-md w-full max-w-md">
        <h1 class="text-2xl font-bold mb-6 text-center">Register</h1>

        <div th:if="${error}" class="bg-red-100 border border-red-400 text-red-700 px-4 py-3 rounded mb-4"
             th:text="${error}"></div>

        <form th:action="@{/admin/register}" th:object="${newUserData}" method="post">
            <input type="hidden" th:name="${_csrf.parameterName}" th:value="${_csrf.token}">
            <div class="mb-4">
                <label for="email" class="block text-gray-700 font-medium mb-2">Email</label>
                <input type="email" id="email" th:field="*{email}"
                       class="w-full px-3 py-2 border border-gray-300 rounded focus:outline-none focus:border-blue-500"
                       required>
                <p th:if="${#fields.hasErrors('email')}" th:errors="*{email}" class="text-red-500 text-sm mt-1"></p>
            </div>
            <div class="mb-6">
                <label for="password" class="block text-gray-700 font-medium mb-2">Password</label>
                <input type="password" id="password" th:field="*{password}"
                       class="w-full px-3 py-2 border border-gray-300 rounded focus:outline-none focus:border-blue-500"
                       required>
                <p th:if="${#fields.hasErrors('password')}" th:errors="*{password}" class="text-red-500 text-sm mt-1"></p>
            </div>
            <button type="submit"
                    class="w-full bg-blue-500 hover:bg-blue-600 text-white font-medium py-2 px-4 rounded">
                Create Account
            </button>
        </form>

        <p class="mt-4 text-center text-gray-600">
            Already have an account? <a th:href="@{/admin/login}" class="text-blue-500 hover:underline">Login</a>
        </p>
    </div>
</body>
</html>
```

#### 9.4 Home template

File: `src/main/webapp/WEB-INF/templates/pages/home.html`

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org"
      xmlns:sec="http://www.thymeleaf.org/extras/spring-security">
<head>
    <meta charset="UTF-8">
    <title>PlanIt - Home</title>
    <script src="https://cdn.tailwindcss.com"></script>
</head>
<body class="bg-gray-100 min-h-screen">
    <div th:replace="~{fragments/header :: header}"></div>

    <main class="container mx-auto px-4 py-8 text-center">
        <h1 class="text-3xl font-bold mb-4">Welcome to PlanIt</h1>
        <p class="text-gray-600 mb-8">Hello, <span sec:authentication="name">user</span></p>

        <div class="flex justify-center gap-4">
            <a th:href="@{/places}" class="bg-blue-500 hover:bg-blue-600 text-white font-medium py-3 px-6 rounded-lg">
                Explore Places
            </a>
            <a th:href="@{/plans}" class="bg-green-500 hover:bg-green-600 text-white font-medium py-3 px-6 rounded-lg">
                My Plans
            </a>
            <a th:href="@{/plans/new}" class="bg-purple-500 hover:bg-purple-600 text-white font-medium py-3 px-6 rounded-lg">
                Create Plan
            </a>
        </div>
    </main>
</body>
</html>
```

### 10. Files to delete

These files were considered for deletion but are **kept** (still needed for session management):
- `src/main/java/com/valhalla/presentation/shared/SessionInterceptor.java` — protects admin routes
- `src/main/java/com/valhalla/presentation/shared/UserSession.java` — carries user info in session
- `src/main/java/com/valhalla/presentation/login/LoginRequest.java` — login form DTO

**Keep these files** (still needed):
- `src/main/java/com/valhalla/presentation/shared/GlobalExceptionHandler.java`
- `src/main/java/com/valhalla/presentation/shared/NewUserRequest.java`
- `src/main/java/com/valhalla/domain/login/LoginService.java`
- `src/main/java/com/valhalla/domain/login/LoginServiceImpl.java`

### 11. Update BaseJpaConfig

File: `src/main/java/com/valhalla/config/BaseJpaConfig.java`

```java
entityManagerFactory.setPackagesToScan(
    "com.valhalla.domain.user",
    "com.valhalla.domain.login",
    "com.valhalla.domain.place",
    "com.valhalla.domain.plan",
    "com.valhalla.domain.planplace"
);

@EnableJpaRepositories(basePackages = "com.valhalla.infrastructure")
```

### 12. Update MyServletInitializer

File: `src/main/java/com/valhalla/MyServletInitializer.java`

```java
import com.valhalla.config.SecurityConfig;  // ADD THIS

// In getServletConfigClasses():
return new Class<?>[] {
    SpringWebConfig.class,
    JpaConfig.class,
    DatabaseInitializationConfig.class,
    SecurityConfig.class,  // ADD THIS
};
```

### 13. CSRF token helpers

#### In Thymeleaf forms

```html
<form th:action="@{/plans}" method="post">
    <input type="hidden" th:name="${_csrf.parameterName}" th:value="${_csrf.token}">
</form>
```

#### In Vue.js fetch() calls

```html
<meta name="_csrf" th:content="${_csrf.token}">
<meta name="_csrf_header" th:content="${_csrf.parameterName}">
```

```javascript
methods: {
    getCsrfToken() {
        const meta = document.querySelector('meta[name="_csrf"]');
        return meta ? meta.getAttribute('content') : '';
    },
    getCsrfHeader() {
        const meta = document.querySelector('meta[name="_csrf_header"]');
        return meta ? meta.getAttribute('content') : 'X-CSRF-TOKEN';
    }
}
```

### 14. Environment variables

File: `.env.example`

```bash
# Database
DB_HOST=localhost
DB_PORT=5432
DB_NAME=valhalla
DB_USER=user
DB_PASSWORD=user

# Spring Security
SECURITY_SECRET=mySecretKeyForCSRFAtLeast32CharactersLong!

# Server
SERVER_PORT=8080
```

## Archivos a crear/modify (implementado)

| File | Action |
|------|--------|
| `pom.xml` | Added spring-security-web, spring-security-config, thymeleaf-extras-springsecurity6, spring-security-test |
| `config/SecurityConfig.java` | Rewritten: SecurityFilterChain (CSRF, form login, logout, session management) |
| `config/BaseWebConfig.java` | Removed SessionInterceptor; added SpringSecurityDialect |
| `MyServletInitializer.java` | Added SecurityConfig.class |
| `infrastructure/security/CustomUserDetailsService.java` | Created: bridges UserRepository to Spring Security |
| `infrastructure/security/CustomAuthenticationSuccessHandler.java` | Created: sets loginTime in session after login |
| `presentation/login/LoginController.java` | Simplified: removed validateLogin/logout (Spring Security handles them) |
| `presentation/user/UserController.java` | Uses Authentication instead of UserSession |
| `templates/components/navbar.html` | Uses `sec:authorize`, `sec:authentication` |
| `templates/pages/auth/login.html` | Added CSRF token |
| `templates/pages/auth/new-user.html` | Added CSRF token |
| `templates/pages/admin/users.html` | Added CSRF tokens; uses `${currentUserEmail}` |
| `templates/pages/home.html` | Uses `sec:authentication` instead of `${user.*}` |
| `presentation/shared/SessionInterceptor.java` | Deleted |
| `presentation/shared/UserSession.java` | Deleted |
| `presentation/login/LoginRequest.java` | Deleted |
