# Contributing to the Micro-Frontend Adapter framework

Thank you for your interest in contributing! This document provides guidelines to help ensure a smooth contribution process.

## Code of Conduct

Please be respectful and professional in all interactions. We are committed to maintaining a welcoming and inclusive community.

## How to Contribute

### Reporting Issues

Found a bug or security issue?
- **Security issues**: See [SECURITY.md](SECURITY.md) for responsible disclosure
- **Bugs**: Open an issue on GitHub with a clear description and reproduction steps

### Pull Request Process

1. **Fork** the repository
2. **Create a branch** for your changes, named after its commit type (see [Branch Naming](#branch-naming)):
   ```bash
   git checkout -b fix/short-description
   ```

3. **Make your changes** following the code standards below

4. **Commit with Conventional Commits** format:
   ```
   feat(scope): short description
   
   Optional detailed explanation
   ```

   **Commit types**:
   - `feat`: New feature
   - `fix`: Bug fix
   - `perf`: Performance improvement
   - `refactor`: Code refactoring
   - `test`: Adding or updating tests
   - `ci`: CI/CD changes
   - `docs`: Documentation changes
   - `chore`: Other changes (dependencies, config, etc.)

5. **Push** to your fork and **create a Pull Request**

6. **Ensure all checks pass**:
   - ✅ Build and tests pass, and the secret scan finds nothing (the **Build result** check)
   - ✅ Code review approved
   - ✅ Pre-commit hooks pass

### Code Standards

- **Java**:
  - Follow Google Java Style Guide conventions
  - Use JDK 25+ features appropriately
  - Add meaningful comments for complex logic
  - Write unit tests for new functionality

- **All Languages**:
  - Keep code readable and maintainable
  - Add documentation for public APIs
  - Include tests for new features

### Security Best Practices

- **NO hardcoded secrets**: Use environment variables or `.env` files
- **NO test credentials**: Use `${VAR}` placeholders in configuration files
- **SECRET DETECTION**: Pre-commit hooks will catch and block secrets
- **WORKFLOWS**: Ensure GitHub Actions workflows use secrets, not hardcoded values
- See [ZERO_CREDENTIALS_POLICY.md](ZERO_CREDENTIALS_POLICY.md) for details

### Git Hooks

Before committing, install [gitleaks](https://github.com/gitleaks/gitleaks), which the pre-commit hook needs (on macOS: `brew install gitleaks`), and ensure hooks are installed:
```bash
git config core.hooksPath .githooks
chmod +x .githooks/pre-commit .githooks/pre-push
```

Hooks will:
- Detect hardcoded secrets with gitleaks and the rules of `.gitleaks.toml`
- Validate GitHub Actions workflows
- Check for keystore files
- Refuse a push to a branch whose pull request is merged (pre-push)

### Testing

Every pull request and every push to `main` runs the [Build](.github/workflows/build.yml) workflow.
Its jobs check the projects of the repository:

| Job | What it runs | Run it locally |
|-----|--------------|----------------|
| Check | `./gradlew check` in each Gradle build: `mfe-adapter`, `family-ties`, each example's `mfa`, and the security example's `gateway` | `./gradlew check` in that folder |
| Test and build | `npm ci`, `npm test` and `npm run build` in each Angular app: `blue-needle` and each example's `mfe` | the same commands in that folder |
| Stack tests family-ties | `testContract`, `testSystem`, `testSystemWiremock`, `testContractWiremock` and `testE2E` against Docker Compose stacks | `./setup-test-env.sh`, then the same Gradle tasks in `family-ties`; see [family-ties/SYSTEM_TESTING.md](family-ties/SYSTEM_TESTING.md) |
| Smoke tests blue-needle | the smoke suite in stubs mode and in real mode | `npm run smoke:test` and `npm run smoke:test:real` in `blue-needle`; see [blue-needle/README.md](blue-needle/README.md) |
| Test the repository's scripts | the tests of the Git hooks, the release scripts and the CI rules, and a configuration of the framework's build without its `gradle.properties`, as the examples' images build it (it needs Java) | `node --test .githooks/*.test.js release/*.test.js .github/*.test.js` |
| Scan for secrets | gitleaks over the pull request's commits, or over `main`'s whole history | `gitleaks git --redact .` |

The repository's own tests, in `.github`, `.githooks` and `release`, and the framework's coordinates gate, guard rules such as the packages of every project and the jobs a change runs.
Update them in the same pull request when what they guard changes, for example when an example is added; see [.github/copilot-instructions.md](.github/copilot-instructions.md), which the AI coding agents follow too.

The stack tests need the secrets `SSL_KEYSTORE_PASSWORD`, `POSTGRES_PASSWORD` and `H2_PASSWORD`.
The workflow generates them for each run; locally, export your own.

A pull request runs only the jobs that its changes need; the first job, **Work out the jobs the changes need**, decides with [.github/affected.js](.github/affected.js):

- a change to the framework checks the framework, the reference app's mutation gate, every example MFA, which includes the framework, and the smoke tests against the reference MFA;
- a change to one project, such as an example's `mfa` or `mfe`, `family-ties` or `blue-needle`, runs that project's jobs, and the smoke tests that use it;
- a change to documentation only, any `*.md` or `*.adoc` file or a file in a `docs` folder, runs no build;
- a change to the build workflow, to `.github/affected.js`, or to a file that no rule knows runs every job.

The repository's scripts and the secret scan always run, and a push to `main`, the weekly run and a run by hand run every job.
Within a Gradle build, Gradle's build cache (`org.gradle.caching=true` in each build's `gradle.properties`) runs only the tasks whose inputs changed: a change to one test suite runs only that suite.
A test that reads files must declare them as inputs of its task, or a cached result hides a change to them.

**Build result** fails when any job fails or is cancelled, and passes when the jobs that ran passed and the others were skipped, so it is the one check a pull request must pass.

### Test Levels

The framework's tests are split by level, each level a Gradle test suite with a source folder of its own:

| Suite | Folder | What it tests |
|-------|--------|---------------|
| `test` | `mfe-adapter/src/test` | Unit tests: one class, without a Spring context |
| `testWeb` | `mfe-adapter/src/testWeb` | The web layer, through MockMvc |
| `testAutoConfiguration` | `mfe-adapter/src/testAutoConfiguration` | The auto-configuration and its plug points, through `ApplicationContextRunner` |
| `testArchitecture` | `mfe-adapter/src/testArchitecture` | The architecture rules, through ArchUnit, including that dependencies point inwards, that no package is named `dto`, and that every test sits in the suite of its level |
| `testComponent` | `mfe-adapter/reference-app/src/testComponent` | The reference MFA started as an application, against WireMock |

`./gradlew check` in `mfe-adapter` runs them all, with the coverage gate over their combined data; `./gradlew <suite>` runs one.
`check` also runs the mutation gate: [PIT](https://pitest.org) changes the framework's code, and the `test`, `testWeb` and `testAutoConfiguration` suites must catch every change.
A test that covers a line without checking what it does fails that gate.
`./gradlew pitest` runs it alone, with its report in `mfe-adapter/build/reports/pitest/index.html`.
The component tests have a mutation gate of their own: they must catch at least 90% of the changes PIT makes to the framework's code.
`./gradlew :reference-app:pitest` runs it alone, in about 11 minutes, with its report in `mfe-adapter/reference-app/build/reports/pitest/index.html`.
Both gates analyse incrementally: PIT keeps a history in `.pitest-history`, and re-tests only the mutants whose class or tests changed since.
The history sits outside `build`, and no Delete task names it: Gradle would delete it as a stale output, such as the history that CI restores into a fresh checkout.
In CI, pull requests start from the history of main's last build, and only main's builds save theirs.
The reference app's gate runs in a CI job of its own, beside the framework's check, so that each fits its time limit when PIT analyses every mutant.
A weekly run starts without a history, so that PIT analyses every mutant, and catches what it can't tell from the classes, such as a changed configuration file.
The release workflows don't run the gates again.
Family Ties and the examples gate their own code at 90%, each with `./gradlew pitest` in its build, as part of its `check`.
vanilla-mfa has no gate, because its application class is its only class.
`./gradlew clean` leaves the history, which stays valid, because PIT checks each class and test for changes; delete the project's `.pitest-history` to make the next run analyse everything.
See [the developer guide](mfe-adapter/docs/developer-guide.adoc#test-levels) for where a new test belongs, and [Testing Your MFA](mfe-adapter/docs/developer-guide.adoc#testing-your-mfa) for how an MFA tests its own code.

## Development Setup

1. **Prerequisites**: JDK 25+, Node.js 26 with npm for the Angular apps and the repository's scripts, and Docker for the stack tests and the examples' Docker Compose stacks.
   Each Gradle build brings its own Gradle wrapper, so Gradle needn't be installed.
   The Git hooks need [gitleaks](https://github.com/gitleaks/gitleaks) for every commit, [actionlint](https://github.com/rhysd/actionlint) for a commit that changes a workflow, and the [GitHub CLI](https://cli.github.com/) (`gh`) for the pre-push hook's check of the branch's pull request; on macOS: `brew install gitleaks actionlint gh`.
2. **Clone**: `git clone https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework.git`
3. **Hooks**: `git config core.hooksPath .githooks` in the clone; see [Git Hooks](#git-hooks).
4. **Environment**: secrets come from your shell's environment only; each project's README names the variables it needs, such as Family Ties' `SSL_KEYSTORE_PASSWORD` and `POSTGRES_PASSWORD`.
5. **Build**: run `./gradlew build` in the Gradle build you work on, such as `mfe-adapter` or `family-ties`; the repository has no build at its root.
   See [Testing](#testing) for what CI runs and how to run it locally.

## Branch Naming

Name a branch `<type>/<short-description>`, with the Conventional Commit type of its change as the prefix, the same type as the pull request's title:
- `feat/oidc-logout` - New feature
- `fix/configuration-hygiene` - Bug fix
- `docs/update-readme` - Documentation updates
- `refactor/`, `test/`, `ci/`, `build/` and `chore/` - the other commit types

## Getting Help

- **Questions**: Open a discussion or issue on GitHub
- **Documentation**: See README.md and policy documents
- **Security**: See [SECURITY.md](SECURITY.md)

## Merge Process

Your PR will be merged once:
1. ✅ The **Build result** check passes: every project that the changes concern builds and its tests pass, and gitleaks finds no secrets
2. ✅ Code review approved
3. ✅ Branch is up-to-date with `main`

## Releases

Each project has a release cycle and a semantic version of its own:

| Project | Folder | Tag |
|---------|--------|-----|
| The MFA framework, with its reference app | `mfe-adapter/` | `mfe-adapter-v<version>` |
| Family Ties | `family-ties/` | `family-ties-v<version>` |
| Blue Needle | `blue-needle/` | `blue-needle-v<version>` |
| Each example, with its MFA and MFE | `examples/<example>/` | `<example>-v<version>`, for example `vanilla-mfa-v<version>` |

When a pull request that changes a project's folder is merged, the project's release workflow (`.github/workflows/<project>-release.yml`) runs:
1. semantic-release works out the next version from the Conventional Commits that changed the project's folder since its last tag; commits that change only other folders do not count.
2. The project is built and tested with that version.
3. The release is tagged, the project's `CHANGELOG.md` gets its release notes, and a GitHub release is created.

Nothing is published to a registry.
In git, each Gradle build's `gradle.properties` says `version = 0.0.0`; the release workflow sets the released version before it builds, and the tag records it.

The commit types decide the version:
- `feat` and `improvement` release a minor version;
- `fix`, `docs`, `refactor`, `perf`, `revert`, `scenario` and `maintenance` release a patch;
- `test`, `build`, `ci`, `chore` and `style` release nothing;
- a breaking change (`feat!:` or a `BREAKING CHANGE` footer) releases a major version, but only from 1.0.0 on.

Every project starts at 0.0.1, from a seed tag `<project>-v0.0.0`.
Until a project's 1.0.0 is released, no change counts as breaking, even one that breaks compatibility: it releases a minor version.
Releasing 1.0.0 is a decision, never the side effect of a commit.

Each project's `release.config.js` and `package.json` hold its release configuration and tooling; the scripts they share are in `release/`, with their tests (`node --test release/*.test.js`).
The release workflows need the repository secret `SEMANTIC_RELEASE_TOKEN`, a token that may push to `main`, tag and create releases.
When semantic-release fails, for example because that token is missing or has expired, the release workflow fails; only a push with no commit that releases anything ends without a release and still succeeds.

A new project gets a `release.config.js`, a `package.json` with the release tooling, a release workflow, an entry in `release/release-setup.test.js` and in the table above, and a seed tag `<project>-v0.0.0` before its first change is merged.

## License

By contributing, you agree that your contributions will be licensed under the MIT License.
