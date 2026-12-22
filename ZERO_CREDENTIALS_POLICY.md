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
spring:
  datasource:
    password: ${POSTGRES_PASSWORD}

# ❌ WRONG - Hardcoded test credentials (will be blocked by pre-commit hook)
spring:
  datasource:
    password: testpassword
```

### Build Scripts

Build scripts pass secrets on from the environment, with **NO hardcoded defaults**; a task that needs a secret fails when it is missing, as Family Ties' `validateSystemEnvironment` does.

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

### The Secrets This Repository Uses

| Secret | Used by | Documented in |
|--------|---------|---------------|
| `SSL_KEYSTORE_PASSWORD`, `POSTGRES_PASSWORD`, `H2_PASSWORD` | Family Ties' tests and its Docker Compose stack | [family-ties/README.md](family-ties/README.md) |
| `MFE_ADAPTER_OIDC_PROVIDER_CLIENT_SECRET`, `MFE_ADAPTER_AUTHZ_CLIENT_SECRET`, `MFE_ADAPTER_TLS_PRIVATE_KEY` | The reference MFA, with login, token exchange or TLS on | [the deployment guide](mfe-adapter/docs/deployment-guide.adoc) |
| `SECURITY_MFA_CLIENT_SECRET`, `SECURITY_MFA_AUTHZ_CLIENT_SECRET`, `SECURITY_MFA_USER_PASSWORD` | The security example's stack | [its README](examples/mfa-example-security/README.adoc) |
| `SEMANTIC_RELEASE_TOKEN` | The release workflows, from the repository's GitHub secrets | [CONTRIBUTING.md](CONTRIBUTING.md#releases) |

### Running Tests/Applications Locally

Export the secrets a project needs in your shell; every value may be freely chosen, because each stack creates its database, keystores and clients with the values you give:

```bash
export POSTGRES_PASSWORD='<your-password>'
./gradlew testE2E
```

They are never written to a file, `.env` included.

### CI/CD Configuration

The build workflow generates the stack tests' passwords for each run, random and masked in the log, and passes them on in the environment only; it uses no repository secret.
The release workflows read only `SEMANTIC_RELEASE_TOKEN` from the repository's secrets.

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

You don't: export the secrets the project needs, as its README describes.
Family Ties' `./setup-test-env.sh` asks for them, or generates them, and tells you what to export.

### "What if I need different credentials for different scenarios?"

Override via environment variables:
```bash
POSTGRES_PASSWORD='<another-password>' ./gradlew testE2E
```

### "Can I use any password values I want?"

**YES! All passwords can be freely chosen.**

Use whatever credentials work for your local development environment; keep them in your shell's environment.

---

**Remember**: The safest credential is the one that never makes it into version control.
