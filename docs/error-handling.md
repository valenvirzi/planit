# Error Handling

How errors are handled across all layers of the application.

## Overview

```
Exception thrown in domain/service
        ↓
GlobalExceptionHandler catches it
        ↓
Returns ModelAndView with error message + re-renders the form
```

## Validation Errors

Validation happens in two places:

### 1. DTO Validation (before reaching the service)

Using Hibernate Validator annotations on DTOs:

```java
package com.valhalla.presentation.shared;

public class NewUserRequest {

  @NotBlank(message = "Email is required")
  @Email(message = "Email is not valid")
  private String email;

  @NotBlank(message = "Password is required")
  @Size(min = 8, message = "Password must be at least 8 characters")
  private String password;
}
```

Controller checks `BindingResult`:

```java
package com.valhalla.presentation.login;

@PostMapping("/admin/register")
public ModelAndView register(
  @Valid @ModelAttribute("newUserData") NewUserRequest newUserData,
  BindingResult bindingResult
) {
  if (bindingResult.hasErrors()) {
    // Re-render form with validation errors
    return renderNewUserWithError(newUserData);
  }
  // ... proceed with business logic
}
```

Template displays errors:

```html
<p th:if="${#fields.hasErrors('email')}" th:errors="*{email}" class="text-sm text-red-600"></p>
```

### 2. Business Errors (thrown by the service)

Services throw custom exceptions:

```java
package com.valhalla.domain.login;

@Service
public class LoginServiceImpl implements LoginService {

  @Override
  public void register(String email, String password) {
    if (userRepository.findByEmail(email).isPresent()) {
      throw new UserAlreadyExists();
    }
    // ... create user
  }
}
```

## Custom Exceptions

All domain exceptions live in `com.valhalla.domain.exception`:

```java
package com.valhalla.domain.exception;

public class UserAlreadyExists extends RuntimeException {}
```

```java
package com.valhalla.domain.exception;

public class UserNotFoundException extends RuntimeException {}
```

**Rules:**
- Extend `RuntimeException` (unchecked exceptions)
- One class per exception
- Name them descriptively: `UserAlreadyExists`, not `DuplicateError`

## Global Exception Handling

`GlobalExceptionHandler` is a `@ControllerAdvice` that catches exceptions thrown by any controller:

```java
package com.valhalla.presentation.shared;

@ControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger LOGGER = Logger.getLogger(GlobalExceptionHandler.class.getName());

  @ExceptionHandler(InvitationNotFoundException.class)
  public ModelAndView handleInvitationNotFound(
    Authentication authentication,
    HttpServletRequest request
  ) {
    return notFound(
      "Esta invitación no está disponible",
      "Ya se respondió, se canceló, es para otra cuenta o el link está incompleto. ...",
      authentication,
      request
    );
  }

  @ExceptionHandler(Exception.class)
  public ModelAndView handleUnexpectedError(
    Exception ex,
    Authentication authentication,
    HttpServletRequest request
  ) {
    LOGGER.log(Level.SEVERE, "Unhandled error", ex);
    return errorPage(
      HttpStatus.INTERNAL_SERVER_ERROR,
      "Algo falló de nuestro lado",
      "Probá de nuevo en un rato.",
      authentication,
      request
    );
  }
}
```

**How it works:**
1. Service throws `PlanNotFoundException`
2. Controller doesn't catch it (lets it propagate)
3. `GlobalExceptionHandler` catches it
4. Answers `404` with `pages/error`: a title, the reason and a way out

The text always comes from the server. Never redirect with the message in the URL
(`?error=...`): the page would have to print something anyone can write in a link.

A rejection that has to return to a form (`UserAlreadyExists`, a plan code that doesn't exist) is
caught in the controller instead: the global handler has no access to what the user typed. After a
redirect the message travels as a flash attribute.

Views rendered from an `@ExceptionHandler` don't get the `@ModelAttribute` values the navbar
needs. All `pages/error` handlers (403, 404, 405, `ResponseStatusException`, and 500) ask
`NavbarModel` for them and pass a specific `errorTitle` so the navbar chrome and `<title>` stay
consistent for both guests and signed-in users.

### Stale pages and closed sessions

A form sent without a current CSRF token is refused by a security filter, before Spring MVC. When a
page sent it, `StalePageHandler` answers the `403` with `pages/stale-page`: what happened and the way
back (08-AUT, AC-06). A script, or anything under `/api/**`, still gets the bare `403`, which is how
`lib/api.js` recognises it. `SecurityPages` renders views from a filter, here and for the `404` below.

### Missing pages

| Request | Answer |
|---------|--------|
| No controller maps the URL | `404` "Esta página no existe" |
| Plan that doesn't exist, or a plan link that was cut short | `404` "Este plan ya no existe o el link está incompleto" |
| Link to a plan that an admin deactivated | `404` "Este plan no está disponible por ahora", without its name, owner or reason |
| Form sent to a plan that is gone, or that the person can't change | `404`, the same text in both cases |
| Used, cancelled or someone else's invitation | `404` "Esta invitación no está disponible" |
| REST controllers | `404` with their own JSON body |

A visitor without a session gets the same `404`. `anyRequest().authenticated()` still rejects
the request; `LoginOrNotFoundEntryPoint` then decides what to answer: the login when a controller
maps the URL (with any method), the `404` page when none does. When in doubt it answers with the
login, and `/api/**` always does. `/admin/**` has its own chain and always asks for its own login.
`UnknownRouteSecurityTest` walks every mapping: a new public route has to be added to its list.

## Error Messages

Messages the user reads are in Spanish (voseo). They are defined in:
- DTO validation annotations (`message` attribute)
- Controller helper methods (e.g., `renderLoginWithError`)
- `GlobalExceptionHandler` handlers

**Convention:** error messages start with a capital letter, no period at the end.

## Testing Error Handling

See [testing.md](testing.md) for patterns on testing error handling.

Key tests to write:
- Controller returns correct view on validation error
- Controller throws exception on business error
- `GlobalExceptionHandler` catches and returns correct view
