// Run with: node --test .github/*.test.js
//
// The framework is a library of its own, separate from the book (#37): its coordinates are com.arc-e-tect:mfe-adapter,
// the reversed domain that Maven Central can verify, and its code, the reference app's and each example's sit in a
// package of their own below com.arc_e_tect.mfa, the Java spelling of that domain.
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

const GROUP = 'com.arc-e-tect';

// Every Gradle project of the framework, with the package its Java code sits in
const PROJECTS = [
    { dir: 'mfe-adapter', pkg: 'com.arc_e_tect.mfa.framework' },
    { dir: 'mfe-adapter/reference-app', pkg: 'com.arc_e_tect.mfa.referenceapp' },
    { dir: 'examples/mfa-example-contract-drift/mfa', pkg: 'com.arc_e_tect.mfa.examples.contractdrift' },
    { dir: 'examples/mfa-example-payload-shaping/mfa', pkg: 'com.arc_e_tect.mfa.examples.payloadshaping' },
    { dir: 'examples/mfa-example-resilience/mfa', pkg: 'com.arc_e_tect.mfa.examples.resilience' },
    { dir: 'examples/mfa-example-route-mapping/mfa', pkg: 'com.arc_e_tect.mfa.examples.routemapping' },
    { dir: 'examples/mfa-example-security/mfa', pkg: 'com.arc_e_tect.mfa.examples.security' },
    { dir: 'examples/mfa-example-security/gateway', pkg: 'com.arc_e_tect.mfa.examples.security.gateway' },
    { dir: 'examples/vanilla-mfa/mfa', pkg: 'com.arc_e_tect.mfa.examples.vanilla' },
];

// A project's Java sources, without those of the projects nested in it (the reference app in the framework)
const javaSourcesOf = ({ dir }) => filesBelow(dir, /\/src\/[^/]+\/java\/.+\.java$/)
    .filter((file) => !PROJECTS.some((other) => other.dir !== dir && other.dir.startsWith(`${dir}/`) && file.startsWith(`${other.dir}/`)));
const packageOf = (file) => (read(file).match(/^package\s+([\w.]+)\s*;/m) || [])[1];

test('the guard sees every Gradle project of the framework, the reference app and the examples', () => {
    const builds = ['mfe-adapter', 'examples'].flatMap((folder) => filesBelow(folder, /\/build\.gradle$/)).map(path.dirname);
    assert.deepEqual([...builds].sort(), PROJECTS.map(({ dir }) => dir).sort());
    for (const project of PROJECTS) {
        assert.ok(javaSourcesOf(project).length > 0, project.dir);
    }
});

test(`every project of the framework, the reference app and the examples has the group ${GROUP}`, () => {
    const groups = PROJECTS.map(({ dir }) => ({ dir, group: (read(`${dir}/build.gradle`).match(/^group\s*=\s*'([^']*)'/m) || [])[1] }));
    assert.deepEqual(groups.filter(({ group }) => group !== GROUP), []);
});

test(`every example depends on the framework as ${GROUP}:mfe-adapter`, () => {
    const examples = PROJECTS.filter(({ dir }) => dir.endsWith('/mfa') && dir.startsWith('examples/'));
    const without = examples.filter(({ dir }) => !read(`${dir}/build.gradle`).includes(`implementation '${GROUP}:mfe-adapter'`));
    assert.deepEqual(without.map(({ dir }) => dir), []);
});

test('the Java code of every project sits in that project\'s own package', () => {
    const misplaced = PROJECTS.flatMap((project) => javaSourcesOf(project)
        .map((file) => ({ file, pkg: packageOf(file) }))
        .filter(({ pkg }) => pkg !== project.pkg && !pkg?.startsWith(`${project.pkg}.`)));
    assert.deepEqual(misplaced, []);
});

test('nothing outside the change logs names the old coordinates or packages', () => {
    const OLD = /com\.arctect|com[./]arc_e_tect[./](book[./]sedr[./](mfeadapter|referencemfa)|examples[./](mfeadapter|gateway))/;
    // Every text file, whatever its extension, such as META-INF/spring.factories; a binary file holds a NUL byte
    const files = ['mfe-adapter', 'examples', '.github', 'release']
        .flatMap((folder) => filesBelow(folder, /./))
        .concat(['README.adoc', 'CONTRIBUTING.md', 'AGENTS.md', 'CLAUDE.md'].filter((file) => fs.existsSync(path.join(root, file))))
        .filter((file) => !file.endsWith('CHANGELOG.md') && file !== '.github/naming.test.js')
        .filter((file) => !fs.readFileSync(path.join(root, file)).includes(0));
    assert.ok(files.includes('mfe-adapter/src/main/resources/META-INF/spring.factories'));
    assert.deepEqual(files.filter((file) => OLD.test(read(file))), []);
});
