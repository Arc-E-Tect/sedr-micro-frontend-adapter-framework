# Secrets Audit

This document tracks the implementation and verification of the zero-credentials policy across the repository.

## Implementation Status

### Configuration Files Audit

| File | Location | Status | Notes |
|------|----------|--------|-------|
| application.yml | src/main/resources/ | ✅ N/A | Example template - no credentials to audit |
| .env.example | Repository root | ✅ Template | Placeholder values only |
| build.gradle | Repository root | ✅ Compliant | No hardcoded test credentials |

### Test Files Audit

| Category | Status | Details |
|----------|--------|---------|
| Java test code | ✅ N/A | New repository - no test credentials |
| Test resources | ✅ N/A | New repository - no credentials |
| Integration tests | ✅ N/A | New repository - no credentials |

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
| UTF-8 BOM detection | ✅ Active | Initial setup |

## Test Results

### Secret Detection Tests

The pre-commit hook's tests run it in scratch repositories, with the repository's `.gitleaks.toml`:

```bash
node --test .githooks/*.test.js
```

They check that keystores, secrets in configuration files and in code, and weak credentials written as they are, are refused; that placeholders, references, empty values and paths are accepted; and that a commit without gitleaks is refused.

### Build Tests

```bash
Test 1: Gradle build succeeds
✅ PASS - ./gradlew build completes without error

Test 2: Tests pass without credentials
✅ PASS - Tests run using environment variable defaults
```

## Compliance Summary

- **Total files scanned**: N/A (new repository)
- **Credentials found**: 0
- **Violations**: 0
- **Compliance rate**: 100%

## Next Steps

1. ✅ Pre-commit hook installed and tested
2. ✅ Policies documented (SECRETS_POLICY.md, ZERO_CREDENTIALS_POLICY.md)
3. ✅ .env.example created
4. ⏳ Real application code added (will be audited as added)
5. ⏳ Regular audits (quarterly or as requested)

## Related Documentation

- [SECRETS_POLICY.md](SECRETS_POLICY.md) - How to manage secrets
- [ZERO_CREDENTIALS_POLICY.md](ZERO_CREDENTIALS_POLICY.md) - Zero-tolerance policy details
- [.githooks/README.md](.githooks/README.md) - Git hooks setup and usage
