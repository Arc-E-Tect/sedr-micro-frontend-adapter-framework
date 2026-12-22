## [0.3.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-payload-shaping-v0.3.0...mfa-example-payload-shaping-v0.3.1) (2026-12-22)

### 🐛 Bug Fixes

* **examples:** name every example's MFA project <example>-mfa, after its images ([#166](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/166)) ([987ede6](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/987ede6d6f6afad94c757963bfd9bca3e12150d0)), closes [#100](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/100), references [#166](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/166)

# [0.3.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-payload-shaping-v0.2.0...mfa-example-payload-shaping-v0.3.0) (2026-12-22)

### 🐛 Bug Fixes

* **mfe-adapter:** build the examples' images from source again, without the framework's gradle.properties ([#165](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/165)) ([c17a8f8](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/c17a8f8fda3a84ccffd9bef94b85cb36f5ca3532)), closes [#164](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/164), references [#165](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/165) [#162](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/162)
* give the framework the coordinates com.arc-e-tect:mfe-adapter and packages of its own below com.arc_e_tect.mfa ([#162](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/162)) ([68b004e](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/68b004e9aaec41f0bcec252ed7e31acc3816beea)), closes [#37](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/37), references [#162](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/162) [#37](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/37)
* **examples:** lint the API descriptions with a Redocly configuration that works ([#148](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/148)) ([f6875b9](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/f6875b9d9c232bd88036ce1f612829b5f0622d6a)), closes [#77](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/77), references [#148](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/148)

### BREAKING CHANGE

* the framework's coordinates are com.arc-e-tect:mfe-adapter instead of com.arctect:mfe-adapter, and its package is com.arc_e_tect.mfa.framework instead of com.arc_e_tect.book.sedr.mfeadapter.

# [0.2.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-payload-shaping-v0.1.0...mfa-example-payload-shaping-v0.2.0) (2026-12-22)

### 🐛 Bug Fixes

* **examples:** build the same stack every time, fail a broken build, and give every example its own names ([#143](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/143)) ([de1564f](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/de1564ff36d8bc682c00f4c2939147bb67146203)), closes [#33](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/33), references [#143](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/143)
* expose only health, remove the H2 console, and let Flyway own Family Ties' schema ([#144](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/144)) ([97a8d16](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/97a8d166c651b4e676474c8cb937de6baf33187a)), closes [#34](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/34), references [#144](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/144)

### 📝 Documentation

* make the documentation describe this repository ([#145](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/145)) ([d703bcf](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/d703bcf0c5a9406be2d62e6ba8e91ea9e0589fb3)), closes [#35](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/35), references [#145](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/145)

### BREAKING CHANGE

* a Family Ties database whose tables an earlier version
  created through Hibernate needs a one-time Flyway baseline
  (SPRING_FLYWAY_BASELINE_ON_MIGRATE=true, SPRING_FLYWAY_BASELINE_VERSION=1).
  The reference app and the examples no longer expose /actuator/info and
  /actuator/metrics on the application port.

# [0.1.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-payload-shaping-v0.0.1...mfa-example-payload-shaping-v0.1.0) (2026-12-21)

### ✅ Tests

* forbid dto packages in the framework and the example MFAs ([#136](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/136)) ([19d585e](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/19d585e456cd9ca7c7495d422fa9fb76f39f98b9)), closes [#58](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/58), references [#136](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/136) [#76](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/76) [#58](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/58) [#27](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/27)

### ✨ New and updated features

* **mfe-adapter:** answer a malformed request with 400; examples' transformers decide by content type ([#140](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/140)) ([84012bd](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/84012bda8e99d0d9962f0856cb0fbaa7ad50928d)), closes [#29](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/29), references [#140](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/140) [#29](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/29)

### 👷 CI/CD

* run only the jobs that a pull request's changes need ([#138](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/138)) ([5a54a87](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/5a54a87aa77c6863317d3836d6c96c2f0a7e05fd)), closes [#137](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/137), references [#138](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/138)

## [0.0.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-payload-shaping-v0.0.0...mfa-example-payload-shaping-v0.0.1) (2026-12-21)

### ♻️ Refactorings

* **mfe-adapter:** point the dependencies inwards, and keep Spring out of the domain ([#134](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/134)) ([5ff786d](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/5ff786dc80d325d86c2abad74621e46503244fa2)), closes [#27](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/27), references [#134](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/134)

### ✅ Tests

* **examples:** gate the examples on mutation, test every plug point's auto-configuration ([#132](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/132)) ([4a0c123](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/4a0c1230565634747bdc1aefef2aed31bf3610f1)), references [#132](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/132)

### 👷 CI/CD

* release every project on its own, with its own semantic version ([#117](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/117)) ([4917d39](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/4917d39630e9daed8ca0ebf4f11570cc630b511c)), closes [#25](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/25), references [#117](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/117)

### BREAKING CHANGE

* **mfe-adapter:** ApiKeyScope is in com.arc_e_tect.book.sedr.mfeadapter.domain.model, and
  MfeAdapterException and its subclasses are in com.arc_e_tect.book.sedr.mfeadapter.domain.exception.
  PrefixStrippingRoutingStrategy takes the context path and PathMappingRoutingStrategy the path
  mappings, instead of MfeAdapterProperties. TokenRelay.relay takes OutboundHeaders instead of
  Spring's HttpHeaders; a relay that only calls set(name, value) compiles unchanged.
