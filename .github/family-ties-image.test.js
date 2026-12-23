// Run with: node --test .github/*.test.js
//
// CI builds Family Ties' image from the boot jar that Gradle built on the runner, from Gradle's cache, instead of
// compiling it inside Docker, where every run downloads Gradle and every dependency again (#135).
// Family Ties' Dockerfile, which compiles inside Docker, stays for the examples and for a developer without a JDK.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');

// The path that bootJar leaves its jar at under a fixed name, from family-ties
const DOCKER_JAR = 'app/build/docker/familyTies.jar';
const PREBUILT = 'family-ties/Dockerfile-prebuilt';
const E2E_COMPOSE = 'family-ties/app/src/testE2E/resources/docker-compose.e2e.yml';
const APP_BUILD = 'family-ties/app/build.gradle';
const SMOKE = 'blue-needle/scripts/run-smoke.mjs';

/** The text of a function-like block that starts at the first match of a pattern, up to its closing brace. */
function blockAt(text, start) {
    const from = text.search(start);
    assert.ok(from >= 0, `found ${start}`);
    let depth = 0;
    for (let index = text.indexOf('{', from); index < text.length; index++) {
        depth += text[index] === '{' ? 1 : text[index] === '}' ? -1 : 0;
        if (depth === 0) {
            return text.slice(from, index + 1);
        }
    }
    throw new Error(`${start} has no closing brace`);
}

test('the prebuilt Dockerfile copies the boot jar from its fixed name, so no plain jar or older jar can take its place', () => {
    const copies = read(PREBUILT).split('\n').filter((line) => /^COPY\s+(?!--from)/.test(line));
    assert.deepEqual(copies, [`COPY ${DOCKER_JAR} app.jar`]);
});

test('bootJar leaves a copy of its jar at the fixed name that the prebuilt Dockerfile copies', () => {
    const build = read(APP_BUILD);
    const task = blockAt(build, /tasks\.register\(\s*['"]dockerJar['"]/);
    assert.match(task, /from\s*\(?\s*tasks\.named\(\s*['"]bootJar['"]\s*\)/, 'copies what bootJar built');
    assert.match(task, /into\s*\(?\s*layout\.buildDirectory\.dir\(\s*['"]docker['"]\s*\)/, 'into build/docker');
    assert.match(task, new RegExp(`['"]${path.posix.basename(DOCKER_JAR).replace('.', '\\.')}['"]`), 'under the fixed name');
    assert.match(build, /tasks\.named\(\s*['"]bootJar['"]\s*\)\s*\{[^}]*finalizedBy\s*\(?\s*['"]dockerJar['"]/,
        'bootJar is finalized by dockerJar, so ./gradlew :app:bootJar leaves the fixed name too');
});

test('Family Ties\' end-to-end stack builds its image from the prebuilt Dockerfile', () => {
    assert.match(read(E2E_COMPOSE), /^ {2}family-ties-app:\n {4}build:\n {6}context: \S+\n {6}dockerfile: Dockerfile-prebuilt$/m);
});

test('testE2E builds the boot jar before it starts the end-to-end stack', () => {
    const composeUp = blockAt(read(APP_BUILD), /tasks\.named\(\s*['"]e2eComposeUp['"]\s*\)\.configure/);
    assert.match(composeUp, /dependsOn\s*\(?[^\n]*tasks\.named\(\s*['"]bootJar['"]\s*\)/);
});

test('Blue Needle\'s real smoke test builds Family Ties\' boot jar, then its stack from the prebuilt image', () => {
    const real = blockAt(read(SMOKE), /^ {2}real:\s*\{/m);
    const bootJar = real.search(/run\(\s*'\.\.\/family-ties\/gradlew',\s*\[\s*'-p',\s*'\.\.\/family-ties',\s*':app:bootJar'/);
    const composeUp = real.search(/'docker-compose\.prebuilt\.yml'[\s\S]*?'up'|\.\.\/family-ties\/docker-compose\.prebuilt\.yml',\s*'up'/);
    assert.ok(bootJar >= 0, 'runs ./gradlew :app:bootJar in family-ties');
    assert.ok(composeUp > bootJar, 'starts family-ties/docker-compose.prebuilt.yml after the jar is built');
    assert.doesNotMatch(real, /\.\.\/family-ties\/docker-compose\.yml/, 'never builds the image that compiles inside Docker');
});
