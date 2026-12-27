# Deployment

`Dockerfile` builds the production image; `DockerfileDev` is only for development. The image compiles
the Tailwind styles, builds the WAR and serves it from a standalone Jetty on port 8080. It runs on any
host that takes a container and has a PostgreSQL database.

```shell
docker build -t planit .
```

## Variables

| Variable | Description | Default |
| :--- | :--- | :--- |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | The database | local development values |
| `DB_SSLMODE` | `require` for a hosted database | `prefer` |
| `APP_BASE_URL` | Public address, with `https://`. It also makes the session cookie travel only over HTTPS | `http://localhost:8080` |
| `DEFAULT_LANGUAGE` | `es` or `en`: the language of whoever does not ask for one, such as the bots that build link previews | `es` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | The first admin. Without both, none is created and the log says so | none |
| `SMTP_*` | Mail, optional ([setup.md](setup.md#email)). Without it nobody can recover a password | none |

Changing `ADMIN_PASSWORD` later does not change an account that already exists.

## What differs from development

- **Admin account.** The credentials in the README are created only when the app runs from the source
  tree.
- **Sign-in limit.** 20 submissions every 10 minutes per visitor on each sign-in, sign-up and recovery
  form. It reads the visitor from the last entry of
  `X-Forwarded-For`, so the app must sit behind the host's proxy and not be reachable around it.
- **Styles.** `scripts/compile-styles.sh` compiles them from the same block of `layouts/base.html`
  the browser compiles in development.

Sessions, the sign-in counts and the place cache live in memory: run **one** instance.

## Start time

Measured on 2026-12-27 with 512 MB, from `docker run` to the first page, with the demo data already
in the database:

| CPU | First page |
| :--- | :--- |
| 1 | 13 s |
| 0.25 | 87 s (before `docker/ROOT.xml` cut Jetty's class scan) |
| 0.1 (Render's free plan) | 257 s (same) |

It uses about 280 MB. A host that sleeps needs one full CPU and something that visits
`/manifest.json` every few minutes, which answers without touching the database.
