// Run with: node --test release/*.test.js
//
// Every released project is set up the same way, as in the other SEDR repositories: its own
// release cycle and semantic version, a tag of its own, release tooling in its own folder, and a
// release workflow that runs only for a change in its folder.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.join(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');
const exists = (file) => fs.existsSync(path.join(root, file));

/** The released projects: their folder, and the Gradle builds in it. */
const projects = [
    { dir: 'mfe-adapter', gradleBuilds: ['mfe-adapter'] },
    { dir: 'family-ties', gradleBuilds: ['family-ties'] },
    { dir: 'blue-needle', gradleBuilds: [] },
    { dir: 'examples/vanilla-mfa', gradleBuilds: ['examples/vanilla-mfa/mfa'] },
    { dir: 'examples/mfa-example-payload-shaping', gradleBuilds: ['examples/mfa-example-payload-shaping/mfa'] },
    { dir: 'examples/mfa-example-route-mapping', gradleBuilds: ['examples/mfa-example-route-mapping/mfa'] },
    { dir: 'examples/mfa-example-security', gradleBuilds: ['examples/mfa-example-security/mfa', 'examples/mfa-example-security/gateway'] },
    { dir: 'examples/mfa-example-resilience', gradleBuilds: ['examples/mfa-example-resilience/mfa'] },
    { dir: 'examples/mfa-example-contract-drift', gradleBuilds: ['examples/mfa-example-contract-drift/mfa'] },
];

const name = (project) => path.basename(project.dir);
const toRoot = (project) => project.dir.split('/').map(() => '..').join('/');

for (const project of projects) {
    test(`${name(project)} has a release configuration with a tag of its own`, () => {
        const file = `${project.dir}/release.config.js`;
        assert.ok(exists(file), `${file} is missing`);
        const config = require(path.join(root, file));

        assert.deepEqual(config.branches, ['main']);
        assert.equal(config.tagFormat, `${name(project)}-v\${version}`);
        const plugins = config.plugins.map((plugin) => (Array.isArray(plugin) ? plugin[0] : plugin));
        assert.deepEqual(plugins, [
            `${toRoot(project)}/release/first-release-patch-analyzer`,
            '@semantic-release/npm',
            `${toRoot(project)}/release/component-release-notes`,
            '@semantic-release/changelog',
            '@semantic-release/git',
            '@semantic-release/github',
        ]);
        const npm = config.plugins.find((plugin) => Array.isArray(plugin) && plugin[0] === '@semantic-release/npm');
        assert.equal(npm[1].npmPublish, false, 'nothing is published to a registry');
    });

    test(`${name(project)} installs its release tooling in its own folder`, () => {
        const file = `${project.dir}/package.json`;
        assert.ok(exists(file), `${file} is missing`);
        const manifest = JSON.parse(read(file));

        for (const dependency of ['semantic-release', '@semantic-release/commit-analyzer', '@semantic-release/release-notes-generator',
            '@semantic-release/changelog', '@semantic-release/git', '@semantic-release/github', '@semantic-release/npm']) {
            assert.ok(manifest.devDependencies && manifest.devDependencies[dependency], `${file} lacks ${dependency}`);
        }
        assert.equal(manifest.private, true);
        assert.ok(exists(`${project.dir}/package-lock.json`), `${project.dir}/package-lock.json is missing`);
    });

    test(`${name(project)}'s Gradle builds take their version from gradle.properties, 0.0.0 in git`, () => {
        for (const build of project.gradleBuilds) {
            const properties = `${build}/gradle.properties`;
            assert.ok(exists(properties), `${properties} is missing`);
            assert.match(read(properties), /^version\s*=\s*0\.0\.0$/m, `${properties} does not say version = 0.0.0`);
            for (const script of [`${build}/build.gradle`, `${build}/reference-app/build.gradle`].filter(exists)) {
                assert.doesNotMatch(read(script), /^\s*version\s*=/m, `${script} sets a version of its own`);
            }
        }
    });

    test(`${name(project)} has a release workflow that runs for a change in its folder`, () => {
        const file = `.github/workflows/${name(project)}-release.yml`;
        assert.ok(exists(file), `${file} is missing`);
        const workflow = read(file);

        assert.match(workflow, /^on:\n {2}push:\n {4}branches:\n {6}- main\n {4}paths:\n/m);
        assert.ok(workflow.includes(`      - '${project.dir}/**'`), `${file} does not run for ${project.dir}/**`);
        assert.ok(workflow.includes('uses: ./.github/workflows/semantic-version-calculate.yml'));
        assert.ok(workflow.includes('uses: ./.github/workflows/semantic-version-apply.yml'));
        assert.ok(workflow.includes(`project_dir: ${project.dir}\n`), `${file} does not release ${project.dir}`);
        assert.ok(workflow.includes(`tag_format: '${name(project)}-v\${version}'`), `${file} has another tag format`);
        assert.ok(workflow.includes('secrets.SEMANTIC_RELEASE_TOKEN'));
    });
}

/** The build scripts of a Gradle build: its own, if it has one, and its subprojects'. */
const buildScripts = (build) => [`${build}/build.gradle`,
    ...fs.readdirSync(path.join(root, build), { withFileTypes: true })
        .filter((entry) => entry.isDirectory())
        .map((entry) => `${build}/${entry.name}/build.gradle`)]
    .filter(exists);

for (const project of projects) {
    // The pull request and main's build have run the mutation gate already (decision 10 on #26)
    // The PIT plugin, by its id or through a version catalog's alias, such as ftlibs.plugins.info.solidsoft.pitest
    const mutationTested = project.gradleBuilds.flatMap(buildScripts)
        .some((script) => /id 'info\.solidsoft\.pitest'|alias\([a-z]+\.plugins\.info\.solidsoft\.pitest\)/.test(read(script)));
    if (mutationTested) {
        test(`${name(project)}'s release workflow builds without running the mutation gate again`, () => {
            const workflow = read(`.github/workflows/${name(project)}-release.yml`);
            assert.match(workflow, /run: \.\/gradlew build -x pitest\n/);
            assert.doesNotMatch(workflow, /run: \.\/gradlew build\n/);
        });
    }
}

test('no release configuration is left at the repository root, where nothing would run it', () => {
    assert.ok(!exists('release.config.js'));
});

test('every release configuration belongs to a released project', () => {
    const configs = [];
    const walk = (dir) => {
        for (const entry of fs.readdirSync(path.join(root, dir), { withFileTypes: true })) {
            if (['node_modules', '.git', 'build', '.gradle', 'worktrees'].includes(entry.name)) continue;
            const relative = dir ? `${dir}/${entry.name}` : entry.name;
            if (entry.isDirectory()) walk(relative);
            else if (entry.name === 'release.config.js') configs.push(path.dirname(relative));
        }
    };
    walk('');

    assert.deepEqual(configs.sort(), projects.map((project) => project.dir).sort());
});
