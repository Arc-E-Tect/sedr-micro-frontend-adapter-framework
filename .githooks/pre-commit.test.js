// Run with: node --test .githooks/*.test.js
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const hook = path.join(__dirname, 'pre-commit');
// The repository's gitleaks configuration, which the scratch repositories get a copy of
const gitleaksConfig = path.join(__dirname, '..', '.gitleaks.toml');

/**
 * Runs the pre-commit hook in a new repository in which the given files are staged.
 * `env` replaces variables of the hook's environment, such as PATH.
 */
function commitWith(files, env = {}) {
    const repo = fs.realpathSync(fs.mkdtempSync(path.join(os.tmpdir(), 'pre-commit-')));
    spawnSync('git', ['init', '--quiet'], { cwd: repo });
    if (fs.existsSync(gitleaksConfig)) {
        fs.copyFileSync(gitleaksConfig, path.join(repo, '.gitleaks.toml'));
    }
    for (const [name, content] of Object.entries(files)) {
        fs.mkdirSync(path.dirname(path.join(repo, name)), { recursive: true });
        fs.writeFileSync(path.join(repo, name), content);
    }
    spawnSync('git', ['add', '--all'], { cwd: repo });
    const result = spawnSync('bash', [hook], { cwd: repo, encoding: 'utf8', env: { ...process.env, ...env } });
    return { accepted: result.status === 0, messages: result.stderr + result.stdout };
}

/**
 * A secret-like value of the given length, made when the tests run, so that no secret is
 * written in this file, which the hook scans when it is committed.
 */
function randomValue(length) {
    const characters = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
    return Array.from({ length }, () => characters[Math.floor(Math.random() * characters.length)]).join('');
}

const githubToken = () => 'ghp' + '_' + randomValue(36);

test('a file whose path merely contains "ks" is accepted', () => {
    for (const name of ['src/JacksonArchitectureTest.java', 'docs/tasks.md', 'hooks/README.txt']) {
        assert.equal(commitWith({ [name]: 'class Example {}\n' }).accepted, true, name);
    }
});

test('a keystore is refused, whatever its extension', () => {
    for (const extension of ['p12', 'pfx', 'jks', 'ks', 'keystore', 'truststore', 'P12']) {
        const name = `ssl/server.${extension}`;
        const { accepted, messages } = commitWith({ [name]: 'binary' });
        assert.equal(accepted, false, name);
        assert.match(messages, /keystore files must not be committed/, name);
    }
});

test('the messages end their lines with a newline, not with a literal \\n', () => {
    const { messages } = commitWith({ 'ssl/server.jks': 'binary' });
    assert.doesNotMatch(messages, /\\n/);
    assert.match(messages, /committed\. Remove these from the stage:\nssl\/server\.jks\n/);
});

test('a secret in a configuration file is refused', () => {
    const cases = {
        'src/main/resources/application.yml': `spring:\n  security:\n    client-secret: ${randomValue(32)}\n`,
        'config/application.properties': `github.token=${githubToken()}\n`,
        'config/settings.json': `{ "token": "${githubToken()}" }\n`,
        'build.gradle': `def token = '${githubToken()}'\n`,
        'pom.xml': `<token>${githubToken()}</token>\n`,
    };
    for (const [name, content] of Object.entries(cases)) {
        const { accepted, messages } = commitWith({ [name]: content });
        assert.equal(accepted, false, name);
        assert.match(messages, /leaks found/, name);
    }
});

test('a secret in source code is refused', () => {
    const { accepted } = commitWith({ 'src/Client.java': `class Client { String token = "${githubToken()}"; }\n` });
    assert.equal(accepted, false);
});

test('a weak credential written as it is is refused, in configuration and in code', () => {
    // Weak on purpose: gitleaks' own rules only flag token formats and high-entropy values
    const weak = 'local' + '-secret';
    const cases = {
        'src/main/resources/application-local.yml': `spring:\n  security:\n    client-secret: ${weak}\n`,
        'config/application.properties': `db.password=${weak}\n`,
        'config/.env.local': `DATABASE_PASSWORD=${weak}\n`,
        'config/settings.json': `{ "password": "${weak}" }\n`,
        'src/Client.java': `class Client { String password = "${weak}"; }\n`,
        'src/client.ts': `const apiKey = '${weak}';\n`,
    };
    for (const [name, content] of Object.entries(cases)) {
        const { accepted } = commitWith({ [name]: content });
        assert.equal(accepted, false, name);
    }
});

test('placeholders, references and names of credentials are accepted', () => {
    const { accepted, messages } = commitWith({
        'src/main/resources/application.yml': [
            'spring:',
            '  security:',
            '    password: <your-password>',
            '    client-secret: # Set via SECURITY_MFA_CLIENT_SECRET',
            '    token-uri: https://idp.example.com/token',
            '    password-file: classpath:password.txt',
            '',
        ].join('\n'),
        'src/Client.java': [
            'class Client {',
            '    static final String PASSWORD_PARAMETER = "password";',
            '    String password = System.getenv("DATABASE_PASSWORD");',
            '    String secret = properties.getSecret();',
            '}',
            '',
        ].join('\n'),
        'docs/setup.md': 'Set `password: <your-password>` in your `.env` file.\n',
    });
    assert.equal(accepted, true, messages);
});

test('what configuration files hold instead of secrets is accepted', () => {
    const { accepted, messages } = commitWith({
        'src/main/resources/application.yml': [
            'spring:',
            '  datasource:',
            '    password: ""',
            '  security:',
            '    client-secret: ${SECURITY_MFA_CLIENT_SECRET}',
            '  ssl:',
            '    private-key: file:/certs/tls.key',
            '',
        ].join('\n'),
    });
    assert.equal(accepted, true, messages);
});

test('a secret marked as allowed on its line is accepted', () => {
    const { accepted, messages } = commitWith({
        'src/test/resources/application-test.yml': `client-secret: ${githubToken()} # gitleaks:allow\n`,
    });
    assert.equal(accepted, true, messages);
});

test('without gitleaks the commit is refused, with how to install it', () => {
    const { accepted, messages } = commitWith({ 'docs/notes.md': 'Nothing secret.\n' }, { PATH: '/usr/bin:/bin' });
    assert.equal(accepted, false);
    assert.match(messages, /gitleaks is not installed/);
    assert.match(messages, /brew install gitleaks/);
});

test("the repository's gitleaks configuration extends gitleaks' own rules", () => {
    assert.match(fs.readFileSync(gitleaksConfig, 'utf8'), /\[extend\][^[]*useDefault\s*=\s*true/);
});
