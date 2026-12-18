# Git Hooks

This directory contains Git hooks that enforce security standards and quality checks.

## Setup

Enable the hooks by running:

```bash
git config core.hooksPath .githooks
chmod +x .githooks/pre-commit .githooks/pre-push
```

This configures Git to use hooks from this directory instead of `.git/hooks`.

## Available Hooks

### pre-commit

Validates changes before they are committed:

1. **Keystore Detection**: Blocks commits containing keystore files, recognised by their extension (.p12, .pfx, .jks, .ks, .keystore, .truststore)
2. **Secret Detection**: [gitleaks](https://github.com/gitleaks/gitleaks) scans the staged changes, in every file type, with the rules of [.gitleaks.toml](../.gitleaks.toml)
   - gitleaks' own rules: known token formats (GitHub, AWS, Slack, private keys, JWTs, …) and high-entropy values
   - The repository's own two rules: a credential written as it is, such as `client-secret: local-secret`, in configuration files and as a string literal in code
   - Allowed: empty values (`password: ""`), references (`${PASSWORD}`), placeholders (`<your-password>`), `file:` and `classpath:` paths, and comments
   - See [ZERO_CREDENTIALS_POLICY.md](../ZERO_CREDENTIALS_POLICY.md) for details
3. **UTF-8 BOM Detection**: Prevents files with UTF-8 BOM markers from being committed
4. **Workflow Validation**: Runs `actionlint` on modified GitHub Actions workflows
5. **Package Lock Consistency**: Ensures package-lock.json matches package.json

### pre-push

Validates changes before they are pushed to remote:

1. **PR Status Check**: Prevents pushing to branches with merged or closed pull requests
   - Blocks pushes to branches with merged PRs (hard error)
   - Warns for closed PRs (allows continue with confirmation)
   - Skips check for: main, master, maintenance, section/chapter branches, worktree branches
   - Requires GitHub CLI (`gh`) to be installed and authenticated

2. **Semantic Release Validation**: Validates release.config.js changes
   - Runs `semantic-release --dry-run` when release configs are modified
   - Only validates changes being pushed to main branch
   - Requires GITHUB_TOKEN environment variable

## Tests

The pre-commit hook has tests that run it in a scratch Git repository:

```bash
node --test .githooks/*.test.js
```

## Bypassing Hooks

In rare cases where you need to bypass hooks:

```bash
# Skip pre-commit checks (NOT RECOMMENDED)
git commit --no-verify

# Skip pre-push checks (NOT RECOMMENDED)
git push --no-verify
```

**Warning**: Bypassing hooks can lead to:
- Security issues (committed secrets)
- Broken CI/CD pipelines (invalid workflows)
- Confusion (commits on merged PR branches)

Only bypass hooks if you understand the implications and have a valid reason.

## Dependencies

- **gitleaks**: Required for secret detection, on every commit
  - Install: `brew install gitleaks` (macOS)
  - Download: https://github.com/gitleaks/gitleaks#installing

- **actionlint**: Required for workflow validation
  - Install: `brew install actionlint` (macOS)
  - Download: https://github.com/rhysd/actionlint

- **GitHub CLI (gh)**: Required for PR status checks
  - Install: `brew install gh` (macOS)
  - Authenticate: `gh auth login`

- **npm/npx**: Required for semantic-release validation
  - Should already be available for Node.js projects

## Troubleshooting

### "gitleaks is not installed"

Install gitleaks:
```bash
brew install gitleaks
```

### "actionlint: command not found"

Install actionlint:
```bash
brew install actionlint
```

### "gh: command not found"

Install GitHub CLI:
```bash
brew install gh
gh auth login
```

### "GITHUB_TOKEN not set"

For semantic-release validation, set your GitHub token:
```bash
export GITHUB_TOKEN=your_token
```

Add to `~/.zshrc` for persistence.

### Secret Detection False Positives

If something that is not a secret is flagged, the hook's message names the rule and the line:
- Use a reference or a placeholder instead of a value: `password: ${VAR}` or `password: <description>`
- For one line, add the comment `gitleaks:allow` on it
- For one finding, add its fingerprint, which `gitleaks git --pre-commit --staged --verbose` prints, to `.gitleaksignore`
- For a known value in known files, add an allow-list to the rule in `.gitleaks.toml`, with the reason
