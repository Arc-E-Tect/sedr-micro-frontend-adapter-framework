# Zero Credentials in Repository Policy

**Policy Level**: Mandatory - No Exceptions

## Policy Statement

**No credentials of any kind may be committed to version control, including test credentials.**

This zero-tolerance policy eliminates the entire class of vulnerabilities related to:
- Accidental production deployment of test configurations
- Credential leakage through configuration file copying
- Security risks from "safe" test passwords being similar to production patterns

## Rationale

Even test credentials introduce vulnerabilities when:
1. Configuration files are accidentally deployed to production
2. Test configurations are copied and reused in production contexts
3. Developers use similar patterns for both test and production credentials
4. Configuration files are shared across environments

**The only safe credential is one that doesn't exist in version control.**

## Implementation

### Configuration Files

All configuration files use environment variable placeholders:

```yaml
# ✅ CORRECT - Uses environment variables
database:
  password: ${DATABASE_PASSWORD}

# ❌ WRONG - Hardcoded test credentials (will be blocked by pre-commit hook)
database:
  password: testpassword
```

### Build Script (Gradle)

Test credentials are passed through from environment variables with **NO hardcoded defaults**:

```gradle
tasks.withType(Test).configureEach {
    // Environment variables - must be set via .env file or shell environment
    environment 'DATABASE_PASSWORD', System.getenv('DATABASE_PASSWORD')
    environment 'API_KEY', System.getenv('API_KEY')
}
```

**Why NO defaults:**
- Even test defaults in build files create security risks
- Forces explicit credential management from the start
- Prevents accidental use of weak test credentials in production-like environments
- CI/CD must explicitly configure credentials

### Pre-Commit Hook Enforcement

The pre-commit hook scans the staged changes in ALL files with [gitleaks](https://github.com/gitleaks/gitleaks) and the rules of [.gitleaks.toml](.gitleaks.toml):

- gitleaks' own rules: known token formats and high-entropy values.
- `literal-credential-in-configuration`: a key named like a credential (`password`, `secret`, `token`, `api-key`, `private-key`, `credentials`, …) with a value written as it is, in `yml`, `yaml`, `properties`, `toml`, `ini`, `conf`, `cfg` and `.env` files.
- `literal-credential-in-code`: a string literal assigned to a variable or key named like a credential, such as `password`, `apiKey` or `client_secret`, in every other file but documentation.

Test configuration files are NOT exempt.

## Allowed Patterns

What stands where a credential would, in any file:

```yaml
# ✅ Placeholder syntax
password: <your-password>

# ✅ Environment variable syntax
password: ${PASSWORD}

# ✅ Comment documentation
password: # Set this via environment variable

# ✅ An empty value, which the environment fills
password: ""

# ✅ A path to where the credential is
private-key: file:/certs/tls.key
```

Documentation (`.md`, `.adoc`) may show a credential written as it is, as an example of what not to do; gitleaks' own rules still apply to it.

Anything else that is known not to be a credential is allow-listed in `.gitleaks.toml`, in the rule it concerns and with the reason, or on its line with the comment `gitleaks:allow`.

## Development Workflow

### Running Tests/Applications Locally

Tests require credentials from a `.env` file or environment variables:

```bash
# Option 1: Use .env file (recommended)
cp .env.example .env
# Edit .env with your credentials
./gradlew test

# Option 2: Export environment variables directly
export DATABASE_PASSWORD=your-password
export API_KEY=your-api-key
./gradlew test

# Option 3: Pass via Gradle CLI
./gradlew test \
  -DDATABASE_PASSWORD=your-password \
  -DAPI_KEY=your-api-key
```

### CI/CD Configuration

CI/CD systems should inject credentials as environment variables:

```yaml
# GitHub Actions example
- name: Run Tests
  env:
    DATABASE_PASSWORD: ${{ secrets.TEST_DB_PASSWORD }}
    API_KEY: ${{ secrets.TEST_API_KEY }}
  run: ./gradlew test
```

## Consequences of Violation

### Pre-Commit Hook

Commits with credentials will be **automatically blocked**:

```
Finding:     password: REDACTED
RuleID:      literal-credential-in-configuration
File:        src/main/resources/application.yml
Line:        5

Error: gitleaks found what looks like a secret in the staged changes (see above).
Secrets must not be committed: read them from the environment instead, as ZERO_CREDENTIALS_POLICY.md describes.
```

A commit without gitleaks installed is refused too.

### Manual Override

Bypassing the hook is **strongly discouraged**:

```bash
git commit --no-verify  # ⚠️ DO NOT DO THIS
```

If you believe you have a legitimate case, discuss with the team first.

## Exceptions

**There are no exceptions to this policy.**

- ❌ Not for test credentials
- ❌ Not for "safe" passwords
- ❌ Not for temporary configurations
- ❌ Not for development environments

The only allowed credentials in the repository are:
- ✅ Placeholders (e.g., `<your-password>`)
- ✅ Environment variable references (e.g., `${PASSWORD}`)
- ✅ Examples of what not to do in documentation (`.md`, `.adoc`)
- ✅ Values allow-listed in `.gitleaks.toml`, with the reason they are not credentials

## Benefits

1. **Zero production risk**: Test configurations cannot be accidentally deployed with credentials
2. **Simplified compliance**: Clear yes/no policy, no judgment calls required
3. **Better security hygiene**: Forces proper credential management from the start
4. **Easier auditing**: grep for credentials in repo should return zero results
5. **CI/CD ready**: Forces teams to use proper secret management systems

## Questions?

### "How do I run tests without setting up environment variables?"

Use the `.env` file approach: copy `.env.example` to `.env` and populate with your credentials.

### "What if I need different credentials for different scenarios?"

Override via environment variables:
```bash
DATABASE_PASSWORD=scenario1 ./gradlew test
```

### "Can I use any password values I want?"

**YES! All passwords can be freely chosen.**

Use whatever credentials work for your local development environment. They are stored in `.env` which is gitignored.

---

**Remember**: The safest credential is the one that never makes it into version control.
