# Family Ties

Spring Boot 4 microservice for managing family members and relationships following hexagonal architecture.

## Prerequisites

### Environment Variables (Required)

This project follows a **zero-credentials policy**. No secrets are stored in git, including test credentials and SSL keystores.

Before running tests, set up environment variables and generate keystores:

```bash
# Option 1: Use the setup script (recommended - generates keystores automatically)
./setup-test-env.sh

# Option 2: Use environment variables with the script
export SSL_KEYSTORE_PASSWORD="your-ssl-password"  # Keystores will be generated with this password
export H2_PASSWORD="your-strong-h2-password"
export POSTGRES_PASSWORD="your-strong-postgres-password"
./setup-test-env.sh

# Option 3: Export variables directly and generate keystores manually
export H2_USERNAME=sa
export H2_PASSWORD="your-strong-password"
export POSTGRES_DB=familyties
export POSTGRES_USER=familyties
export POSTGRES_PASSWORD="your-strong-password"
export SSL_KEYSTORE_PASSWORD="your-ssl-password"
# Then generate the keystores of the system and E2E tests by hand
for dir in app/src/testSystem/resources/ssl app/src/testE2E/resources/ssl; do
  mkdir -p "$dir"
  keytool -genkeypair -alias familyties -keyalg RSA -keysize 2048 \
    -storetype PKCS12 -keystore "$dir/keystore.p12" \
    -storepass "$SSL_KEYSTORE_PASSWORD" -keypass "$SSL_KEYSTORE_PASSWORD" -validity 3650 \
    -dname "CN=localhost, OU=Test, O=FamilyTies, L=City, ST=State, C=US"
done
```

The setup script will:
- Use environment variables if already set (especially `SSL_KEYSTORE_PASSWORD`)
- Prompt for values if not set (with secure password prompts)
- Generate strong random passwords for all credentials if you press Enter
- **Generate SSL keystores** (`keystore.p12`) with your chosen password
- Create synchronized non-secret `.env` files at project root and `app/src/testE2E/resources/.env`
- Keep `SSL_KEYSTORE_PASSWORD` environment-only (never persisted in `.env`)

**IMPORTANT**: All passwords can be freely chosen. The keystores are generated locally with your chosen `SSL_KEYSTORE_PASSWORD`.

The `.env` file and `keystore.p12` files are gitignored and will never be committed.

## Build & Test

```bash
# Fast feedback - runs unit, component, and architecture tests (~30 seconds)
./gradlew check

# Full build with integration tests
./gradlew build

# Complete QA pipeline - runs all tests including WireMock verification, contract, system, and E2E
# Note: QA task automatically disables configuration cache to ensure proper Docker container lifecycle
# For a completely clean QA run (recommended for final verification):
./gradlew clean QA --no-daemon  # ~55-60 seconds

# Or just run QA (uses incremental builds with daemon):
./gradlew QA  # ~50-55 seconds

# Run E2E tests only (independent from testContract/testSystem)
./gradlew testE2E
```

**Test Pipeline:**
- `check` runs fast tests only (unit + component + architecture), and `verifyNoKeystoreInJar`, which fails when the boot jar contains a keystore
- `QA` runs the complete verification pipeline: build → WireMock verification → contract tests → system tests → E2E tests
  - **Configuration cache is automatically disabled** for QA task to ensure proper Docker container lifecycle
  - Ensures sequential execution: `testContractWiremock` → `testSystemWiremock` → `composeDown` → `testContract` → `testSystem` → `testE2E`
  - Consistent performance: ~50-60 seconds regardless of clean/incremental builds
  - WireMock containers (port 8443) are stopped before E2E tests start their application container
- `testSystem` and `testContract` depend on `testComponent` (run in parallel)
- `testE2E` runs independently and validates E2E env consistency before startup
- Individual test tasks can be run independently - Docker Compose plugin automatically manages container cleanup

