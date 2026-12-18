# MFA Example - Contract Drift implementation

These are the instructions for the MFA example whose build fails when its OpenAPI description, its implementation and its tests no longer agree.
The instructions use the instructions from the Vanilla MFA example as a basis.
It provides the same functionality as the Vanilla MFA example.
The APIs exposed by the MFA and the MS remain the same as in the Vanilla example.

The MFA in this example:

- Switches the framework's catch-all controller off with `mfe-adapter.catch-all-proxy.enabled=false`, and maps each operation of its contract in a controller of its own, `FamilyTiesController`, which forwards with the framework's `MfeAdapterProxy` and carries `@MfeAdapterErrors`.
  Each mapping has a literal path, because the detectors read the paths as they are written.
- Keeps its contract in `openapi/` at the example's root, with its version in `mfa-api.bundle.properties`.
  The API-Only Publisher, pinned in `mfa/package.json` and configured in `apionly.yaml` at the example's root, publishes it to a file channel in `mfa/build/`, and the API-Only Subscriber fetches it from there and locks it in `mfa/apionly.lock`.
  The configuration is at the root because the Publisher's version guard builds the contract only from the folder that holds it.
- Generates with the API-Only TranscriberJ a contract test per response, with the REST Docs emitter, and the microservice's stubs, with the WireMock emitter.
  The `contractTest` suite runs the contract tests against the MFA, with WireMock serving the stubs as the microservice, and checks that every operation has a class that runs its tests.
- Runs the Shadow, Mirage and Doppelganger detectors of the API-Only suite against the subscribed contract, each failing `check`.
- Proves in its `driftTest` suite, with Gradle TestKit on a copy of the example committed to git, that the unchanged copy passes, and that an undocumented, an unimplemented and an untested operation, and a contract changed without a new version, each fail the build.

The README names the tools the approach brings into the build, which a team may not want, and the workaround for the WireMock emitter, which writes no body file for an array response.

The microservice and the MFE are unchanged; the MFE is the Vanilla example's, renamed.

The active Spring profile for this example is `contract-drift`.
No MFA framework code is modified.

The instructions for the Vanilla MFA example can be found [here](./mfa-example-vanilla.md).

The example must be implemented in `examples/mfa-example-contract-drift` following the same structure as the other MFA examples.

It is imperative that the guides in `./mfe-adapter/docs` are used as reference.
