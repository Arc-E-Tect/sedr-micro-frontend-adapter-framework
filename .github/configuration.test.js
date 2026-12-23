// Run with: node --test .github/*.test.js
//
// Readers copy a reference repository's configuration into production (#34): no application's
// configuration exposes more than it needs, in any profile.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');
const SKIPPED = new Set(['node_modules', 'build', 'dist', '.gradle', '.angular', '.git']);

/** The files below a folder of the repository whose path matches, as paths from the repository's root. */
function filesBelow(folder, pattern) {
    return fs.readdirSync(path.join(root, folder), { withFileTypes: true }).flatMap((entry) => {
        const file = `${folder}/${entry.name}`;
        if (entry.isDirectory()) {
            return SKIPPED.has(entry.name) ? [] : filesBelow(file, pattern);
        }
        return pattern.test(file) ? [file] : [];
    });
}

// The configuration every application starts with, in every profile
const APPLICATION_CONFIGURATION = ['mfe-adapter', 'examples', 'family-ties']
    .flatMap((folder) => filesBelow(folder, /\/src\/main\/resources\/application[^/]*\.ya?ml$/));
// Everything that configures Family Ties when it runs: its own files and the stacks that start it
const FAMILY_TIES_SETTINGS = filesBelow('family-ties', /(\/src\/[^/]+\/resources\/application[^/]*|docker-compose[^/]*)\.ya?ml$/);

test('the guard sees the configuration of the reference app, every example and Family Ties', () => {
    for (const app of ['mfe-adapter/reference-app/', 'examples/vanilla-mfa/', 'examples/mfa-example-security/gateway/',
        'family-ties/app/']) {
        assert.ok(APPLICATION_CONFIGURATION.some((file) => file.startsWith(app)), app);
    }
    assert.ok(FAMILY_TIES_SETTINGS.some((file) => file.endsWith('docker-compose.e2e.yml')));
});

test('no application switches the H2 console on', () => {
    const withConsole = APPLICATION_CONFIGURATION.filter((file) => /\bconsole:\s*\n\s*enabled:\s*true\b/.test(read(file)));
    assert.deepEqual(withConsole, []);
});

test('no application exposes an actuator endpoint over the web but health', () => {
    const exposing = APPLICATION_CONFIGURATION.flatMap((file) => [...read(file).matchAll(/\bexposure:\s*\n\s*include:\s*(\S.*)$/gm)]
        .map((include) => include[1].trim())
        .filter((endpoints) => endpoints !== 'health')
        .map((endpoints) => `${file}: ${endpoints}`));
    assert.deepEqual(exposing, []);
});

test('no application sends exception messages in its error page', () => {
    const withMessages = APPLICATION_CONFIGURATION.filter((file) => /\binclude-message:\s*always\b/.test(read(file)));
    assert.deepEqual(withMessages, []);
});

test('Hibernate never changes Family Ties\' schema: the migrations make it', () => {
    const changing = FAMILY_TIES_SETTINGS.flatMap((file) => [...read(file).matchAll(/\b(?:ddl-auto|DDL_AUTO):\s*(\S+)/g)]
        .filter((setting) => setting[1] !== 'validate')
        .map((setting) => `${file}: ${setting[1]}`));
    assert.deepEqual(changing, []);
});

// One secret per purpose (#115): Family Ties' database password is POSTGRES_PASSWORD, never the keystore's
const FAMILY_TIES_STACKS = filesBelow('family-ties', /\/docker-compose[^/]*\.ya?ml$/);
const DATABASE_PASSWORD = /^\s*(POSTGRES_PASSWORD|SPRING_DATASOURCE_PASSWORD):\s*(\S.*)$/gm;
const databasePasswords = (file) => [...read(file).matchAll(DATABASE_PASSWORD)].map((setting) => ({ file, key: setting[1], value: setting[2].trim() }));

