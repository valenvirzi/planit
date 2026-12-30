# Valhalla, Taller Web I

Spring MVC + Thymeleaf + Tailwind project for Taller Web I (UNLaM).

## Quick Start

```shell
git clone <repo-url>
cd valhalla
cp .env.example .env
docker compose up
```

The app runs at [http://localhost:8080](http://localhost:8080).

**Default credentials:** `test@unlam.edu.ar` / `password`. They exist only in development: a
deployment creates its own admin ([docs/deployment.md](docs/deployment.md)).

This starts PostgreSQL + the app in Docker with hot-reload. Source code is mounted as a volume, changes reflect immediately.

## Project Structure

```
src/main/java/com/valhalla/
├── config/                 # Spring configuration (JPA, MVC, security, validation, dev hot-reload)
├── domain/                 # Business logic (entities, services, repository interfaces, exceptions)
│   ├── exception/          # PlanNotFoundException, UserNotFoundException, UserAlreadyExists
│   ├── login/              # LoginService
│   ├── user/               # User, UserService, UserRepository interface
│   ├── place/              # Place, PlaceCategory, PlaceService, PlaceRepository interface
│   └── plan/               # Plan, PlanService, PlanRepository interface
├── infrastructure/         # Persistence (Spring Data JPA repositories) + seeders
│   ├── user/               # JpaUserRepository, UserRepositoryImpl
│   ├── place/              # JpaPlaceRepository, PlaceRepositoryImpl
│   ├── plan/               # JpaPlanRepository, PlanRepositoryImpl
│   ├── login/              # Spring Security adapters for the login flow
│   ├── security/           # CustomUserDetailsService, CustomAuthenticationSuccessHandler
│   ├── UserSeeder.java     # Seeds test admin on startup
│   └── sample/             # Seeds places (and, on request, people and plans) in every city
├── presentation/           # MVC controllers, request DTOs
│   ├── login/              # LoginController (/admin/login)
│   ├── auth/               # AuthController, PasswordRecoveryController (/auth/*)
│   ├── landing/            # LandingController (/)
│   ├── user/               # UserController + EditUserRequest
│   ├── place/              # PlaceController, PlaceRestController
│   ├── plan/               # PlanController + PlanRequest
│   └── shared/             # GlobalExceptionHandler + NewUser/Register/RecoverPassword/ResetPassword requests
└── MyServletInitializer.java  # Bootstrap for external servlet containers

src/main/webapp/
├── WEB-INF/jetty-ee10-web.xml  # response compression, read by Jetty from the WAR
├── WEB-INF/templates/
│   ├── layouts/base.html   # page chrome: head + layout decorator
│   ├── components/
│   │   ├── navbar.html     # top nav, renders the authenticated email
│   │   └── alerts/error-alert.html
│   └── pages/
│       ├── landing.html    # public landing page (/)
│       ├── home.html, error.html
│       ├── admin/          # users list + user form
│       ├── auth/           # /auth/login, /auth/new-user
│       │   └── user/       # login, register, forgot-password, recovery-sent, reset-*
│       ├── places/list.html # places map + sidebar (details render in the sidebar)
│       └── plans/          # list, new, detail (itinerary + map)
└── resources/
    ├── core/js/            # vendored, no build step: tailwind-browser.js, vue.global.prod.js,
    │                       # lucide.min.js, leaflet.js
    ├── css/                # brand.css (tokens and shared pieces), fonts.css + css/fonts/, vendored leaflet.css
    │                       # (+ css/images/ for leaflet's relative url() targets)
    └── images/             # sample place photos, one drawing per category
```

El frontend no tiene paso de build: Tailwind corre en el browser (`tailwind-browser.js`, vendored),
Vue igual (`vue.global.prod.js`) y Leaflet tambien (`leaflet.js` + `leaflet.css`, version fija en
el repo), y su logica de mapa vive en modulos de `resources/core/js/pages/`, no inline en los
templates Thymeleaf.

## Documentation

| Document | Description |
| :--- | :--- |
| [Architecture](docs/architecture.md) | Layered architecture, domain model, dependency rules |
| [Adding a Feature](docs/adding-a-feature.md) | Step-by-step: domain, repository, service, controller, template |
| [Frontend Stack](docs/frontend-stack.md) | Why each tool exists and team conventions |
| [Texts Guide](docs/guide-texts.md) | How to write texts in both languages, and the word list |
| [Vue + Tailwind Guide](docs/guide-vue.md) | How to create views with Vue |
| [CSS + JS Guide](docs/guide-css-js.md) | How to create views with plain CSS + JS |
| [Error Handling](docs/error-handling.md) | Validation, custom exceptions, GlobalExceptionHandler |
| [Testing](docs/testing.md) | Unit tests, integration tests, E2E tests |
| [Environment Setup](docs/setup.md) | Install Java, Maven, Docker, IDE config |
| [Deployment](docs/deployment.md) | Production image, its variables and how it starts |
| [Commands Reference](docs/commands.md) | Maven, Docker, and testing commands |
| [Code Quality](docs/code-quality.md) | Checkstyle, PMD, CPD, JaCoCo, Prettier |
| [Decisions](docs/adr/README.md) | Product decisions the code does not explain |

## Authentication

Spring Security handles auth. `SecurityConfig` configures form login (`/admin/login`), logout (`/admin/logout`), CSRF (exempt for `/api/**`), and session management (several devices per account). `CustomUserDetailsService` bridges `UserRepository` to Spring Security. `CustomAuthenticationSuccessHandler` sets `loginTime` in the HTTP session after successful login. Public routes: `/`, `/share/**`. Protected: `/admin/**` requires `ROLE_ADMIN`. New registrations get `role = USER` and `active = true`.

User-facing auth covers self-registration, `/auth/login` and password recovery.

## Technologies

- Docker
- Java 25 (LTS)
- Spring 6.2.19 + Spring Data JPA 3.5.13 + Spring Security 6.5.11
- Hibernate Validator 8.0.5.Final
- Thymeleaf 3.1.5.RELEASE
- Embedded Jetty Server EE10 12.0.37
- Tailwind CSS 4.3.3 (compiled in the browser)
- Vue.js 3.5.13 (client-side interactivity)
- Leaflet 1.9.4 + OpenStreetMap (interactive maps)
- Spring Test 6.2.19 / Hamcrest 2.2 / JUnit 6.1.2
- Mockito 5.23.0 / Playwright 1.61.0
- PMD 7.26.0 / Checkstyle 13.8.0 / Prettier 0.22 / JaCoCo 0.8.15
