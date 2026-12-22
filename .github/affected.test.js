// Run with: node --test .github/*.test.js
//
// Which of the build workflow's jobs a pull request runs, from the files it changes (#137).
// The repository's scripts and the secret scan always run; pushes to main and the weekly run run every job.
const { test } = require('node:test');
const assert = require('node:assert/strict');

const { affected, everything, outputs } = require('./affected');

const EXAMPLE_MFAS = [
    'examples/vanilla-mfa/mfa',
    'examples/mfa-example-payload-shaping/mfa',
    'examples/mfa-example-route-mapping/mfa',
    'examples/mfa-example-security/mfa',
    'examples/mfa-example-resilience/mfa',
    'examples/mfa-example-contract-drift/mfa',
];

const NOTHING = {
    gradle: [],
    referenceAppGate: false,
    angular: [],
    familyTiesStackTests: false,
    smoke: [],
};

/** What the files select, as NOTHING with the given jobs added. */
const only = (jobs) => ({ ...NOTHING, ...jobs });

test('every job: each Gradle build, the reference app\'s gate, each Angular app, the stack tests and both smoke tests', () => {
    assert.deepEqual(everything(), {
        gradle: [
            'mfe-adapter',
            'family-ties',
            'examples/vanilla-mfa/mfa',
            'examples/mfa-example-payload-shaping/mfa',
            'examples/mfa-example-route-mapping/mfa',
            'examples/mfa-example-security/mfa',
            'examples/mfa-example-security/gateway',
            'examples/mfa-example-resilience/mfa',
            'examples/mfa-example-contract-drift/mfa',
        ],
        referenceAppGate: true,
        angular: [
            'blue-needle',
            'examples/vanilla-mfa/mfe',
            'examples/mfa-example-payload-shaping/mfe',
            'examples/mfa-example-route-mapping/mfe',
            'examples/mfa-example-security/mfe',
            'examples/mfa-example-resilience/mfe',
            'examples/mfa-example-contract-drift/mfe',
        ],
        familyTiesStackTests: true,
        smoke: ['stubs', 'real'],
    });
});

test('documentation only runs no build: Markdown, AsciiDoc and whatever sits in a docs folder', () => {
    assert.deepEqual(affected([
        'README.md',
        'mfe-adapter/docs/developer-guide.adoc',
        'mfe-adapter/docs/design/diagrams/login.puml',
        'examples/mfa-example-route-mapping/docs/derivation-guide.adoc',
        'family-ties/app/src/docs/asciidoc/index.adoc',
        'family-ties/CHANGELOG.md',
        'examples/mfa-example-security/mfa/src/main/resources/README.md',
    ]), NOTHING);
});

test('no change runs no build', () => {
    assert.deepEqual(affected([]), NOTHING);
});

test('the framework: its check and the reference app\'s gate, every example MFA that includes it, and the smoke tests against the reference MFA', () => {
    const expected = only({
        gradle: ['mfe-adapter', ...EXAMPLE_MFAS],
        referenceAppGate: true,
        smoke: ['real'],
    });
    assert.deepEqual(affected(['mfe-adapter/src/main/java/com/arc_e_tect/mfa/framework/domain/model/ProxiedRequest.java']), expected);
    assert.deepEqual(affected(['mfe-adapter/build.gradle']), expected);
});

test('the framework\'s tests: the same jobs, in which Gradle\'s build cache runs only the suites whose inputs changed', () => {
    assert.deepEqual(
        affected(['mfe-adapter/src/testArchitecture/java/com/arc_e_tect/mfa/framework/HexagonalArchitectureTest.java']),
        only({ gradle: ['mfe-adapter', ...EXAMPLE_MFAS], referenceAppGate: true, smoke: ['real'] }));
});

test('the reference app: the framework\'s check, which tests it, its gate and the smoke tests against it, but no example', () => {
    assert.deepEqual(affected(['mfe-adapter/reference-app/src/main/resources/application.yml']), only({
        gradle: ['mfe-adapter'],
        referenceAppGate: true,
        smoke: ['real'],
    }));
});

test('family-ties: its check, its stack tests and the smoke tests against its stack', () => {
    assert.deepEqual(affected(['family-ties/app/src/main/java/com/arc_e_tect/book/sedr/familyties/FamilyTiesApplication.java']), only({
        gradle: ['family-ties'],
        familyTiesStackTests: true,
        smoke: ['real'],
    }));
});

test('family-ties\' WireMock stubs: also the smoke tests against the stubs', () => {
    assert.deepEqual(affected(['family-ties/app/src/main/resources/wiremock/mappings/persons.json']), only({
        gradle: ['family-ties'],
        familyTiesStackTests: true,
        smoke: ['stubs', 'real'],
    }));
});