test('the guard sees Family Ties\' stacks and their database passwords', () => {
    for (const stack of ['family-ties/docker-compose.yml', 'family-ties/docker-compose.prebuilt.yml']) {
        assert.ok(FAMILY_TIES_STACKS.includes(stack), stack);
        assert.deepEqual(databasePasswords(stack).map((setting) => setting.key).sort(),
            ['POSTGRES_PASSWORD', 'SPRING_DATASOURCE_PASSWORD'], stack);
    }
});

test('no Family Ties stack uses the keystore password as the database password', () => {
    const reused = FAMILY_TIES_STACKS.flatMap(databasePasswords)
        .filter((setting) => /SSL_KEYSTORE_PASSWORD/.test(setting.value))
        .map((setting) => `${setting.file}: ${setting.key}`);
    assert.deepEqual(reused, []);
});

test('Family Ties\' stacks take the database password from POSTGRES_PASSWORD, and refuse to start without it', () => {
    const otherwise = ['family-ties/docker-compose.yml', 'family-ties/docker-compose.prebuilt.yml']
        .flatMap(databasePasswords)
        .filter((setting) => !/^\$\{POSTGRES_PASSWORD:\?[^}]+\}$/.test(setting.value))
        .map((setting) => `${setting.file}: ${setting.key}: ${setting.value}`);
    assert.deepEqual(otherwise, []);
});

test('the Build workflow generates POSTGRES_PASSWORD for Blue Needle\'s real mode, which starts Family Ties\' stack', () => {
    const workflow = read('.github/workflows/build.yml');
    const smokeTests = workflow.slice(workflow.indexOf('\n  Blue-Needle-Smoke-Tests:'), workflow.indexOf('\n  Repository-Scripts:'));
    assert.match(smokeTests, /name: Smoke tests blue-needle/);
    assert.match(smokeTests, /POSTGRES_PASSWORD/);
});

// The framework's defaults live in one place, MfeAdapterProperties (#37): an application sets a property only to change it,
// so that a change of a default reaches every application.
const FRAMEWORK_DEFAULTS = {
    'mfe-adapter.api-gateway.validated-header': 'X-API-Key-Validated',
    'mfe-adapter.api-gateway.validated-value': 'true',
    'mfe-adapter.authorization-service.token-types': '[at+jwt]',
    'mfe-adapter.microservice.context-path': '/api',
};
// Every MFA's configuration, its tests' included
const MFA_CONFIGURATION = ['mfe-adapter', 'examples']
    .flatMap((folder) => filesBelow(folder, /\/src\/[^/]+\/resources\/application[^/]*\.ya?ml$/));

/** The scalar settings of a YAML file, by their dotted paths; enough for the block style of these files. */
function settingsOf(file) {
    const parents = [];
    return read(file).split('\n').flatMap((line) => {
        const setting = line.match(/^(\s*)([\w.-]+):\s*(.*?)\s*(#.*)?$/);
        if (!setting || line.trimStart().startsWith('#')) {
            return [];
        }
        const [, indent, key, value] = setting;
        while (parents.length && parents.at(-1).indent >= indent.length) {
            parents.pop();
        }
        parents.push({ indent: indent.length, key });
        return value ? [{ path: parents.map((parent) => parent.key).join('.'), value: value.replace(/^(["'])(.*)\1$/, '$2') }] : [];
    });
}

test('the guard reads the settings of every MFA\'s configuration', () => {
    const settings = settingsOf('mfe-adapter/reference-app/src/main/resources/application.yml');
    assert.ok(settings.some(({ path: setting, value }) => setting === 'mfe-adapter.security.login.enabled' && value === 'true'));
    assert.ok(MFA_CONFIGURATION.some((file) => file.startsWith('mfe-adapter/reference-app/src/testComponent/')));
    assert.ok(MFA_CONFIGURATION.some((file) => file.startsWith('examples/mfa-example-security/mfa/')));
});

test('no MFA repeats a default of the framework', () => {
    const repeats = MFA_CONFIGURATION.flatMap((file) => settingsOf(file)
        .filter(({ path: setting, value }) => FRAMEWORK_DEFAULTS[setting] === value)
        .map(({ path: setting }) => `${file}: ${setting}`));
    assert.deepEqual(repeats, []);
});
