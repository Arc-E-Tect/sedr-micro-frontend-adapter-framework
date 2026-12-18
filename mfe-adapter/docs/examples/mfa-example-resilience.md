# MFA Example - Resilience implementation

These are the instructions for the MFA example that keeps answering reads while its microservice is down.
The instructions use the instructions from the Vanilla MFA example as a basis.
It provides the same functionality as the Vanilla MFA example, with a circuit breaker around the microservice and a fallback that answers reads from a cache.
The APIs exposed by the MFA and the MS remain the same as in the Vanilla example.

The MFA in this example:

- Switches on the framework's circuit breaker with `mfe-adapter.microservice.circuit-breaker.enabled=true`, with Spring Cloud Circuit Breaker and Resilience4j as its implementation, and sets the breaker named `microservice` in `application-resilience.yml`.
- Sets the microservice's timeouts under `spring.http.serviceclient.microservice`.
- Keeps the last good answer, `200 OK`, of every `GET` with a `ResponseTransformer`, and answers a `GET` from it with a `FallbackStrategy` when the microservice can't be reached, doesn't respond in time, answers `502`, `503` or `504`, or the circuit is open.
  A cached answer carries `Cache-Status` (RFC 9211) and `Age` (RFC 9111).
  Writes, and reads without a cached answer, go to the framework's `DefaultFallbackStrategy`.
- Keeps the answers in memory, at most 1,000, shared by everyone, because the example has no users; the README says that an MFA with users keeps them per user.

The microservice and the MFE are unchanged; the MFE is the Vanilla example's, renamed.

The active Spring profile for this example is `resilience`.
The cached reads are registered under that profile, in `ResilienceConfiguration`.
No MFA framework code is modified.

The instructions for the Vanilla MFA example can be found [here](./mfa-example-vanilla.md).

The example must be implemented in `examples/mfa-example-resilience` following the same structure as the other MFA examples.

It is imperative that the guides in `./mfe-adapter/docs` are used as reference.
