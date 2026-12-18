/**
 * @type {import('semantic-release').GlobalConfig}
 */

// The release of mfa-example-payload-shaping, which has a release cycle and a semantic version of its own: see
// CONTRIBUTING.md#releases. Only the commits that change examples/mfa-example-payload-shaping/ count for its version and its
// release notes (see release/component-commits.js), and before 1.0.0 no change is breaking.
module.exports = {
    branches: ["main"],
    // Scoped to this project's own tag namespace, so its version history is independent of the
    // other projects in this repository. A "mfa-example-payload-shaping-v0.0.0" tag is seeded as the baseline, so the
    // first release is 0.0.1 instead of semantic-release's own first-release default of 1.0.0
    // (see release/first-release-patch-analyzer.js).
    tagFormat: "mfa-example-payload-shaping-v${version}",
    plugins: [
        ["../../release/first-release-patch-analyzer", {
            preset: 'angular',
            releaseRules: [
                { type: 'feat', release: 'minor' },
                { type: 'fix', release: 'patch' },
                // Documentation is part of the product - inaccurate or unclear docs are a bug, not
                // mere housekeeping, so a docs commit releases exactly like a fix.
                { type: 'docs', release: 'patch' },
                { type: 'refactor', release: 'patch' },
                { type: 'improvement', release: 'minor' },
                { type: 'scenario', release: 'patch' },
                { type: 'maintenance', release: 'patch' },
                { breaking: true, release: 'major' }
            ],
            parserOpts: {
                noteKeywords: ['BREAKING CHANGE', 'BREAKING CHANGES', 'BREAKING'],
                breakingHeaderPattern: /^(\w*)(?:\((.*)\))?!: (.*)$/
            }
        }],
        ["@semantic-release/npm", {
            "npmPublish": false,
        }],
        ["../../release/component-release-notes", {
            preset: 'angular',
            parserOpts: {
                noteKeywords: ['BREAKING CHANGE', 'BREAKING CHANGES', 'BREAKING'],
                breakingHeaderPattern: /^(\w*)(?:\((.*)\))?!: (.*)$/
            },
            writerOpts: {
                commitsSort: ['subject', 'scope'],
                transform: (commit, context) => {
                    const typeMapping = {
                        'feat': '✨ New and updated features',
                        'fix': '🐛 Bug Fixes',
                        'refactor': '♻️ Refactorings',
                        'improvement': '⚡ Improvements',
                        'scenario': '📋 Scenarios',
                        'maintenance': '🔧 Misc',
                        'docs': '📝 Documentation',
                        'style': '💄 Styling',
                        'perf': '⚡ Performance',
                        'test': '✅ Tests',
                        'build': '🔨 Build System',
                        'ci': '👷 CI/CD',
                        'chore': '🔧 Misc',
                        'revert': '⏪ Reverts'
                    };

                    // Exclude release commits from CHANGELOG
                    if (commit.scope === 'release' ||
                        (commit.subject && commit.subject.match(/^release \d+\.\d+\.\d+/))) {
                        return null;
                    }

                    if (!commit.type) {
                        return null;
                    }

                    const newCommit = { ...commit };

                    if (typeMapping[newCommit.type]) {
                        newCommit.type = typeMapping[newCommit.type];
                    }

                    if (newCommit.scope === '*') {
                        newCommit.scope = '';
                    }

                    if (typeof newCommit.hash === 'string') {
                        newCommit.shortHash = newCommit.hash.substring(0, 7);
                    }

                    if (typeof newCommit.subject === 'string') {
                        let url = context.repository
                            ? `${context.host}/${context.owner}/${context.repository}`
                            : context.repoUrl;
                        if (url) {
                            url = `${url}/issues/`;
                            newCommit.subject = newCommit.subject.replace(/#([0-9]+)/g, (_, issue) => {
                                return `[#${issue}](${url}${issue})`;
                            });
                        }
                        if (context.host) {
                            newCommit.subject = newCommit.subject.replace(
                                /\B@([a-z0-9](?:-?[a-z0-9/]){0,38})/g,
                                (_, username) => {
                                    if (username.includes('/')) {
                                        return `@${username}`;
                                    }
                                    return `[@${username}](${context.host}/${username})`;
                                }
                            );
                        }
                    }

                    return newCommit;
                }
            },
            presetConfig: {
                types: [
                    { type: 'feat', section: '✨ New and updated features', hidden: false },
                    { type: 'fix', section: '🐛 Bug Fixes', hidden: false },
                    { type: 'refactor', section: '♻️ Refactorings', hidden: false },
                    { type: 'improvement', section: '⚡ Improvements', hidden: false },
                    { type: 'scenario', section: '📋 Scenarios', hidden: false },
                    { type: 'maintenance', section: '🔧 Misc', hidden: false },
                    { type: 'docs', section: '📝 Documentation', hidden: false },
                    { type: 'style', section: '💄 Styling', hidden: false },
                    { type: 'perf', section: '⚡ Performance', hidden: false },
                    { type: 'test', section: '✅ Tests', hidden: false },
                    { type: 'build', section: '🔨 Build System', hidden: true },
                    { type: 'ci', section: '👷 CI/CD', hidden: true },
                    { type: 'chore', section: '🔧 Misc', hidden: true },
                    { type: 'revert', section: '⏪ Reverts', hidden: false }
                ]
            }
        }],
        ["@semantic-release/changelog", {
            "changelogFile": "CHANGELOG.md",
            preset: 'angular',
            presetConfig: {
                types: [
                    { type: 'feat', section: '✨ Features', hidden: false },
                    { type: 'fix', section: '🐛 Bug Fixes', hidden: false },
                    { type: 'refactor', section: '♻️  Refactoring', hidden: false },
                    { type: 'improvement', section: '⬆️  Improvements', hidden: false },
                    { type: 'scenario', section: '📋 Scenarios', hidden: false },
                    { type: 'maintenance', section: '🔧 Misc', hidden: false },
                    { type: 'docs', section: '📝 Documentation', hidden: false },
                    { type: 'style', section: '💄 Styling', hidden: false },
                    { type: 'perf', section: '⚡ Performance', hidden: false },
                    { type: 'test', section: '✅ Tests', hidden: false },
                    { type: 'build', section: '🔨 Build System', hidden: true },
                    { type: 'ci', section: '👷 CI/CD', hidden: true },
                    { type: 'chore', section: '🔧 Misc', hidden: true },
                    { type: 'revert', section: '⏪ Reverts', hidden: false }
                ]
            }
        }],
        ["@semantic-release/git", {
            "assets": ["!**/node_modules/**", "!**/build/**", "!**/bin/**", "./CHANGELOG.md"],
            "message": "chore(release): release <%= nextRelease.version %> - <%= new Date().toLocaleDateString('en-US', {year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: 'numeric' }) %> [skip ci]\n\n<%= nextRelease.notes %>"
        }],
        "@semantic-release/github",
    ],
};
