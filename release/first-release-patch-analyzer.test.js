// Run with: node --test release/*.test.js
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { analyzeCommits } = require('./first-release-patch-analyzer');

/**
 * A repository with a project in "project/", a commit inside it and one outside it, and a commit
 * analyzer installed in the project that answers with the type it is given and records what it saw.
 */
function repository(answer) {
    const root = fs.realpathSync(fs.mkdtempSync(path.join(os.tmpdir(), 'first-release-patch-analyzer-')));
    const git = (...args) => execFileSync('git', args, { cwd: root }).toString().trim();
    git('init', '-q');
    git('config', 'user.email', 'test@example.com');
    git('config', 'user.name', 'Test');
    git('config', 'commit.gpgsign', 'false');
    const commit = (message, file) => {
        fs.mkdirSync(path.dirname(path.join(root, file)), { recursive: true });
        fs.appendFileSync(path.join(root, file), `${message}\n`);
        git('add', '-A');
        git('commit', '-q', '-m', message);
        return { hash: git('rev-parse', 'HEAD'), message };
    };
    const commits = [
        commit('feat!: the project', 'project/a.js'),
        commit('feat: another project', 'other/b.js'),
    ];
    const project = path.join(root, 'project');
    const analyzer = path.join(project, 'node_modules', '@semantic-release', 'commit-analyzer');
    fs.mkdirSync(analyzer, { recursive: true });
    fs.writeFileSync(path.join(analyzer, 'package.json'), '{"name":"@semantic-release/commit-analyzer","main":"index.js"}');
    fs.writeFileSync(path.join(analyzer, 'index.js'),
        `module.exports = { analyzeCommits: async (config, context) => { global.seen = { config, context }; return ${JSON.stringify(answer)}; } };`);
    return { project, commits };
}

/** Runs the analyzer in the project's directory, as semantic-release does. */
async function analyzeIn(project, config, context) {
    const before = process.cwd();
    process.chdir(project);
    try {
        global.seen = undefined;
        return await analyzeCommits(config, { cwd: project, ...context });
    } finally {
        process.chdir(before);
    }
}

test('without a release before it, the first release is a patch, so it is 0.0.1 from the seed tag', async () => {
    const { project, commits } = repository('major');

    assert.equal(await analyzeIn(project, {}, { commits }), 'patch');
    assert.equal(await analyzeIn(project, {}, { commits, lastRelease: {} }), 'patch');
    assert.equal(global.seen, undefined, 'the commits are not analysed for the first release');
});

test('after the 0.0.0 seed tag, the first release is a patch, whatever the commits say', async () => {
    const { project, commits } = repository('major');

    assert.equal(await analyzeIn(project, {}, { commits, lastRelease: { version: '0.0.0' } }), 'patch');
    assert.equal(global.seen, undefined);
});

test('after the first release, only the project\'s own commits are analysed', async () => {
    const { project, commits } = repository('minor');

    assert.equal(await analyzeIn(project, { preset: 'angular' }, { commits, lastRelease: { version: '0.0.1' } }), 'minor');
    assert.deepEqual(global.seen.config, { preset: 'angular' });
    assert.deepEqual(global.seen.context.commits.map((c) => c.message), ['feat!: the project']);
});

test('before 1.0.0 a breaking change releases a minor version, from 1.0.0 on a major one', async () => {
    const { project, commits } = repository('major');

    assert.equal(await analyzeIn(project, {}, { commits, lastRelease: { version: '0.3.2' } }), 'minor');
    assert.equal(await analyzeIn(project, {}, { commits, lastRelease: { version: '1.0.0' } }), 'major');
});
