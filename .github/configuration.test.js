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
