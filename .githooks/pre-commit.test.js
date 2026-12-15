// Run with: node --test .githooks/*.test.js
const { test } = require('node:test');
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const hook = path.join(__dirname, 'pre-commit');

/** Runs the pre-commit hook in a new repository in which the given files are staged. */
function commitWith(files) {
    const repo = fs.realpathSync(fs.mkdtempSync(path.join(os.tmpdir(), 'pre-commit-')));
    spawnSync('git', ['init', '--quiet'], { cwd: repo });
    for (const [name, content] of Object.entries(files)) {
        fs.mkdirSync(path.dirname(path.join(repo, name)), { recursive: true });
        fs.writeFileSync(path.join(repo, name), content);
    }
    spawnSync('git', ['add', '--all'], { cwd: repo });
    const result = spawnSync('bash', [hook], { cwd: repo, encoding: 'utf8' });
    return { accepted: result.status === 0, messages: result.stderr };
}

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
