// Run with: node --test .githooks/*.test.js
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const hook = path.join(__dirname, 'pre-push');

/**
 * Runs the pre-push hook in a new repository, on its main branch, for a push to main of a commit that changes the
 * given files. A fake npx on the PATH records whether the hook calls it; GITHUB_TOKEN is not set.
 */
function pushToMainChanging(files) {
    const repo = fs.realpathSync(fs.mkdtempSync(path.join(os.tmpdir(), 'pre-push-')));
    const bin = fs.mkdtempSync(path.join(os.tmpdir(), 'pre-push-bin-'));
    const calls = path.join(bin, 'npx-calls');
    fs.writeFileSync(path.join(bin, 'npx'), `#!/usr/bin/env bash\necho "$@" >> "${calls}"\n`, { mode: 0o755 });
    const git = (...args) => spawnSync('git', args, { cwd: repo, encoding: 'utf8' }).stdout.trim();
    git('init', '--quiet', '--initial-branch=main');
    git('config', 'user.email', 'hook-test@example.invalid');
    git('config', 'user.name', 'Hook test');
    fs.writeFileSync(path.join(repo, 'README.md'), 'start\n');
    git('add', '--all');
    git('commit', '--quiet', '--no-verify', '-m', 'start');
    const before = git('rev-parse', 'HEAD');
    for (const [name, content] of Object.entries(files)) {
        fs.mkdirSync(path.dirname(path.join(repo, name)), { recursive: true });
        fs.writeFileSync(path.join(repo, name), content);
    }
    git('add', '--all');
    git('commit', '--quiet', '--no-verify', '-m', 'change');
    const after = git('rev-parse', 'HEAD');

    const env = { ...process.env, PATH: `${bin}${path.delimiter}${process.env.PATH}` };
    delete env.GITHUB_TOKEN;
    const result = spawnSync('bash', [hook, 'origin', 'https://example.invalid/repo.git'], {
        cwd: repo, encoding: 'utf8', env, input: `refs/heads/main ${after} refs/heads/main ${before}\n`,
    });
    return {
        accepted: result.status === 0,
        messages: result.stderr + result.stdout,
        npxCalled: fs.existsSync(calls),
    };
}

test('a push to main is accepted', () => {
    const { accepted, messages } = pushToMainChanging({ 'docs/notes.md': 'a note\n' });
    assert.equal(accepted, true, messages);
});

test('a push to main that changes a release configuration runs no semantic-release dry run, and needs no GITHUB_TOKEN (#118)', () => {
    // The release configurations are checked by release/release-setup.test.js and run by the release workflows
    const { accepted, messages, npxCalled } = pushToMainChanging({ 'family-ties/release.config.js': 'module.exports = {};\n' });
    assert.equal(accepted, true, messages);
    assert.equal(npxCalled, false);
    assert.doesNotMatch(messages, /semantic-release|GITHUB_TOKEN/);
});