test('Blue Needle: its tests and build, and both smoke tests', () => {
    assert.deepEqual(affected(['blue-needle/src/app/app.component.ts']), only({
        angular: ['blue-needle'],
        smoke: ['stubs', 'real'],
    }));
});

test('an example\'s MFA: its check only', () => {
    assert.deepEqual(affected(['examples/mfa-example-resilience/mfa/src/main/java/com/arc_e_tect/mfa/examples/resilience/domain/spi/CachedReads.java']),
        only({ gradle: ['examples/mfa-example-resilience/mfa'] }));
});

test('an example\'s MFE: its tests and build only', () => {
    assert.deepEqual(affected(['examples/mfa-example-route-mapping/mfe/src/app/app.component.ts']),
        only({ angular: ['examples/mfa-example-route-mapping/mfe'] }));
});

test('the security example\'s gateway: its check only, because it doesn\'t include the framework', () => {
    assert.deepEqual(affected(['examples/mfa-example-security/gateway/src/main/java/com/arc_e_tect/mfa/examples/security/gateway/ApiKeyFilter.java']),
        only({ gradle: ['examples/mfa-example-security/gateway'] }));
});

test('anything else of an example: its MFA and its MFE', () => {
    assert.deepEqual(affected(['examples/mfa-example-payload-shaping/openapi/mfa-api.yaml']), only({
        gradle: ['examples/mfa-example-payload-shaping/mfa'],
        angular: ['examples/mfa-example-payload-shaping/mfe'],
    }));
});

test('the contract-drift example: its MFA\'s check for any change, because its drift test reads the whole example', () => {
    assert.deepEqual(affected(['examples/mfa-example-contract-drift/mfe/src/app/family-ties.service.ts']), only({
        gradle: ['examples/mfa-example-contract-drift/mfa'],
        angular: ['examples/mfa-example-contract-drift/mfe'],
    }));
    assert.deepEqual(affected(['examples/mfa-example-contract-drift/apionly.yaml']), only({
        gradle: ['examples/mfa-example-contract-drift/mfa'],
        angular: ['examples/mfa-example-contract-drift/mfe'],
    }));
});

test('the repository\'s own scripts and settings run no build: their tests and the secret scan always run', () => {
    assert.deepEqual(affected([
        '.githooks/pre-commit',
        'release/calculate-version.js',
        '.github/ci.test.js',
        '.github/workflows/mfa-example-resilience-release.yml',
        '.github/CODEOWNERS',
        '.gitignore',
        '.gitleaks.toml',
        '.gitleaksignore',
    ]), NOTHING);
});

test('what decides the jobs runs every job: the build workflow, this script and the workflow\'s own actions', () => {
    for (const file of ['.github/workflows/build.yml', '.github/affected.js', '.github/actions/setup-gitleaks/action.yml']) {
        assert.deepEqual(affected([file]), everything(), file);
    }
});

test('a file no rule knows runs every job', () => {
    assert.deepEqual(affected(['renovate.json']), everything());
    assert.deepEqual(affected(['examples/new-example/mfa/build.gradle']), everything());
});

test('several changes run the jobs of each, in the order of every job, each once', () => {
    assert.deepEqual(affected([
        'examples/mfa-example-contract-drift/mfa/build.gradle',
        'family-ties/app/build.gradle',
        'examples/vanilla-mfa/mfa/build.gradle',
        'examples/vanilla-mfa/mfa/settings.gradle',
    ]), only({
        gradle: ['family-ties', 'examples/vanilla-mfa/mfa', 'examples/mfa-example-contract-drift/mfa'],
        familyTiesStackTests: true,
        smoke: ['real'],
    }));
});

test('the workflow\'s outputs: a pull request gets the jobs of its changes, as JSON for the matrices and the conditions', () => {
    assert.equal(outputs('pull_request', ['examples/vanilla-mfa/mfe/src/main.ts']), [
        'gradle=[]',
        'reference-app-gate=false',
        'angular=["examples/vanilla-mfa/mfe"]',
        'family-ties-stack-tests=false',
        'smoke=[]',
        '',
    ].join('\n'));
});

test('the workflow\'s outputs: a push to main, the weekly run and a run by hand get every job, whatever changed', () => {
    for (const event of ['push', 'schedule', 'workflow_dispatch']) {
        assert.equal(outputs(event, ['README.md']), outputs('pull_request', ['.github/workflows/build.yml']), event);
    }
});