**Test Suites:**
- `test` - Unit tests (JUnit, fast feedback)
- `testComponent` - Component tests (Spring context, H2 in-memory, no SSL)
- `testContract` - API contract tests (HTTP, mocked dependencies, Spring REST Docs)
- `testContractWiremock` - Contract tests against WireMock in Docker
- `testSystem` - System integration tests (PostgreSQL via Testcontainers, SSL, embedded app)
- `testSystemWiremock` - System tests against WireMock stubs in Docker
- `testArchitecture` - Architecture compliance tests (ArchUnit)
- `testE2E` - End-to-end tests (full Docker Compose stack with containerized app)

Test suites are defined via `testing { suites { ... } }` in [app/build.gradle](app/build.gradle).

**Removal gate:** every source set compiles with `-Xlint:removal -Werror`, so an API that Spring or another library marks for removal fails the build instead of leaving a warning.
The tests call the service with `RestClient`, not `RestTemplate`, which Spring Framework 7.1 marks for removal.
A use that a library forces, such as the `RestTemplate` that Spring Security's `NimbusJwtDecoder` takes, gets `@SuppressWarnings("removal")` with a comment that says why.

**Note**: The `testE2E` suite is **intentionally excluded** from the standard build to keep builds fast and infrastructure-independent. E2E tests require Docker Compose to be running.

📖 **For detailed testing documentation:**
- [SYSTEM_TESTING.md](SYSTEM_TESTING.md) - System integration tests with PostgreSQL and SSL
- [E2E_TESTING.md](E2E_TESTING.md) - End-to-end tests with Docker Compose

### Running E2E Tests

E2E tests validate the complete application in a production-like environment by:
1. Running the containerized Family Ties application (via Docker Compose)
2. Connecting external REST clients to test the HTTPS endpoints
3. Using a real PostgreSQL database (not mocked)

#### Quick Start (Recommended)

The testE2E task automatically manages the Docker Compose lifecycle:

```bash
./gradlew testE2E
```

This single command automatically:
- Validates E2E environment consistency (`validateE2EEnvironment`)
- Builds the boot jar, and the app's image from it with `Dockerfile-prebuilt`, so that the image build downloads nothing
- Starts the Docker Compose stack (postgres + containerized app)
- Loads non-secret environment variables from `app/src/testE2E/resources/.env`
- Uses `SSL_KEYSTORE_PASSWORD` from your shell environment
- Runs all 26 E2E test scenarios
- Stops and cleans up the Docker Compose stack (even if tests fail)

The automatic lifecycle management is configured in [app/build.gradle](app/build.gradle) using:
- `dependsOn tasks.named('e2eComposeUp')` - starts stack before tests
- `finalizedBy tasks.named('e2eComposeDown')` - cleanup after tests complete

#### Manual Workflow

For debugging or step-by-step execution:

```bash
# 1. Start the containerized application stack (keeps it running)
./gradlew e2eComposeUp

# 2. View application logs
./gradlew e2eComposeLogs

# 3. Load environment variables and run tests
export SSL_KEYSTORE_PASSWORD="your-ssl-password"
export $(grep -v '^#' app/src/testE2E/resources/.env | xargs)
./gradlew testE2E --no-daemon

# 4. Stop the stack when done
./gradlew e2eComposeDown
```

#### What's Running?

The E2E environment includes:
- **postgres:19-alpine** - PostgreSQL database on port 5432
- **familyties/app:e2e** - Containerized Family Ties application on port 8443 (HTTPS)
- Both containers linked via Docker Compose network
- Tests run **outside** containers as REST clients (similar to production usage)

#### Environment Variables

Tests require these variables:
- From shell environment: `SSL_KEYSTORE_PASSWORD` and `POSTGRES_PASSWORD`
- From `app/src/testE2E/resources/.env`: `POSTGRES_DB`, `POSTGRES_USER`, `SERVER_PORT`

Run `./setup-test-env.sh` to generate the `.env` file if it doesn't exist.

