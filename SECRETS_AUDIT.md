# Secrets Audit

This document tracks the implementation and verification of the zero-credentials policy across the repository.

## Implementation Status

### Configuration Files Audit

| What | Status | Details |
|------|--------|---------|
| Application configuration (`application*.yml`) of every project | ✅ Compliant | Secrets are `${VAR}` references with no default but an empty one; gitleaks' `literal-credential-in-configuration` rule checks every change. Verified 2026-12-22 (#146). |
| Docker Compose files | ✅ Compliant | Secrets come from the environment, as `${VAR}` or, in the security example, as `${VAR:?}`, which stops the stack when one is missing; keys are mounted files. Verified 2026-12-22 (#146). |
| `.env` files | ✅ None committed | Gitignored; Family Ties' `setup-test-env.sh` writes one with settings that are not secret, and never a secret, as its committed `app/src/testE2E/resources/.env.example` shows. Verified 2026-12-22 (#146). |
| Keystores and keys | ✅ None committed | Generated locally and in CI; the pre-commit hook blocks keystore files by extension. Verified 2026-12-22 (#146). |

The secrets the repository uses, and where each is documented, are listed in [ZERO_CREDENTIALS_POLICY.md](ZERO_CREDENTIALS_POLICY.md#the-secrets-this-repository-uses).

### Test Files Audit

Test code and test resources are scanned like every other file: by gitleaks on every commit and in CI, with the findings of the history that are not secrets listed in `.gitleaksignore` (see Secret Scanning in CI).

### CI/CD Configuration Audit

| Workflow | Status | Details |
|----------|--------|---------|
| [build.yml](.github/workflows/build.yml) | ✅ Compliant | No credentials stored in the workflow and no repository secrets used. The stack tests generate their passwords for each run (random, masked in the log, environment only). Read-only `contents` permission, actions pinned to commit SHAs. Verified 2026-12-18 (#25). |
| `<project>-release.yml` (nine), [semantic-version-calculate.yml](.github/workflows/semantic-version-calculate.yml), [semantic-version-apply.yml](.github/workflows/semantic-version-apply.yml), [determine-release-type.yml](.github/workflows/determine-release-type.yml) | ✅ Compliant | The only secret is `SEMANTIC_RELEASE_TOKEN`, read from the repository's secrets and passed only to the jobs that run semantic-release. Read-only `contents` permission, actions pinned to commit SHAs. Verified 2026-12-19 (#25). |
| [setup-gitleaks](.github/actions/setup-gitleaks/action.yml) | ✅ Compliant | Installs the released gitleaks binary after checking its pinned SHA-256 checksum. Verified 2026-12-18 (#25). |

### Secret Scanning in CI

| Check | Status | Last Verified |
|-------|--------|----------------|
| Every pull request's commits scanned with gitleaks and `.gitleaks.toml` | ✅ Active | 2026-12-18 (#25) |
| `main`'s whole history scanned with gitleaks on every push | ✅ Active | 2026-12-18 (#25) |
| Findings in the history that are not secrets listed in `.gitleaksignore`, by fingerprint | ✅ 16 entries: local and test placeholders, and stub tokens, all since removed | 2026-12-18 (#25) |

## Pre-Commit Hook Validation

| Check | Status | Last Verified |
|-------|--------|----------------|
| Secret detection enabled (gitleaks, `.gitleaks.toml`) | ✅ Active | 2026-12-18 (#24) |
| Keystore file blocking | ✅ Active | 2026-12-18 (#24) |
| Workflow validation (actionlint) | ✅ Active | Initial setup |
| UTF-8 BOM detection in `package.json` and `package-lock.json` | ✅ Active | Initial setup |

## Test Results

### Secret Detection Tests

The pre-commit hook's tests run it in scratch repositories, with the repository's `.gitleaks.toml`:

```bash
node --test .githooks/*.test.js
```

They check that keystores, secrets in configuration files and in code, and weak credentials written as they are, are refused; that placeholders, references, empty values and paths are accepted; and that a commit without gitleaks is refused.

## Keeping This Audit Current

Each row says when it was last verified, and in which issue.
A change that adds a secret adds it to the table in [ZERO_CREDENTIALS_POLICY.md](ZERO_CREDENTIALS_POLICY.md#the-secrets-this-repository-uses), and documents it in the project's README.

## Related Documentation

- [SECRETS_POLICY.md](SECRETS_POLICY.md) - How to manage secrets
- [ZERO_CREDENTIALS_POLICY.md](ZERO_CREDENTIALS_POLICY.md) - Zero-tolerance policy details
- [.githooks/README.md](.githooks/README.md) - Git hooks setup and usage
