// Which of the build workflow's jobs a pull request runs, from the files it changes (#137).
//
// Run by the workflow's Changes job: node .github/affected.js, with EVENT_NAME, and for a pull request
// BASE_SHA and HEAD_SHA; it writes the jobs to $GITHUB_OUTPUT.
// A pull request runs the jobs of what it changes; a push to main, the weekly run and a run by hand run
// every job. The repository's scripts and the secret scan always run, so they are not named here.
// Within a Gradle build, Gradle's build cache runs only the tasks whose inputs changed.
// Tested by .github/affected.test.js.
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');

const EXAMPLES = [
    'vanilla-mfa',
    'mfa-example-payload-shaping',
    'mfa-example-route-mapping',
    'mfa-example-security',
    'mfa-example-resilience',
    'mfa-example-contract-drift',
];
const EXAMPLE_MFAS = EXAMPLES.map((example) => `examples/${example}/mfa`);
const GATEWAY = 'examples/mfa-example-security/gateway';
// The drift test reads the whole example: any change to it can change what the test finds
const CONTRACT_DRIFT = 'mfa-example-contract-drift';

const GRADLE = [
    'mfe-adapter',
    'family-ties',
    ...EXAMPLE_MFAS.slice(0, 4),
    GATEWAY,
    ...EXAMPLE_MFAS.slice(4),
];
const ANGULAR = ['blue-needle', ...EXAMPLES.map((example) => `examples/${example}/mfe`)];
const SMOKE = ['stubs', 'real'];

/** Every job: what a push to main, the weekly run, and a change to what decides the jobs run. */
function everything() {
    return { gradle: [...GRADLE], referenceAppGate: true, angular: [...ANGULAR], familyTiesStackTests: true, smoke: [...SMOKE] };
}

// What no build builds or reads: Markdown, AsciiDoc and whatever sits in a docs folder
const isDocumentation = (file) => /\.(md|adoc)$/.test(file) || /(^|\/)docs\//.test(file);

// The repository's own scripts and settings: their tests and the secret scan, which always run, cover them
const isRepositoryOnly = (file) => /^(\.githooks|release)\//.test(file)
    || (/^\.github\//.test(file) && !/^\.github\/(workflows\/build\.yml|affected\.js|actions\/)/.test(file))
    || ['.gitignore', '.gitleaks.toml', '.gitleaksignore'].includes(file);

/**
 * The jobs that one changed file needs, as a partial selection, or null when no rule knows the file,
 * which then needs every job.
 */
function jobsFor(file) {
    if (isDocumentation(file) || isRepositoryOnly(file)) {
        return {};
    }
    if (/^mfe-adapter\/reference-app\//.test(file)) {
        // The framework's check runs the reference app's component tests
        return { gradle: ['mfe-adapter'], referenceAppGate: true, smoke: ['real'] };
    }
    if (/^mfe-adapter\//.test(file)) {
        return { gradle: ['mfe-adapter', ...EXAMPLE_MFAS], referenceAppGate: true, smoke: ['real'] };
    }
    if (/^family-ties\/app\/src\/main\/resources\/wiremock\//.test(file)) {
        return { gradle: ['family-ties'], familyTiesStackTests: true, smoke: ['stubs', 'real'] };
    }
    if (/^family-ties\//.test(file)) {
        return { gradle: ['family-ties'], familyTiesStackTests: true, smoke: ['real'] };
    }
    if (/^blue-needle\//.test(file)) {
        return { angular: ['blue-needle'], smoke: ['stubs', 'real'] };
    }
    if (file.startsWith(`${GATEWAY}/`)) {
        return { gradle: [GATEWAY] };
    }
    const example = /^examples\/([^/]+)\/(?:(mfa|mfe)\/)?/.exec(file);
    if (example && EXAMPLES.includes(example[1])) {
        const [, name, part] = example;
        const mfa = `examples/${name}/mfa`;
        const mfe = `examples/${name}/mfe`;
        if (part === 'mfa') {
            return { gradle: [mfa] };
        }
        if (part === 'mfe' && name !== CONTRACT_DRIFT) {
            return { angular: [mfe] };
        }
        return { gradle: [mfa], angular: [mfe] };
    }
    return null;
}

/** The jobs that the changed files need, each once, in the order of every job. */
function affected(files) {
    const selections = files.map(jobsFor);
    if (selections.includes(null)) {
        return everything();
    }
    const has = (key, value) => selections.some((selection) => (selection[key] ?? []).includes(value));
    const any = (key) => selections.some((selection) => selection[key] === true);
    return {
        gradle: GRADLE.filter((project) => has('gradle', project)),
        referenceAppGate: any('referenceAppGate'),
        angular: ANGULAR.filter((app) => has('angular', app)),
        familyTiesStackTests: any('familyTiesStackTests'),
        smoke: SMOKE.filter((mode) => has('smoke', mode)),
    };
}

/** The lines for $GITHUB_OUTPUT: every job outside pull requests, else the jobs of the changed files. */
function outputs(event, files) {
    const jobs = event === 'pull_request' ? affected(files) : everything();
    return [
        `gradle=${JSON.stringify(jobs.gradle)}`,
        `reference-app-gate=${jobs.referenceAppGate}`,
        `angular=${JSON.stringify(jobs.angular)}`,
        `family-ties-stack-tests=${jobs.familyTiesStackTests}`,
        `smoke=${JSON.stringify(jobs.smoke)}`,
        '',
    ].join('\n');
}

/** The files that a pull request changes, from where it branched off its base. */
function changedFiles(base, head) {
    return execFileSync('git', ['diff', '--name-only', `${base}...${head}`], { encoding: 'utf8' })
        .split('\n')
        .filter((line) => line !== '');
}

if (require.main === module) {
    const { EVENT_NAME, BASE_SHA, HEAD_SHA, GITHUB_OUTPUT } = process.env;
    const files = EVENT_NAME === 'pull_request' ? changedFiles(BASE_SHA, HEAD_SHA) : [];
    const lines = outputs(EVENT_NAME, files);
    process.stdout.write(`Changed files:\n${files.join('\n')}\n\nJobs:\n${lines}`);
    fs.appendFileSync(GITHUB_OUTPUT, lines);
}

module.exports = { affected, everything, outputs };
