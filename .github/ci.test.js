// Run with: node --test .github/*.test.js
//
// How CI runs the mutation gates (decision 10 on #26): PIT analyses incrementally, from a history
// that main's builds keep in the Actions cache and that pull requests start from; a weekly run
// starts without one and analyses every mutant.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');

const build = read('.github/workflows/build.yml');
const HISTORY = 'mfe-adapter/**/build/pitest-history';

/** The steps of a job of the build workflow, each as its text, by the job's id. */
function steps(job) {
    const start = build.indexOf(`\n  ${job}:\n`);
    assert.ok(start >= 0, `the build workflow has no job ${job}`);
    const next = build.slice(start + 1).search(/\n {2}[A-Za-z-]+:\n/);
    const text = next < 0 ? build.slice(start) : build.slice(start, start + 1 + next);
    return text.split(/\n {6}- name: /).slice(1);
}

const gradleCheck = steps('Gradle-Check');
const step = (action) => gradleCheck.find((text) => new RegExp(`uses: ${action}@[0-9a-f]{40}`).test(text));

test('the build workflow also runs once a week, without a history, so that PIT analyses every mutant', () => {
    assert.match(build, /\n {2}schedule:\n {4}- cron: '[^']+'/);
});

test("the framework's check restores PIT's history, except in the weekly run", () => {
    const restore = step('actions/cache/restore');
    assert.ok(restore, 'no step restores the history');
    assert.match(restore, /if: matrix\.project == 'mfe-adapter' && github\.event_name != 'schedule'/);
    assert.ok(restore.includes(`path: ${HISTORY}`), `the step doesn't restore ${HISTORY}`);
    assert.match(restore, /restore-keys: pitest-history-/);
    assert.ok(gradleCheck.indexOf(restore) < gradleCheck.findIndex((text) => text.startsWith('Check\n')),
        'the history is restored after the check');
});

test("only main's builds save PIT's history, so that pull requests start from main's", () => {
    const save = step('actions/cache/save');
    assert.ok(save, 'no step saves the history');
    assert.match(save, /if: matrix\.project == 'mfe-adapter' && github\.event_name != 'pull_request' && success\(\)/);
    assert.ok(save.includes(`path: ${HISTORY}`), `the step doesn't save ${HISTORY}`);
    assert.match(save, /key: pitest-history-\$\{\{ github\.run_id \}\}/);
});

test('the repository-scripts job also runs these tests', () => {
    assert.ok(steps('Repository-Scripts').some((text) => text.includes('.github/*.test.js')));
});

for (const script of ['mfe-adapter/build.gradle', 'mfe-adapter/reference-app/build.gradle']) {
    test(`${script} lets PIT read and write its history in build/pitest-history`, () => {
        const gradle = read(script);
        const location = "layout.buildDirectory.file('pitest-history/history.bin')";
        assert.ok(gradle.includes(`historyInputLocation = ${location}`), `${script} reads no history`);
        assert.ok(gradle.includes(`historyOutputLocation = ${location}`), `${script} writes no history`);
    });
}
