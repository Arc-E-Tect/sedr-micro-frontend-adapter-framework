// Run with: node --test .github/*.test.js
//
// How CI runs the mutation gates (decisions 10 and 12 on #26): PIT analyses incrementally, from a
// history that main's builds keep in the Actions cache and that pull requests start from; a weekly
// run starts without one and analyses every mutant. The reference app's gate runs in a job of its
// own, so that each job fits its time limit even when it analyses every mutant.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');

const build = read('.github/workflows/build.yml');
// Outside build/: Gradle deletes a file in build/ that it didn't write itself, as a stale output, and so
// it deleted the history that a fresh checkout restored from the cache
const FRAMEWORK_HISTORY = 'mfe-adapter/.pitest-history';
const REFERENCE_APP_HISTORY = 'mfe-adapter/reference-app/.pitest-history';

/** The steps of a job of the build workflow, each as its text, by the job's id; none for a job it hasn't. */
function steps(job) {
    const start = build.indexOf(`\n  ${job}:\n`);
    if (start < 0) {
        return [];
    }
    const next = build.slice(start + 1).search(/\n {2}[A-Za-z-]+:\n/);
    const text = next < 0 ? build.slice(start) : build.slice(start, start + 1 + next);
    return text.split(/\n {6}- name: /).slice(1);
}

const gradleCheck = steps('Gradle-Check');
const referenceAppGate = steps('Reference-App-Mutation-Gate');
const step = (job, action) => job.find((text) => new RegExp(`uses: ${action}@[0-9a-f]{40}`).test(text));
const named = (job, name) => job.findIndex((text) => text.startsWith(`${name}\n`));

test('the build workflow also runs once a week, without a history, so that PIT analyses every mutant', () => {
    assert.match(build, /\n {2}schedule:\n {4}- cron: '[^']+'/);
});

test("the framework's check restores its PIT history, except in the weekly run", () => {
    const restore = step(gradleCheck, 'actions/cache/restore');
    assert.ok(restore, 'no step restores the history');
    assert.match(restore, /if: matrix\.project == 'mfe-adapter' && github\.event_name != 'schedule'/);
    assert.ok(restore.includes(`path: ${FRAMEWORK_HISTORY}\n`), `the step doesn't restore ${FRAMEWORK_HISTORY}`);
    assert.match(restore, /restore-keys: pitest-history-framework-\n/);
    assert.ok(gradleCheck.indexOf(restore) < named(gradleCheck, 'Check'), 'the history is restored after the check');
});

test("only main's builds save the framework's PIT history, so that pull requests start from main's", () => {
    const save = step(gradleCheck, 'actions/cache/save');
    assert.ok(save, 'no step saves the history');
    assert.match(save, /if: matrix\.project == 'mfe-adapter' && github\.event_name != 'pull_request' && success\(\)/);
    assert.ok(save.includes(`path: ${FRAMEWORK_HISTORY}\n`), `the step doesn't save ${FRAMEWORK_HISTORY}`);
    assert.match(save, /key: pitest-history-framework-\$\{\{ github\.run_id \}\}/);
});

test("the framework's check leaves the reference app's mutation gate to a job of its own", () => {
    assert.match(gradleCheck[named(gradleCheck, 'Check')],
        /run: \.\/gradlew check\$\{\{ matrix\.project == 'mfe-adapter' && ' -x :reference-app:pitest' \|\| '' \}\}\n/);
});

test("the reference app's mutation gate runs in a job of its own, within the usual time limit", () => {
    const start = build.indexOf('\n  Reference-App-Mutation-Gate:\n');
    assert.ok(start >= 0, 'the build workflow has no job Reference-App-Mutation-Gate');
    const header = build.slice(start, build.indexOf('\n    steps:\n', start));
    const minutes = Number(/timeout-minutes: (\d+)/.exec(header)[1]);
    assert.ok(minutes <= 60, `the job may run for ${minutes} minutes`);

    const gate = referenceAppGate[named(referenceAppGate, 'Mutation gate')];
    assert.ok(gate, 'the job has no step named Mutation gate');
    assert.match(gate, /working-directory: mfe-adapter\n/);
    assert.match(gate, /run: \.\/gradlew :reference-app:pitest\n/);

    const restore = step(referenceAppGate, 'actions/cache/restore');
    assert.ok(restore, 'the job restores no history');
    assert.match(restore, /if: github\.event_name != 'schedule'\n/);
    assert.ok(restore.includes(`path: ${REFERENCE_APP_HISTORY}\n`), `the job doesn't restore ${REFERENCE_APP_HISTORY}`);
    assert.match(restore, /restore-keys: pitest-history-reference-app-\n/);
    assert.ok(referenceAppGate.indexOf(restore) < referenceAppGate.indexOf(gate), 'the history is restored after the gate');

    const save = step(referenceAppGate, 'actions/cache/save');
    assert.ok(save, 'the job saves no history');
    assert.match(save, /if: github\.event_name != 'pull_request' && success\(\)\n/);
    assert.ok(save.includes(`path: ${REFERENCE_APP_HISTORY}\n`), `the job doesn't save ${REFERENCE_APP_HISTORY}`);
    assert.match(save, /key: pitest-history-reference-app-\$\{\{ github\.run_id \}\}/);
});

test("the build result also waits for the reference app's mutation gate", () => {
    const start = build.indexOf('\n  Build-Result:\n');
    const needs = build.slice(start, build.indexOf('\n    if:', start));
    assert.match(needs, /\n {6}- Reference-App-Mutation-Gate\n/);
});

test('the repository-scripts job also runs these tests', () => {
    assert.ok(steps('Repository-Scripts').length > 0, 'the build workflow has no job Repository-Scripts');
    assert.ok(steps('Repository-Scripts').some((text) => text.includes('.github/*.test.js')));
});

const GATED_BUILDS = [
    'mfe-adapter/build.gradle',
    'mfe-adapter/reference-app/build.gradle',
    'family-ties/app/build.gradle',
    'examples/mfa-example-payload-shaping/mfa/build.gradle',
    'examples/mfa-example-route-mapping/mfa/build.gradle',
    'examples/mfa-example-security/mfa/build.gradle',
    'examples/mfa-example-security/gateway/build.gradle',
    'examples/mfa-example-resilience/mfa/build.gradle',
    'examples/mfa-example-contract-drift/mfa/build.gradle',
];

for (const script of GATED_BUILDS) {
    test(`${script} lets PIT read and write its history in .pitest-history, outside build/`, () => {
        const gradle = read(script);
        const location = "layout.projectDirectory.file('.pitest-history/history.bin')";
        assert.ok(gradle.includes(`historyInputLocation = ${location}`), `${script} reads no history`);
        assert.ok(gradle.includes(`historyOutputLocation = ${location}`), `${script} writes no history`);
        assert.doesNotMatch(gradle, /layout\.buildDirectory\.file\('pitest-history/);
    });

    test(`${script} leaves PIT's history to PIT: a Delete task targeting it makes Gradle delete it as a stale output`, () => {
        assert.doesNotMatch(read(script), /delete\(?\s*['"]\.pitest-history/);
    });
}

test("git ignores PIT's history", () => {
    assert.match(read('.gitignore'), /^\.pitest-history\/$/m);
});
