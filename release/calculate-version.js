// Works out a project's next version for semantic-version-calculate.yml, from a dry run of
// semantic-release in the project's directory.
//
// The dry run ends in one of three ways, and only its exit code tells them apart reliably:
// - it names the next version ("The next release version is X.Y.Z"): there is a release;
// - it exits 0 without one, for example with "There are no relevant changes": nothing to release;
// - it exits non-zero: it failed, for example with EGITNOPERMISSION when its token is missing or
//   cannot push. A failure is never "nothing to release", or a missing token would stop every
//   release while every workflow stays green.
//
// Run from the project's directory, in a workflow step:
//   node "${GITHUB_WORKSPACE}/release/calculate-version.js"
// with TAG_FORMAT (such as 'mfe-adapter-v${version}'), DEBUG ('true' to show semantic-release's
// output) and GITHUB_OUTPUT in the environment, and GITHUB_TOKEN for semantic-release.
const { execFileSync, spawnSync } = require('node:child_process');
const fs = require('node:fs');

const VERSION = String.raw`[0-9]+\.[0-9]+\.[0-9]+(?:-[a-zA-Z0-9.]+)?`;
// "Found git tag <tag> associated with version X.Y.Z" names the bare version, whatever the tag's
// project prefix.
const CURRENT = new RegExp(String.raw`(?:Found git tag \S+ associated with version|last release|Published release|Current release)\s+v?(${VERSION})`);
const NEXT = new RegExp(String.raw`(?:The next release version is|would publish release|Publishing release)\s+v?(${VERSION})`);

/**
 * What a dry run of semantic-release means for the release: failed, or the current version and
 * the next one. Without a next version, the current version stands in for it, so a caller that
 * only builds always has a version to build with; nextVersionEmpty says whether there is a release.
 */
function outcome({ exitCode, output, latestTag = '', tagPrefix = '' }) {
    if (exitCode !== 0) {
        return { failed: true };
    }
    const current = output.match(CURRENT);
    const fromTag = latestTag.startsWith(tagPrefix) ? latestTag.slice(tagPrefix.length) : '';
    const currentVersion = current ? current[1] : (fromTag || '0.0.0');
    const next = output.match(NEXT);
    return next
        ? { failed: false, currentVersion, nextVersion: next[1], nextVersionEmpty: false }
        : { failed: false, currentVersion, nextVersion: currentVersion, nextVersionEmpty: true };
}

/** Runs the dry run, writes the step's outputs, and returns the step's exit code. */
function main({ tagFormat, debug, runSemanticRelease, latestTag, writeOutput, log }) {
    const tagPrefix = tagFormat.split('${version}')[0];
    const run = runSemanticRelease();
    const output = run.output || '';
    if (debug) {
        log('============================== SEMANTIC RELEASE OUTPUT START ==============================');
        log(output);
        log('============================== SEMANTIC RELEASE OUTPUT END ================================');
        log(`Exit code: ${run.status}`);
    }

    const exitCode = run.error ? -1 : run.status;
    const result = outcome({ exitCode, output, tagPrefix, latestTag: exitCode === 0 ? latestTag(tagPrefix) : '' });
    if (result.failed) {
        if (!debug) log(output);
        const reason = run.error ? `it could not be started (${run.error.message})` : `it exited with ${run.status}`;
        log(`::error title=semantic-release failed::semantic-release failed, so the next version is unknown: ${reason}. See its output above.`);
        return 1;
    }

    log(`current version: ${result.currentVersion}`);
    log(`next version: ${result.nextVersionEmpty ? '(none: nothing to release)' : result.nextVersion}`);
    writeOutput('next_version_empty', String(result.nextVersionEmpty));
    writeOutput('next_version', result.nextVersion);
    return 0;
}

module.exports = { outcome, main };

if (require.main === module) {
    process.exitCode = main({
        tagFormat: process.env.TAG_FORMAT || '${version}',
        debug: process.env.DEBUG === 'true',
        runSemanticRelease: () => {
            const run = spawnSync('npx', ['semantic-release', '--dry-run'], { encoding: 'utf8', env: process.env });
            return { status: run.status, error: run.error, output: `${run.stdout || ''}${run.stderr || ''}` };
        },
        // The project's own latest tag: an unscoped search would find any project's tag.
        latestTag: (prefix) => {
            try {
                return execFileSync('git', ['describe', '--tags', '--abbrev=0', '--match', `${prefix}*`],
                    { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim();
            } catch {
                return '';
            }
        },
        writeOutput: (name, value) => fs.appendFileSync(process.env.GITHUB_OUTPUT, `${name}=${value}\n`),
        log: (line) => console.log(line),
    });
}
