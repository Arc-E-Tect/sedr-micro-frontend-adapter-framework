// Run with: node --test .github/*.test.js
//
// A consumer builds the framework from source through a Gradle composite build, as every example's Dockerfile does
// (#164): the framework's build configures without its own gradle.properties, and the examples' images copy that file,
// so that the framework's jar in them carries the released version.
// Needs Java and network access for Gradle, as the Build workflow's job that runs these tests provides.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawnSync } = require('node:child_process');

const root = path.join(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');

const EXAMPLE_MFAS = fs.readdirSync(path.join(root, 'examples'))
    .filter((example) => fs.existsSync(path.join(root, 'examples', example, 'mfa', 'Dockerfile')))
    .map((example) => `examples/${example}/mfa`);
// The example that the others derive from: its image's first stage stands for theirs
const BASE = 'examples/vanilla-mfa/mfa';

/** The COPY instructions of a Dockerfile's build stage before it first runs Gradle, and the folder it runs Gradle in. */
function stageBeforeGradle(dockerfile) {
    const copies = [];
    let workdir = '/';
    for (const line of read(dockerfile).split('\n')) {
        const instruction = line.trim();
        if (/^RUN\b.*\.\/gradlew\b/.test(instruction)) {
            return { copies, workdir };
        }
        const workdirMatch = instruction.match(/^WORKDIR\s+(\S+)/);
        if (workdirMatch) {
            workdir = path.posix.resolve(workdir, workdirMatch[1]);
        }
        const copyMatch = instruction.match(/^COPY\s+(?!--from)(.+)$/);
        if (copyMatch) {
            const parts = copyMatch[1].split(/\s+/);
            const destination = parts.at(-1);
            // A destination that ends in a slash is a folder; resolve() would drop the slash
            copies.push({ sources: parts.slice(0, -1), destination: path.posix.resolve(workdir, destination), folder: destination.endsWith('/') });
        }
    }
    throw new Error(`${dockerfile} never runs Gradle`);
}

/** Copies a build stage's sources from the repository into a folder, as docker build copies them into the image. */
function copyStageInto(folder, { copies }) {
    for (const { sources, destination, folder: intoFolder } of copies) {
        for (const source of sources) {
            // docker build copies a folder's contents, and a file into a destination folder under its own name
            const isFolder = fs.statSync(path.join(root, source)).isDirectory();
            const target = !isFolder && (intoFolder || sources.length > 1)
                ? path.join(folder, destination, path.basename(source))
                : path.join(folder, destination);
            fs.cpSync(path.join(root, source), target, { recursive: true });
        }
    }
}

const frameworkFilesOf = (dockerfile) => stageBeforeGradle(dockerfile).copies
    .flatMap(({ sources }) => sources.filter((source) => source.startsWith('mfe-adapter/')))
    .sort();

test('the guard sees every example\'s Dockerfile, and they copy the same framework files before they run Gradle', () => {
    assert.equal(EXAMPLE_MFAS.length, 6);
    assert.ok(EXAMPLE_MFAS.includes(BASE));
    const base = frameworkFilesOf(`${BASE}/Dockerfile`);
    assert.ok(base.includes('mfe-adapter/build.gradle'));
    for (const mfa of EXAMPLE_MFAS) {
        assert.deepEqual(frameworkFilesOf(`${mfa}/Dockerfile`), base, mfa);
    }
});

test('every example\'s Dockerfile copies the framework\'s gradle.properties, so that its jar carries the released version', () => {
    const without = EXAMPLE_MFAS.filter((mfa) => !frameworkFilesOf(`${mfa}/Dockerfile`).includes('mfe-adapter/gradle.properties'));
    assert.deepEqual(without, []);
});

test('the framework\'s build configures without its gradle.properties, as a consumer\'s build from source does', { timeout: 600_000 }, () => {
    const folder = fs.mkdtempSync(path.join(os.tmpdir(), 'framework-build-'));
    try {
        const stage = stageBeforeGradle(`${BASE}/Dockerfile`);
        copyStageInto(folder, stage);
        fs.rmSync(path.join(folder, 'workspace', 'mfe-adapter', 'gradle.properties'), { force: true });
        assert.ok(fs.existsSync(path.join(folder, 'workspace', 'mfe-adapter', 'build.gradle')));

        const gradle = spawnSync('./gradlew', ['dependencies', '--no-daemon', '--quiet'],
            { cwd: path.join(folder, stage.workdir), encoding: 'utf8' });
        assert.equal(gradle.status, 0, `${gradle.error ?? ''}${gradle.stdout.slice(-2000)}${gradle.stderr.slice(-4000)}`);
    } finally {
        fs.rmSync(folder, { recursive: true, force: true });
    }
});
