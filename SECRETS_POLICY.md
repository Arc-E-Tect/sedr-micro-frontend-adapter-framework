# Secrets Management Policy

## Overview

This project enforces strict policies to prevent secrets from being committed to version control. Secrets include passwords, API keys, tokens, private keys, and other sensitive credentials.

## Pre-Commit Hook Protection

The repository includes a pre-commit hook (`.githooks/pre-commit`) that scans the staged changes for secrets with [gitleaks](https://github.com/gitleaks/gitleaks) before allowing a commit.
Install gitleaks first (on macOS: `brew install gitleaks`): without it, the hook refuses every commit.

### What is Detected

gitleaks scans every file type with the rules of [.gitleaks.toml](.gitleaks.toml):
- gitleaks' own rules: known token formats, such as GitHub, AWS and Slack tokens, private keys and JWTs, and high-entropy values
- `literal-credential-in-configuration`: a key named like a credential, such as `password`, `secret`, `token`, `api-key`, `private-key` or `credentials`, with a value written as it is, in configuration files (`yml`, `yaml`, `properties`, `toml`, `ini`, `conf`, `cfg`, `.env`)
- `literal-credential-in-code`: a string literal assigned to a variable or key named like a credential, such as `password`, `apiKey` or `client_secret`, in every other file but documentation

### What is Allowed

The following patterns are **allowed** and will not trigger the hook:

#### 1. Placeholders
```yaml
password: <your-password>
api_key: <YOUR_API_KEY>
```

#### 2. Environment Variables
```yaml
password: ${PASSWORD}
secret: ${API_SECRET}
```

#### 3. Empty Values, Paths and Comments
```yaml
password: ""
private-key: file:/certs/tls.key
client-secret: # Set via SECURITY_MFA_CLIENT_SECRET
```

#### 4. Examples in Documentation
Documentation (`.md`, `.adoc`) may show a credential written as it is, as an example of what not to do; gitleaks' own rules still apply to it.

#### 5. Allow-listed Values
What is known not to be a secret is allow-listed in `.gitleaks.toml`, in the rule it concerns and with the reason.

### What is Blocked

Any file with actual secret values will be rejected:

```yaml
# ❌ BLOCKED - hardcoded password, however weak
password: EXAMPLE_PASSWORD
client-secret: local-secret

# ❌ BLOCKED - hardcoded API key
api_key: EXAMPLE_API_KEY_VALUE

# ❌ BLOCKED - hardcoded token
bearer_token: EXAMPLE_TOKEN_eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9
```

## How to Store Secrets Properly

### For Local Development

1. Export the secrets in your shell, or let a secret manager or a password manager's CLI export them; never write them to a file, `.env` included:
   ```bash
   export POSTGRES_PASSWORD='<your-password>'
   ```

2. Reference them as environment variables in configuration:
   ```yaml
   spring:
     datasource:
       password: ${POSTGRES_PASSWORD}
   ```

Each project's README names the secrets it needs.
A `.env` file may hold settings that are not secret, such as a port or a database name; Family Ties' `setup-test-env.sh` writes one, and leaves the secrets out of it.

### For Production

- Use environment variables injected by your deployment platform
- Use secret management services (AWS Secrets Manager, Azure Key Vault, etc.)
- Use CI/CD secret storage (GitHub Secrets, GitLab CI/CD Variables, etc.)

## Testing the Hook

The hook's tests run it in scratch repositories, with the repository's `.gitleaks.toml`:

```bash
node --test .githooks/*.test.js
```

To try it by hand:

### Test 1: Try to commit a file with a secret
```bash
# Create a test file with a secret
echo "password: secretValue123" > test-secret.yml
git add test-secret.yml
git commit -m "Test secret detection"
```

**Expected Result**: Commit is blocked with an error message.

### Test 2: Try to commit with a placeholder
```bash
# Create a file with a placeholder
echo "password: <your-password>" > test-placeholder.yml
git add test-placeholder.yml
git commit -m "Test placeholder"
```

**Expected Result**: Commit succeeds.

### Test 3: Try to commit with an environment variable
```bash
# Create a file with an environment variable
echo "password: \${PASSWORD}" > test-envvar.yml
git add test-envvar.yml
git commit -m "Test environment variable"
```

**Expected Result**: Commit succeeds.

## Bypassing the Hook (Emergency Only)

If you absolutely must bypass the hook (not recommended):

```bash
git commit --no-verify -m "Emergency commit"
```

**⚠️ Warning**: This bypasses all security checks. Only use in genuine emergencies and ensure no secrets are committed.

## False Positives

If the hook incorrectly flags something as a secret, its message names the rule, the file and the line:

1. **Use placeholders**: `password: <your-password>`
2. **Use environment variables**: `password: ${PASSWORD}`
3. **Allow the line**: add the comment `gitleaks:allow` on it
4. **Allow the finding**: add its fingerprint to `.gitleaksignore`
5. **Allow a known value**: add an allow-list to the rule in `.gitleaks.toml`, with the reason

## Reporting Issues

If you find a legitimate case that should be allowed but is being blocked, or vice versa, please:

1. Document the specific case
2. Explain why it should/shouldn't be blocked
3. Open an issue or submit a PR to update `.gitleaks.toml`
