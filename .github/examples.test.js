// Run with: node --test .github/*.test.js
//
// The examples are references (#33): each one builds the same stack every time, a build that fails
// says so, and each carries its own names. Family Ties' Dockerfiles count too: every example builds
// its microservice from them.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');
const SKIPPED = new Set(['node_modules', 'build', 'dist', '.gradle', '.angular']);

/** The files below a folder of the repository whose name matches, as paths from the repository's root. */
function filesBelow(folder, name) {
    return fs.readdirSync(path.join(root, folder), { withFileTypes: true }).flatMap((entry) => {
        const file = `${folder}/${entry.name}`;
        if (entry.isDirectory()) {
            return SKIPPED.has(entry.name) ? [] : filesBelow(file, name);
        }
        return name.test(entry.name) ? [file] : [];
    });
}

const EXAMPLES = fs.readdirSync(path.join(root, 'examples'), { withFileTypes: true })
    .filter((entry) => entry.isDirectory())
    .map((entry) => entry.name);
const DOCKERFILES = [
    ...filesBelow('examples', /^Dockerfile/),
    'family-ties/Dockerfile',
    'family-ties/Dockerfile-prebuilt',
];
const COMPOSE_FILES = filesBelow('examples', /^docker-compose.*\.ya?ml$/);

// A full version, such as 26.4.0-alpine3.22, and the digest of the image that tag named when it was pinned
const PINNED = /^[^\s:@]+:[^\s@]*\d+\.\d+[^\s@]*@sha256:[0-9a-f]{64}$/;

/** The images a Dockerfile builds from, without its own stages. */
function baseImages(dockerfile) {
    const stages = new Set();
    return read(dockerfile).split('\n').flatMap((line) => {
        const from = line.match(/^FROM\s+(?:--platform=\S+\s+)?(\S+)(?:\s+AS\s+(\S+))?/i);
        if (!from) {
            return [];
        }
        if (from[2]) {
            stages.add(from[2]);
        }
        return stages.has(from[1]) && from[1] !== from[2] ? [] : [from[1]];
    });
}

/** The services of a compose file, each as its name and its text. */
function services(composeFile) {
    const text = read(composeFile);
    const start = text.search(/^services:\s*$/m);
    const body = text.slice(start).split('\n').slice(1);
    const end = body.findIndex((line) => /^\S/.test(line));
    const lines = end < 0 ? body : body.slice(0, end);
    const found = [];
    for (const line of lines) {
        const service = line.match(/^ {2}([\w.-]+):\s*$/);
        if (service) {
            found.push({ name: service[1], text: '' });
        } else if (found.length > 0) {
            found[found.length - 1].text += `${line}\n`;
        }
    }
    return found;
}

const pulledImages = (composeFile) => services(composeFile)
    .filter((service) => !/^ {4}build:/m.test(service.text))
    .flatMap((service) => {
        const image = service.text.match(/^ {4}image:\s*(\S+)/m);
        return image ? [{ where: `${composeFile} ${service.name}`, image: image[1] }] : [];
    });

/** The name an example's MFE carries: vanilla-mfa's is vanilla-mfe, mfa-example-security's security-mfe. */
const mfeName = (example) => `${example.replace(/^mfa-example-/, '').replace(/-mfa$/, '')}-mfe`;
const EXAMPLE_MFES = EXAMPLES.filter((example) => fs.existsSync(path.join(root, 'examples', example, 'mfe')));

test('the guard sees every example, its Dockerfiles and its compose files', () => {
    assert.ok(EXAMPLES.length >= 6, EXAMPLES.join(', '));
    assert.equal(EXAMPLE_MFES.length, EXAMPLES.length);
    assert.ok(DOCKERFILES.length >= 20, DOCKERFILES.join(', '));
    assert.ok(COMPOSE_FILES.length >= 12, COMPOSE_FILES.join(', '));
});

test('no build step of an example hides that it failed', () => {
    const hiding = [...DOCKERFILES, ...COMPOSE_FILES].filter((file) => /\|\|\s*true\b/.test(read(file)));
    assert.deepEqual(hiding, []);
});

