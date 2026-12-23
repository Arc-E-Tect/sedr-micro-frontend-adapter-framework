# Instructions for AI Coding Agents

These are the instructions for every AI coding agent that works in this repository.
`AGENTS.md` and `CLAUDE.md` refer to this file, so that there is one set of instructions.

## Keep the Repository's Guard Tests Current

The repository guards its own rules with tests that run on every build:

- the Node tests in `.github/*.test.js`: which CI jobs a change runs (`affected.test.js`), how CI runs the mutation gates (`ci.test.js`), what each application's configuration exposes and which framework defaults it repeats (`configuration.test.js`), how each example builds (`examples.test.js`), that the framework's build configures without its `gradle.properties` as the examples' images build it (`framework-build.test.js`), that CI builds Family Ties' image from the jar Gradle built (`family-ties-image.test.js`), and the coordinates and packages of every project (`naming.test.js`);
- the coordinates gate `verifyCoordinates` in `mfe-adapter/build.gradle`, which checks the framework's jar;
- the tests of the Git hooks in `.githooks/*.test.js` and of the release scripts in `release/*.test.js`.

These tests are not written once and then left alone.
Update them in the same change whenever what they guard changes, for example when:

- an example is added, removed or renamed: add it to the lists of projects in the guards, with its own package below `com.arc_e_tect.mfa.examples`, and to the CI rules in `.github/affected.js`;
- the framework or the reference app gets a new Gradle project, source set, package or published artifact, or its build reads a new file: the examples' Dockerfiles copy what the build needs;
- the framework gets a new default, or changes one: no application repeats a default of the framework;
- a workflow, a job or a release step is added or changed.

A guard that fails after such a change is updated to the new intent, never weakened or skipped to make the build pass.
When it is unclear whether a rule still holds, ask instead of changing the guard.

Run them with `node --test .githooks/*.test.js release/*.test.js .github/*.test.js`, and the coordinates gate with `./gradlew verifyCoordinates` in `mfe-adapter`.
