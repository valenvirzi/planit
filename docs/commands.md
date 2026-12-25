# Commands Reference

## Maven

To run Maven commands, either in the IDE's integrated terminal or in another terminal, use the main `mvn` command followed by the command or lifecycle phase to execute.

> Maven runs all the phases prior to the lifecycle phase you specify.

### Lifecycle phases

```shell
# Cleans the target directory from the previous build
mvn clean

# Validates that the project is correct
mvn validate

# Compiles the project source code
mvn compile

# Runs the Java test suites (unit + MockMvc integration)
mvn test

# Packages the compiled code into a JAR or WAR file
mvn package

# Verifies that the package is valid
mvn verify

# Installs the package into the local Maven repository
mvn install
```

### Common combinations

```shell
# Most common , downloads dependencies, compiles, and runs tests
mvn clean install

# Clean build with tests
mvn clean package

# Run tests only
mvn test
```

### Development server

```shell
# Start Jetty with hot-reload (template + JS changes auto-refresh)
mvn jetty:run

# Full rebuild + start
mvn clean jetty:run
```

Jetty runs at [http://localhost:8080](http://localhost:8080). Java changes require a restart; template and vendored JS changes reload live.

## Docker

### Start / stop

```shell
# Start PostgreSQL + app with hot-reload
docker compose up

# Stop and remove containers + volumes
docker compose down --rmi local

# Throw the local database away and rebuild it -- DESTROYS ALL LOCAL DATA
.\scripts\gate.ps1 reset-db
```

`reset-db` is the local remedy for a schema that no longer matches the entities, because
`hibernate.hbm2ddl.auto=update` never drops a column. See
[setup.md](setup.md#database-schema).

### Common commands

```shell
# Show running containers
docker ps

# Show all containers
docker ps -a

# Show all images
docker images

# Show container logs
docker logs <containerId>

# Remove a container
docker rm <containerId>

# Remove an image
docker rmi <imageId>

# Run a container with bash
docker run -it --entrypoint /bin/bash valhalla
```

## Testing

```shell
# Run all Java tests (uses in-memory HSQLDB, no PostgreSQL needed)
mvn test

# Same, skipping Checkstyle/PMD/CPD/Prettier/JaCoCo -- fastest loop
mvn test -Pdev

# One entry point for every gate: .\scripts\gate.ps1 <command>[=<target>] [options]
.\scripts\gate.ps1 list                     # every class per layer, with test counts
.\scripts\gate.ps1 list UserServiceTest     # the methods in one class, fully qualified
.\scripts\gate.ps1 unit                     # unit tests only
.\scripts\gate.ps1 integration              # MockMvc integration tests only
.\scripts\gate.ps1 e2e                      # E2E only, brings up PostgreSQL + Chromium
.\scripts\gate.ps1 e2e -Headed -SlowMo 300   # watch the browser
.\scripts\gate.ps1 e2e=LoginViewE2E         # run only what you name
.\scripts\gate.ps1 all                      # unit + integration + E2E in one `mvn verify`
.\scripts\gate.ps1 check                    # Checkstyle, PMD, CPD, Prettier; changes no files
.\scripts\gate.ps1 js                       # the frontend JS contract (docs/guide-js.md)
.\scripts\gate.ps1 js -Strict               # same, but fail on a violation instead of reporting
.\scripts\gate.ps1 coverage                 # the whole suite, then the line coverage table
.\scripts\gate.ps1 unit -Fast               # skip the static-analysis gates
```

Bare `.\scripts\gate.ps1` prints help. Nothing runs unless you name a layer.

Git Bash runs the same thing: `pwsh -c '.\scripts\gate.ps1 e2e -Headed -SlowMo 300'`.

For the full E2E setup — the dedicated database, `DB_NAME`, headed mode and reading failure
artifacts — see [testing.md](testing.md#e2e-tests). That section is canonical; this file only
lists the one-line commands.

## CI/CD (GitHub Actions)

The pipeline runs on every push and PR to `main`, except when only docs changed. All its jobs
run in parallel, so it takes as long as the slowest one. A new push to a PR cancels the run of
the previous push.

### `lint` , static analysis

1. Frontend JS contract (`gate.ps1 js -Strict`)
2. Checkstyle (naming, Javadoc, imports)
3. PMD + CPD (logic issues, duplication)
4. Prettier formatting (check only; fix with `gate.ps1 check -Fix`)

### `tests` , unit + integration + coverage

Runs `mvn package` without the static-analysis gates, which `lint` already covers:
1. Unit + integration tests (HSQLDB), split over one JVM per CPU
2. JaCoCo coverage check (80% floor, 100% for domain/presentation)
3. WAR packaging

### `e2e` , Playwright against a real stack, in 10 shards

Each shard is a machine of its own that:
1. Starts the runner's PostgreSQL 16 with a dedicated `valhalla_e2e` database
2. Installs Playwright's Chromium, pinned to the version in `pom.xml` (cached between runs)
3. Compiles, boots Jetty and runs its share of the E2E classes
4. If something fails, uploads `target/failsafe-reports/` and `target/e2e-artifacts/` (per-test
   screenshot and Playwright trace) as `failsafe-reports-<shard>`

`scripts/e2e-shard.sh` decides which classes go to each shard. It reads the `e2e` directory, so a
new `*E2E.java` is picked up without registering it anywhere. To change the number of shards,
edit the `shard` list in `.github/workflows/ci.yml`.

If any job fails, the pipeline fails.

**To run the full pipeline locally before pushing:**

```shell
mvn clean verify
```