## Security expectations

- HTTPS is mandatory; the Cucumber security suites ([family-ties/app/src/testSystem/resources/features/security_policy.feature](app/src/testSystem/resources/features/security_policy.feature) and [family-ties/app/src/testE2E/resources/features/security_policy.feature](app/src/testE2E/resources/features/security_policy.feature)) assert that HTTP requests to person and relationship endpoints are rejected.

### The check of the inner token

The microservice can check who the user is and what they may do.
The check is off by default, and then the microservice answers everybody who can reach it.
With `familyties.security.enabled=true` every request needs an inner token: an access token of the Authorization Service, a signed JWT (RFC 9068), as a Bearer token in the `Authorization` header.

| Setting | Environment variable | Meaning |
|---|---|---|
| `familyties.security.enabled` | `FAMILYTIES_SECURITY_ENABLED` | `true` switches the check on |
| `spring.security.oauth2.resourceserver.jwt.jwk-set-uri` | `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWK_SET_URI` | The address of the Authorization Service's public keys |
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` | `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI` | The issuer (`iss`) that the token must have |
| `spring.security.oauth2.resourceserver.jwt.audiences` | `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_AUDIENCES` | The audiences (`aud`), of which the token must have at least one |

With the check on, the microservice refuses to start when one of the other three settings is missing.

The `roles` claim of the token says what the user may do:

| Role | Allows |
|---|---|
| `READER` | Every `GET` |
| `EDITOR` | Every request |

| Answer | When |
|---|---|
| `401` | The request has no valid inner token |
| `403` | The user's roles don't allow the request |
| `503` | The Authorization Service's keys can't be fetched, so the token can't be checked |

`/actuator/health` never needs a token, and it is the only actuator endpoint exposed.
The [security example](../examples/mfa-example-security/README.adoc) runs the microservice with the check on.

#### Mutual TLS

Spring Boot's own properties give the microservice mutual TLS, without a change to it:

| Setting | Meaning |
|---|---|
| `spring.ssl.bundle.pem.<name>.*` | An SSL bundle: the microservice's certificate and key, and the CAs it trusts |
| `server.ssl.bundle`, `server.ssl.client-auth=need` | Only a client with a certificate from those CAs gets a connection, the MFA for one |
| `spring.http.clients.ssl.bundle` | The bundle for the call for the Authorization Service's keys: the CAs it trusts, and the client certificate when the Authorization Service requires one |

The security example sets them through environment variables in its `docker-compose.yml`.

## Run locally

```bash
./gradlew bootRun
```

or with containers:

```bash
docker-compose up --build
```

Service listens on `https://localhost:8080` for versioned endpoints under `/v1`.

## Database schema

Flyway owns the schema: the migrations in [app/src/main/resources/db/migration](app/src/main/resources/db/migration) run at startup, on H2 and on PostgreSQL alike.
Hibernate only checks that the entities match the tables (`spring.jpa.hibernate.ddl-auto: validate`); it never creates or changes a table.
A change to an entity therefore comes with a new migration, `V<n>__<description>.sql`; a migration that has run is never edited.

A database whose tables an earlier version created through Hibernate has no Flyway history yet.
Start the application once with `SPRING_FLYWAY_BASELINE_ON_MIGRATE=true` and `SPRING_FLYWAY_BASELINE_VERSION=1`, so that Flyway records the existing tables as version 1 instead of creating them again.

Error responses carry no exception messages: the application leaves `server.error.include-message` at Spring Boot's default, `never`.

## API Contract

See [app/src/main/resources/openapi_familyties.yaml](app/src/main/resources/openapi_familyties.yaml).

## Docker

- `docker-compose.yml` starts app, PostgreSQL 19 Alpine, and WireMock (TLS-ready)
  - **PostgreSQL 19-alpine**: Smaller image size, full ARM64/Apple Silicon support
  - **WireMock 4.0.0-beta.44-1**: Standard image (Alpine variant not available for ARM64)
  - The application sets no Hibernate dialect: Hibernate detects it from the connection, so the same configuration runs on H2 and on PostgreSQL