// A Dockerfile that builds with Gradle, and the project folder whose gradle.properties holds the version
const GRADLE_BUILDS = DOCKERFILES
    .filter((file) => !path.basename(file).endsWith('-prebuilt') && /\.\/gradlew\b/.test(read(file)))
    .map((file) => ({ file, project: path.dirname(file) }));

test('a Gradle build in Docker gets the version from gradle.properties, which names the jar', () => {
    assert.ok(GRADLE_BUILDS.length >= 8, GRADLE_BUILDS.map(({ file }) => file).join(', '));
    const withoutVersion = GRADLE_BUILDS
        .filter(({ project }) => fs.existsSync(path.join(root, project, 'gradle.properties')))
        .filter(({ file }) => !/^COPY\b.*\bgradle\.properties\b/m.test(read(file)))
        .map(({ file }) => file);
    assert.deepEqual(withoutVersion, []);
});

test('an image gets the jar its builder made, or its build fails', () => {
    // COPY with a wildcard that matches nothing copies nothing, and the image starts without a jar
    const byWildcard = DOCKERFILES.filter((file) => /^COPY\s+--from=\S+\s+\S*\*/m.test(read(file)));
    assert.deepEqual(byWildcard, []);
});

test('every image an example builds from is pinned to a version and its digest', () => {
    const unpinned = DOCKERFILES.flatMap((file) => baseImages(file)
        .filter((image) => !PINNED.test(image))
        .map((image) => `${file}: ${image}`));
    assert.deepEqual(unpinned, []);
});

test('every image an example pulls is pinned to a version and its digest', () => {
    const unpinned = COMPOSE_FILES.flatMap(pulledImages)
        .filter(({ image }) => !PINNED.test(image))
        .map(({ where, image }) => `${where}: ${image}`);
    assert.deepEqual(unpinned, []);
});

test('an example installs its dependencies from the lock file, when its image is built', () => {
    const installing = [...DOCKERFILES, ...COMPOSE_FILES].filter((file) => /\bnpm (install|i)\b/.test(read(file)));
    assert.deepEqual(installing, []);
});

test('every example serves its MFE from an image built from the MFE folder', () => {
    const notBuilt = COMPOSE_FILES
        .filter((file) => !file.endsWith('.local.yml'))
        .flatMap((file) => services(file)
            .filter((service) => service.name === 'mfe')
            .filter((service) => !/^ {4}build:\n {6}context: \.\/mfe$/m.test(service.text))
            .map(() => file));
    assert.deepEqual(notBuilt, []);
});

test('every example names its MFE after itself', () => {
    const misnamed = EXAMPLE_MFES.flatMap((example) => {
        const folder = `examples/${example}/mfe`;
        const name = mfeName(example);
        const lock = JSON.parse(read(`${folder}/package-lock.json`));
        const names = [
            ['package.json', JSON.parse(read(`${folder}/package.json`)).name],
            ['package-lock.json', lock.name],
            ['package-lock.json packages[""]', lock.packages[''].name],
            ['angular.json projects', Object.keys(JSON.parse(read(`${folder}/angular.json`)).projects).join(', ')],
            ...filesBelow(folder, /^Dockerfile/).flatMap((file) => [...read(file).matchAll(/dist\/([^/\s]+)\/browser/g)]
                .map((copied) => [path.basename(file), copied[1]])),
        ];
        return names.filter(([, value]) => value !== name).map(([where, value]) => `${folder} ${where}: ${value}`);
    });
    assert.deepEqual(misnamed, []);
});

test('an example MFE builds the Angular project it is named after', () => {
    const otherTargets = EXAMPLE_MFES.flatMap((example) => {
        const file = `examples/${example}/mfe/angular.json`;
        return [...read(file).matchAll(/"(?:buildTarget|browserTarget)":\s*"([^:"]+):/g)]
            .filter((target) => target[1] !== mfeName(example))
            .map((target) => `${file}: ${target[1]}`);
    });
    assert.deepEqual(otherTargets, []);
});
