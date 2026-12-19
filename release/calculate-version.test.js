// Run with: node --test release/*.test.js
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const { outcome, main } = require('./calculate-version');

// What semantic-release prints, in the cases the release workflows meet.
const foundSeed = '[semantic-release] › ℹ  Found git tag mfe-adapter-v0.0.0 associated with version 0.0.0 on branch main\n';
const foundRelease = '[semantic-release] › ℹ  Found git tag mfe-adapter-v0.4.2 associated with version 0.4.2 on branch main\n';
const nextRelease = '[semantic-release] › ℹ  The next release version is 0.0.1\n';
const noRelevantChanges = '[semantic-release] › ℹ  There are no relevant changes, so no new version is released.\n';
const noPermission = '[semantic-release] › ✘  EGITNOPERMISSION Cannot push to the Git repository.\n'
    + 'SemanticReleaseError: Cannot push to the Git repository.\n';
const noTokenOutput = '[semantic-release] › ✘  ENOGHTOKEN No GitHub token specified.\n';

test('a next version is released when semantic-release names one', () => {
    assert.deepEqual(outcome({ exitCode: 0, output: foundSeed + nextRelease }),
        { failed: false, currentVersion: '0.0.0', nextVersion: '0.0.1', nextVersionEmpty: false });
});

test('nothing is released when semantic-release finds no relevant changes, and the current version stands in', () => {
    assert.deepEqual(outcome({ exitCode: 0, output: foundRelease + noRelevantChanges }),
        { failed: false, currentVersion: '0.4.2', nextVersion: '0.4.2', nextVersionEmpty: true });
});

test('a failure of semantic-release is a failure, never "nothing to release"', () => {
    for (const output of [noPermission, noTokenOutput, foundSeed + noPermission]) {
        const result = outcome({ exitCode: 1, output });
        assert.equal(result.failed, true, output);
        assert.equal(result.nextVersion, undefined);
    }
});

test('a failure is a failure even when the output names a next version', () => {
    assert.equal(outcome({ exitCode: 1, output: foundSeed + nextRelease + noPermission }).failed, true);
});

test('without a tag in the output, the current version comes from the project\'s latest tag', () => {
    assert.equal(outcome({ exitCode: 0, output: noRelevantChanges, latestTag: 'mfe-adapter-v0.3.0', tagPrefix: 'mfe-adapter-v' }).currentVersion, '0.3.0');
});

test('without any tag, the current version is 0.0.0', () => {
    assert.equal(outcome({ exitCode: 0, output: noRelevantChanges, latestTag: '', tagPrefix: 'mfe-adapter-v' }).currentVersion, '0.0.0');
});

/** Runs main() with a semantic-release that answers as given, and collects what it writes. */
function run(answer, options = {}) {
    const outputs = [];
    const logged = [];
    const exitCode = main({
        tagFormat: 'mfe-adapter-v${version}',
        debug: false,
        runSemanticRelease: () => answer,
        latestTag: () => '',
        writeOutput: (name, value) => outputs.push(`${name}=${value}`),
        log: (line) => logged.push(line),
        ...options,
    });
    return { exitCode, outputs, logged: logged.join('\n') };
}

test('the step writes the next version for the jobs that build and release', () => {
    const { exitCode, outputs } = run({ status: 0, output: foundSeed + nextRelease });

    assert.equal(exitCode, 0);
    assert.deepEqual(outputs, ['next_version_empty=false', 'next_version=0.0.1']);
});

test('the step writes that nothing is released, and succeeds', () => {
    const { exitCode, outputs } = run({ status: 0, output: foundRelease + noRelevantChanges });

    assert.equal(exitCode, 0);
    assert.deepEqual(outputs, ['next_version_empty=true', 'next_version=0.4.2']);
});

test('the step fails when semantic-release fails, writes nothing, and shows semantic-release\'s output', () => {
    const { exitCode, outputs, logged } = run({ status: 1, output: noPermission });

    assert.equal(exitCode, 1);
    assert.deepEqual(outputs, []);
    assert.match(logged, /EGITNOPERMISSION Cannot push to the Git repository/);
    assert.match(logged, /::error title=semantic-release failed::/);
});

test('the step fails when semantic-release cannot be started', () => {
    const { exitCode, outputs } = run({ status: null, output: '', error: new Error('spawn npx ENOENT') });

    assert.equal(exitCode, 1);
    assert.deepEqual(outputs, []);
});

test('the calculate workflow decides through this script, and no longer ignores semantic-release\'s exit code', () => {
    const workflow = fs.readFileSync(path.join(__dirname, '..', '.github', 'workflows', 'semantic-version-calculate.yml'), 'utf8');

    assert.ok(workflow.includes('node "${GITHUB_WORKSPACE}/release/calculate-version.js"'));
    assert.doesNotMatch(workflow, /semantic-release --dry-run[^\n]*\|\| true/);
});