- `SSL_KEYSTORE_PASSWORD` protects the keystore and `POSTGRES_PASSWORD` the database, one secret for each; set both in your shell's environment, and the stack refuses to start without `POSTGRES_PASSWORD`
- WireMock mounts stubs from `app/src/main/resources/wiremock` with response templating enabled; start it alone with `docker-compose up wiremock` to serve the mocked API contract on ports 8089 (HTTP) and 8443 (HTTPS)
- Docker Compose plugin configuration ensures automatic container cleanup:
  - `stopContainers = true` - stops containers after tests complete
  - `removeContainers = true` - removes stopped containers
  - Individual test tasks (e.g., `testContractWiremock`, `testSystemWiremock`) automatically clean up their containers
- `docker-compose.prebuilt.yml` is provided for **offline or firewalled environments** where Docker cannot run Gradle during the build. Pre-build the jar locally first, then Docker skips the Gradle step entirely.
  `Dockerfile-prebuilt` copies `app/build/docker/familyTies.jar`, the copy of the boot jar under a fixed name that `bootJar` leaves, so neither the plain jar nor a jar of an earlier version can take its place.
  The end-to-end tests and Blue Needle's real smoke test build Family Ties' image this way, in CI too:
  ```bash
  # 1. Build the jar locally (requires JDK 25)
  ./gradlew :app:bootJar --no-daemon

  # 2. Start the stack using the pre-built jar
  docker compose -f docker-compose.prebuilt.yml up --build
  ```
  Docker will fail immediately with a `COPY` error if the jar is missing — this is intentional (fail fast).
  > **Note**: The image does not contain the E2E keystore.
  > The E2E stack mounts `app/src/testE2E/resources/ssl/keystore.p12` into the container at runtime.

## Run system/e2e suites against WireMock only

Use this flow to validate the WireMock expectations against the OpenAPI contract while the app is still under development.

For comprehensive system test documentation including real PostgreSQL integration, see [SYSTEM_TESTING.md](SYSTEM_TESTING.md).

1. Start only the WireMock container (TLS on 8443 uses the same `SSL_KEYSTORE_PASSWORD` you provide):
	```bash
	docker-compose up wiremock
	```
2. Point the Cucumber suites at WireMock by overriding the base URL (either env var or `-Dfamilyties.base-url`):
	- zsh/bash (macOS/Linux):
		```bash
		FAMILYTIES_BASE_URL=https://localhost:8443/v1/familyties ./gradlew testSystem --no-daemon --no-build-cache --info
		FAMILYTIES_BASE_URL=https://localhost:8443/v1/familyties ./gradlew testE2E --no-daemon --no-build-cache --info
		```
	- PowerShell (Windows/macOS):
		```powershell
		$env:FAMILYTIES_BASE_URL="https://localhost:8443/v1/familyties"; ./gradlew testSystem --no-daemon --no-build-cache --info
		$env:FAMILYTIES_BASE_URL="https://localhost:8443/v1/familyties"; ./gradlew testE2E --no-daemon --no-build-cache --info
		```
3. Expected result: both suites should pass just like they do against the real service. If they fail, either the WireMock stubs in [app/src/main/resources/wiremock](app/src/main/resources/wiremock) or the implementation behind [app/src/main/resources/openapi_familyties.yaml](app/src/main/resources/openapi_familyties.yaml) has drifted—fix whichever side is out of sync.

## Releases

Family Ties is released on its own, with tags `family-ties-v<version>`, by [.github/workflows/family-ties-release.yml](../.github/workflows/family-ties-release.yml) when a change to `family-ties/` reaches `main`.
[release.config.js](release.config.js) holds its configuration; see [CONTRIBUTING.md](../CONTRIBUTING.md#releases) for how versions are worked out.
