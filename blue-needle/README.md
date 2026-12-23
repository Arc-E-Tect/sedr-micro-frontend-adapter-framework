# Blue Needle

Blue Needle is the reference micro-frontend (MFE) of this repository.
It is a small Angular client for the Family Ties microservice in [`../family-ties`](../family-ties).
Together with the reference micro-frontend adapter (MFA) in [`../mfe-adapter/reference-app`](../mfe-adapter/reference-app), which runs the [`../mfe-adapter`](../mfe-adapter) framework with nothing added, it forms the MFE : MFA : microservice triple of the pattern.

The app has three lazy-loaded routes:

| Route | What it does | API calls |
|---|---|---|
| Persons | Add a person, find persons by last name, delete a person | `POST /v1/familyties`, `GET /v1/familyties/lastnames/{lastName}`, `DELETE /v1/familyties/lastnames/{lastName}?firstname={firstName}` |
| Relationships | Record a relationship, find relations by type and last name | `POST /v1/familyties/relationships`, `GET /v1/familyties/relationships/{type}/lastnames/{lastName}` |
| System | Show the health of the service | `GET /actuator/health` |

The app only calls relative paths.
The Angular dev server proxies them to a backend, so the same build runs against stubs or against the real service.

## Backends

Blue Needle runs in one of two modes.

| Mode | Backend | Proxy configuration | Backend URL |
|---|---|---|---|
| Stubs | The WireMock contract stubs that `family-ties` publishes | `proxy.conf.json` | `https://localhost:8443` |
| Real | `family-ties` behind the reference MFA | `proxy.conf.real.json` | `http://localhost:8091` |

The stubs are the ones in `family-ties/app/src/main/resources/wiremock`.
`family-ties` verifies them against the real service, so stubs mode exercises the same contract without building anything.

## Prerequisites

- Node.js `^26.13.0`, as declared in `package.json`.
- Docker with Docker Compose.
- For real mode: Java 25 and the keystore set-up of `family-ties` (see `family-ties/setup-test-env.sh`).

Install the dependencies once:

```bash
npm ci
```

## Running Blue Needle

### Stubs mode

```bash
# Start the Family Ties contract stubs on https://localhost:8443
npm run stubs:up

# Start the Angular dev server on http://localhost:4200
npm start
```

Open http://localhost:4200.

`./start-frontend.ps1` does the same as `npm start`, and first stops any process on port 4200.
`./stop-frontend.ps1` stops the dev server again.

Check that the stubs are loaded:

```bash
curl -k https://localhost:8443/__admin/mappings
```

Stop the stubs:

```bash
npm run stubs:down
```

### Real mode

Real mode puts the reference MFA between Blue Needle and `family-ties`, as the pattern intends.

```bash
# 1. One-time keystore set-up of family-ties
export SSL_KEYSTORE_PASSWORD='<your-local-secret>'
(cd ../family-ties && ./setup-test-env.sh)

# 2. Build family-ties' jar, then start family-ties from it, with its database, on http://localhost:8080,
#    with a database password of its own
export POSTGRES_PASSWORD='<another-local-secret>'
../family-ties/gradlew -p ../family-ties :app:bootJar
docker compose -f ../family-ties/docker-compose.prebuilt.yml up -d --build app postgres

# 3. Start the reference MFA on http://localhost:8091, without login or token exchange
../mfe-adapter/gradlew -p ../mfe-adapter :reference-app:bootRun \
  --args='--spring.profiles.active=local --server.port=8091 --mfe-adapter.microservice.base-url=http://localhost:8080 --mfe-adapter.security.login.enabled=false --mfe-adapter.security.session.enabled=false --mfe-adapter.security.token-exchange.enabled=false --mfe-adapter.security.token-relay.enabled=false'

# 4. Start the Angular dev server against the MFA
npm run start:real
```

The MFA runs on port 8091 because `family-ties` already uses port 8080.

Real mode is not verified yet.
It waits on [#9](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/9) and [#18](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/18).

## Smoke tests

The smoke suite in `blue-needle-smoke/` drives the UI in a headless browser.
It uses Gherkin features, Cucumber step definitions and Playwright.
The features describe what a user does on the Persons, Relationships and System pages.
Test data is set up through the API, and everything is checked through the UI.

The browser used by Playwright is installed with:

```bash
npm run smoke:browser
```

### Running the suite

```bash
# Stubs mode: start the stubs and the dev server, run the suite, stop everything
npm run smoke:test

# Real mode: start family-ties, the reference MFA and the dev server, run the suite, stop everything
export SSL_KEYSTORE_PASSWORD='<your-local-secret>'
export POSTGRES_PASSWORD='<another-local-secret>'
npm run smoke:test:real
```

Both commands install the browser first.

To run only the scenarios against a dev server that already runs:

```bash
npm run smoke:test:run
```

Set `BLUE_NEEDLE_URL` to test a UI that is not on `http://localhost:4200`.

### Known defects

A scenario tagged `@known-defect` shows a defect that has its own issue, named by the `@issue-<number>` tag next to it.
These scenarios are skipped by default, so the suite stays green while the defect is open.
Run them on their own with:

```bash
npx cucumber-js --profile known-defects
```

When the issue is fixed, remove both tags in the same pull request.

No scenario is tagged as a known defect at the moment.

## Scripts

| Script | What it does |
|---|---|
| `npm start` | Dev server against the stubs (`proxy.conf.json`) |
| `npm run start:real` | Dev server against the reference MFA (`proxy.conf.real.json`) |
| `npm run build` | Production build |
| `npm test` | Unit tests |
| `npm run stubs:up` / `stubs:down` | Start or stop the Family Ties contract stubs |
| `npm run smoke:browser` | Install the headless browser for the smoke suite |
| `npm run smoke:test` | Full smoke run in stubs mode |
| `npm run smoke:test:real` | Full smoke run in real mode |
| `npm run smoke:test:run` | Run the scenarios only |

See [`BLUE_NEEDLE_ENGINEERING_GUIDE.adoc`](BLUE_NEEDLE_ENGINEERING_GUIDE.adoc) for the design decisions behind Blue Needle.
