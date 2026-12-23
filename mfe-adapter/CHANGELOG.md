## [0.9.4](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.9.3...mfe-adapter-v0.9.4) (2026-12-23)

### 📝 Documentation

* **mfe-adapter:** keep H2 out of the production session-store advice ([#186](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/186)) ([#187](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/187)) ([c624075](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/c624075f149d8edc1cd7741fedaf18d3c77a1dc9)), closes [#186](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/186), references [#186](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/186) [#187](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/187)

## [0.9.3](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.9.2...mfe-adapter-v0.9.3) (2026-12-23)

### 📝 Documentation

* **mfe-adapter:** recommend short-lived access tokens with a refresh token ([#185](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/185)) ([7b4b813](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/7b4b813053857e0aa013b99395a88795ac3bfd40)), closes [#184](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/184), references [#185](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/185) [#184](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/184) [#184](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/184) [#184](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/184)

## [0.9.2](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.9.1...mfe-adapter-v0.9.2) (2026-12-23)

### 🐛 Bug Fixes

* **mfe-adapter:** keep headers that Connection names from crossing the MFA ([#182](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/182)) ([#183](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/183)) ([3b8f8d4](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/3b8f8d42ae93cdd017775c7ffab1e87da1654032)), closes [#182](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/182), references [#182](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/182) [#183](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/183)

## [0.9.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.9.0...mfe-adapter-v0.9.1) (2026-12-23)

### 🐛 Bug Fixes

* **mfe-adapter:** use the path within the application under a servlet context path ([#180](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/180)) ([#181](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/181)) ([bf94f92](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/bf94f9219a9fe529925f9fc72e1822ff4e980fd6)), closes [#180](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/180), references [#180](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/180) [#181](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/181)

# [0.9.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.8.0...mfe-adapter-v0.9.0) (2026-12-23)

### ✅ Tests

* **reference-app:** guard the back-channel logout with gateway trust on ([#177](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/177)) ([5a691ab](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/5a691ab956d09b27ff69b4d811936137c6a44cf6)), closes [#176](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/176), references [#177](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/177)

### 🐛 Bug Fixes

* **mfe-adapter:** reserve /auth for the MFA's own endpoints with login on ([#178](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/178)) ([#179](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/179)) ([e0cb0f7](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/e0cb0f785655fef7fb289428dee1fdcd611b8ee5)), closes [#178](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/178), references [#178](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/178) [#179](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/179)

### BREAKING CHANGE

* **mfe-adapter:** ExposedOperations.of takes whether the login is on as a
  third argument.

# [0.8.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.7.2...mfe-adapter-v0.8.0) (2026-12-23)

### 🐛 Bug Fixes

* **mfe-adapter:** check the inner token's issuer, audience and type ([#175](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/175)) ([17f42f6](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/17f42f6c0a37edefcbbd525e6e0a74a3ffc6242c)), closes [#174](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/174), references [#175](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/175)

### BREAKING CHANGE

* **mfe-adapter:** with token exchange on, the MFA needs mfe-adapter.authorization-service.issuer and mfe-adapter.authorization-service.audience, and accepts only inner tokens of the type at+jwt unless mfe-adapter.authorization-service.token-types names others.

## [0.7.2](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.7.1...mfe-adapter-v0.7.2) (2026-12-23)

### 🐛 Bug Fixes

* **mfe-adapter:** replace the Spring APIs marked for removal, and fail the build on them ([#167](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/167)) ([4c20c62](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/4c20c625e1c24260d6b73a3c2d2392cba3c3ebc5)), closes [#103](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/103), references [#167](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/167) [#59](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/59)

## [0.7.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.7.0...mfe-adapter-v0.7.1) (2026-12-22)

### 🐛 Bug Fixes

* **mfe-adapter:** build the examples' images from source again, without the framework's gradle.properties ([#165](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/165)) ([c17a8f8](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/c17a8f8fda3a84ccffd9bef94b85cb36f5ca3532)), closes [#164](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/164), references [#165](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/165) [#162](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/162)

# [0.7.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.6.0...mfe-adapter-v0.7.0) (2026-12-22)

### 🐛 Bug Fixes

* give the framework the coordinates com.arc-e-tect:mfe-adapter and packages of its own below com.arc_e_tect.mfa ([#162](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/162)) ([68b004e](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/68b004e9aaec41f0bcec252ed7e31acc3816beea)), closes [#37](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/37), references [#162](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/162) [#37](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/37)

### BREAKING CHANGE

* the framework's coordinates are com.arc-e-tect:mfe-adapter instead of com.arctect:mfe-adapter, and its package is com.arc_e_tect.mfa.framework instead of com.arc_e_tect.book.sedr.mfeadapter.

# [0.6.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.5.5...mfe-adapter-v0.6.0) (2026-12-22)

### 🐛 Bug Fixes

* **mfe-adapter:** validate a request before the token exchange, and remove the unused routing.strip-prefix ([#161](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/161)) ([854f2b1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/854f2b1df010bd25fdeeb308a9e28c9836fdad64)), closes [#36](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/36), references [#161](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/161)

### BREAKING CHANGE

* **mfe-adapter:** mfe-adapter.routing.strip-prefix no longer exists; remove it from the configuration.

## [0.5.5](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.5.4...mfe-adapter-v0.5.5) (2026-12-22)

### 🐛 Bug Fixes

* **mfe-adapter:** relay no token while token relay is off, also with a TokenRelay of the application's own ([#156](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/156)) ([4884a1f](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/4884a1f71266f658fea76e7f06e14d07960b3a55)), references [#156](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/156)

## [0.5.4](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.5.3...mfe-adapter-v0.5.4) (2026-12-22)

### 📝 Documentation

* **mfe-adapter:** write the security checklist's tables as AsciiDoc tables ([#152](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/152)) ([7078720](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/70787204a0bbe65b65aeb86177c8f4723fb61979)), references [#152](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/152)

## [0.5.3](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.5.2...mfe-adapter-v0.5.3) (2026-12-22)

### 🐛 Bug Fixes

* **examples:** load the security example's API key at runtime, and treat API keys as confidential ([#150](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/150)) ([a1b216b](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/a1b216b3fd45f98c26f7cf4718be2ff6c4d29976)), closes [#83](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/83), references [#150](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/150)

## [0.5.2](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.5.1...mfe-adapter-v0.5.2) (2026-12-22)

### 📝 Documentation

* **mfe-adapter:** show the security steps of the request flows as opt-in, and a rejected gateway check as 403 ([#149](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/149)) ([071dc66](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/071dc66b9ccd162a06efb06b82ebfe558d3a5f8e)), closes [#80](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/80), references [#149](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/149)

## [0.5.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.5.0...mfe-adapter-v0.5.1) (2026-12-22)

### 📝 Documentation

* make the documentation describe this repository ([#145](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/145)) ([d703bcf](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/d703bcf0c5a9406be2d62e6ba8e91ea9e0589fb3)), closes [#35](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/35), references [#145](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/145)

# [0.5.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.4.0...mfe-adapter-v0.5.0) (2026-12-22)

### 🐛 Bug Fixes

* expose only health, remove the H2 console, and let Flyway own Family Ties' schema ([#144](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/144)) ([97a8d16](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/97a8d166c651b4e676474c8cb937de6baf33187a)), closes [#34](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/34), references [#144](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/144)

### BREAKING CHANGE

* a Family Ties database whose tables an earlier version
  created through Hibernate needs a one-time Flyway baseline
  (SPRING_FLYWAY_BASELINE_ON_MIGRATE=true, SPRING_FLYWAY_BASELINE_VERSION=1).
  The reference app and the examples no longer expose /actuator/info and
  /actuator/metrics on the application port.

# [0.4.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.3.0...mfe-adapter-v0.4.0) (2026-12-21)

### ✨ New and updated features

* **mfe-adapter:** log out according to the OpenID Connect standards ([#141](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/141)) ([2aa9aa2](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/2aa9aa2b04070d85b03f94742add48624aa75547)), closes [#30](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/30), references [#141](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/141)

### BREAKING CHANGE

* **mfe-adapter:** AuthenticationController is removed; OidcLogout adds the logout to a chain.
  A failing LogoutUserUseCase no longer answers 503: it is logged and the logout completes.
  Spring Security's logout also expires the CSRF token's cookie.

# [0.3.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.2.0...mfe-adapter-v0.3.0) (2026-12-21)

### ✨ New and updated features

* **mfe-adapter:** answer a malformed request with 400; examples' transformers decide by content type ([#140](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/140)) ([84012bd](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/84012bda8e99d0d9962f0856cb0fbaa7ad50928d)), closes [#29](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/29), references [#140](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/140) [#29](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/29)

# [0.2.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.1.0...mfe-adapter-v0.2.0) (2026-12-21)

### ✅ Tests

* forbid dto packages in the framework and the example MFAs ([#136](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/136)) ([19d585e](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/19d585e456cd9ca7c7495d422fa9fb76f39f98b9)), closes [#58](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/58), references [#136](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/136) [#76](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/76) [#58](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/58) [#27](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/27)

### 🐛 Bug Fixes

* **mfe-adapter:** let only allowed headers cross the MFA ([#139](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/139)) ([88bdeb9](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/88bdeb91c9d1a9e4b82ae7ea7799f41d59ac0968)), closes [#28](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/28), references [#139](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/139)

### 👷 CI/CD

* run only the jobs that a pull request's changes need ([#138](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/138)) ([5a54a87](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/5a54a87aa77c6863317d3836d6c96c2f0a7e05fd)), closes [#137](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/137), references [#138](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/138)

### BREAKING CHANGE

* **mfe-adapter:** MfeAdapterProxy and MicroserviceRestClientAdapter take a HeaderPolicy as their last constructor argument.
  Headers that are not on the allow-lists, such as custom X- headers, no longer reach the microservice or the MFE unless configured under mfe-adapter.headers.

# [0.1.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.0.3...mfe-adapter-v0.1.0) (2026-12-21)

### ♻️ Refactorings

* **mfe-adapter:** point the dependencies inwards, and keep Spring out of the domain ([#134](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/134)) ([5ff786d](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/5ff786dc80d325d86c2abad74621e46503244fa2)), closes [#27](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/27), references [#134](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/134)

### BREAKING CHANGE

* **mfe-adapter:** ApiKeyScope is in com.arc_e_tect.book.sedr.mfeadapter.domain.model, and
  MfeAdapterException and its subclasses are in com.arc_e_tect.book.sedr.mfeadapter.domain.exception.
  PrefixStrippingRoutingStrategy takes the context path and PathMappingRoutingStrategy the path
  mappings, instead of MfeAdapterProperties. TokenRelay.relay takes OutboundHeaders instead of
  Spring's HttpHeaders; a relay that only calls set(name, value) compiles unchanged.

## [0.0.3](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.0.2...mfe-adapter-v0.0.3) (2026-12-21)

### ✅ Tests

* **reference-app:** gate the component tests on mutation of the framework, at 90% ([#130](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/130)) ([9875e6a](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/9875e6a066a2963e8ea775d8e27112110f74414a)), references [#130](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/130)
* **examples:** gate the examples on mutation, test every plug point's auto-configuration ([#132](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/132)) ([4a0c123](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/4a0c1230565634747bdc1aefef2aed31bf3610f1)), references [#132](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/132)

### 🐛 Bug Fixes

* **mfe-adapter:** count an inner token without an expiry as expired, as the framework does ([#133](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/133)) ([bc2a471](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/bc2a471040405ff3b954273c57a55192acee7c12)), closes [#129](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/129), references [#133](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/133)

## [0.0.2](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.0.1...mfe-adapter-v0.0.2) (2026-12-20)

### ✅ Tests

* **mfe-adapter:** gate the framework's tests on mutation, at 100% ([#127](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/127)) ([648d939](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/648d939b43cee8fb830cae1a4d05d8a9e0f7a28b)), references [#127](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/127)

### 🐛 Bug Fixes

* **mfe-adapter:** give the login's registration the grant type authorization_code when it has none ([#128](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/128)) ([014d283](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/014d283108488b2e2913a96476694dba0850db3b)), closes [#126](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/126), references [#128](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/128)

## [0.0.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfe-adapter-v0.0.0...mfe-adapter-v0.0.1) (2026-12-19)

### ✅ Tests

* **mfe-adapter:** split the framework's tests into a suite per test level ([#121](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/121)) ([649cac1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/649cac14cb1ecb1bca53b3b3e35bca6b2d39ee82)), references [#121](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/121) [#26](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/26)

### 🐛 Bug Fixes

* **mfe-adapter:** apply the login only to the chains that ask for it ([#123](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/123)) ([95fd647](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/95fd6476387b155481225ff1920a8513bdca1d00)), closes [#122](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/122), references [#123](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/123)
* **mfe-adapter:** keep new tokens with a session store that saves the whole session ([#125](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/125)) ([6d79632](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/6d79632a6b0862b044a7a207c190b1521b440e38)), closes [#124](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/124), references [#125](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/125)

### 👷 CI/CD

* release every project on its own, with its own semantic version ([#117](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/117)) ([4917d39](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/4917d39630e9daed8ca0ebf4f11570cc630b511c)), closes [#25](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/25), references [#117](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/117)

### BREAKING CHANGE

* **mfe-adapter:** an MFA with a chain of its own calls oidcLogin.applyTo(http)
  instead of oidcLogin.customize(http).
