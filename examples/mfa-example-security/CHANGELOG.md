# [0.5.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-security-v0.4.1...mfa-example-security-v0.5.0) (2026-12-23)

### 🐛 Bug Fixes

* **mfe-adapter:** check the inner token's issuer, audience and type ([#175](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/175)) ([17f42f6](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/17f42f6c0a37edefcbbd525e6e0a74a3ffc6242c)), closes [#174](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/174), references [#175](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/175)

### BREAKING CHANGE

* **mfe-adapter:** with token exchange on, the MFA needs mfe-adapter.authorization-service.issuer and mfe-adapter.authorization-service.audience, and accepts only inner tokens of the type at+jwt unless mfe-adapter.authorization-service.token-types names others.

## [0.4.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-security-v0.4.0...mfa-example-security-v0.4.1) (2026-12-23)

### 🐛 Bug Fixes

* **mfa-example-security:** answer redirects behind the gateway with 302, as the API description says ([#173](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/173)) ([e82f99c](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/e82f99cf9fc9faf17591903829d5abf67b815e75)), closes [#159](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/159), references [#173](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/173)
* **mfe-adapter:** build the examples' images from source again, without the framework's gradle.properties ([#165](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/165)) ([c17a8f8](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/c17a8f8fda3a84ccffd9bef94b85cb36f5ca3532)), closes [#164](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/164), references [#165](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/165) [#162](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/162)

# [0.4.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-security-v0.3.0...mfa-example-security-v0.4.0) (2026-12-22)

### 🐛 Bug Fixes

* give the framework the coordinates com.arc-e-tect:mfe-adapter and packages of its own below com.arc_e_tect.mfa ([#162](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/162)) ([68b004e](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/68b004e9aaec41f0bcec252ed7e31acc3816beea)), closes [#37](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/37), references [#162](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/162) [#37](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/37)

### BREAKING CHANGE

* the framework's coordinates are com.arc-e-tect:mfe-adapter instead of com.arctect:mfe-adapter, and its package is com.arc_e_tect.mfa.framework instead of com.arc_e_tect.book.sedr.mfeadapter.

# [0.3.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-security-v0.2.2...mfa-example-security-v0.3.0) (2026-12-22)

### ✨ New and updated features

* **examples:** log out at Keycloak too in the security example, and let Keycloak log users out at the MFA ([#160](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/160)) ([204d53b](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/204d53b4c0489a8f767c1e8bebd56c4e9ba037d3)), references [#160](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/160)

## [0.2.2](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-security-v0.2.1...mfa-example-security-v0.2.2) (2026-12-22)

### 🐛 Bug Fixes

* **examples:** show why the security example's Relationships tab failed a request ([#153](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/153)) ([ff8f1ab](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/ff8f1abc9057762f29330cd367ee33df4b15497f)), references [#153](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/153)

## [0.2.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-security-v0.2.0...mfa-example-security-v0.2.1) (2026-12-22)

### 🐛 Bug Fixes

* **examples:** load the security example's API key at runtime, and treat API keys as confidential ([#150](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/150)) ([a1b216b](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/a1b216b3fd45f98c26f7cf4718be2ff6c4d29976)), closes [#83](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/83), references [#150](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/150)

# [0.2.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-security-v0.1.0...mfa-example-security-v0.2.0) (2026-12-22)

### 🐛 Bug Fixes

* **examples:** build the same stack every time, fail a broken build, and give every example its own names ([#143](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/143)) ([de1564f](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/de1564ff36d8bc682c00f4c2939147bb67146203)), closes [#33](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/33), references [#143](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/143)
* expose only health, remove the H2 console, and let Flyway own Family Ties' schema ([#144](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/144)) ([97a8d16](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/97a8d166c651b4e676474c8cb937de6baf33187a)), closes [#34](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/34), references [#144](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/144)
* **examples:** lint the API descriptions with a Redocly configuration that works ([#148](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/148)) ([f6875b9](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/f6875b9d9c232bd88036ce1f612829b5f0622d6a)), closes [#77](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/77), references [#148](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/148)

### 📝 Documentation

* make the documentation describe this repository ([#145](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/145)) ([d703bcf](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/d703bcf0c5a9406be2d62e6ba8e91ea9e0589fb3)), closes [#35](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/35), references [#145](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/145)

### BREAKING CHANGE

* a Family Ties database whose tables an earlier version
  created through Hibernate needs a one-time Flyway baseline
  (SPRING_FLYWAY_BASELINE_ON_MIGRATE=true, SPRING_FLYWAY_BASELINE_VERSION=1).
  The reference app and the examples no longer expose /actuator/info and
  /actuator/metrics on the application port.

# [0.1.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-security-v0.0.1...mfa-example-security-v0.1.0) (2026-12-21)

### ✨ New and updated features

* **mfe-adapter:** answer a malformed request with 400; examples' transformers decide by content type ([#140](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/140)) ([84012bd](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/84012bda8e99d0d9962f0856cb0fbaa7ad50928d)), closes [#29](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/29), references [#140](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/140) [#29](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/29)
* **mfe-adapter:** log out according to the OpenID Connect standards ([#141](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/141)) ([2aa9aa2](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/2aa9aa2b04070d85b03f94742add48624aa75547)), closes [#30](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/30), references [#141](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/141)

### BREAKING CHANGE

* **mfe-adapter:** AuthenticationController is removed; OidcLogout adds the logout to a chain.
  A failing LogoutUserUseCase no longer answers 503: it is logged and the logout completes.
  Spring Security's logout also expires the CSRF token's cookie.

## [0.0.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/mfa-example-security-v0.0.0...mfa-example-security-v0.0.1) (2026-12-21)

### ♻️ Refactorings

* **mfe-adapter:** point the dependencies inwards, and keep Spring out of the domain ([#134](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/134)) ([5ff786d](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/5ff786dc80d325d86c2abad74621e46503244fa2)), closes [#27](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/27), references [#134](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/134)

### ✅ Tests

* forbid dto packages in the framework and the example MFAs ([#136](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/136)) ([19d585e](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/19d585e456cd9ca7c7495d422fa9fb76f39f98b9)), closes [#58](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/58), references [#136](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/136) [#76](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/76) [#58](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/58) [#27](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/27)
* **examples:** gate the examples on mutation, test every plug point's auto-configuration ([#132](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/132)) ([4a0c123](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/4a0c1230565634747bdc1aefef2aed31bf3610f1)), references [#132](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/132)

### 👷 CI/CD

* release every project on its own, with its own semantic version ([#117](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/117)) ([4917d39](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/4917d39630e9daed8ca0ebf4f11570cc630b511c)), closes [#25](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/25), references [#117](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/117)
* run only the jobs that a pull request's changes need ([#138](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/138)) ([5a54a87](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/5a54a87aa77c6863317d3836d6c96c2f0a7e05fd)), closes [#137](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/137), references [#138](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/138)

### BREAKING CHANGE

* **mfe-adapter:** ApiKeyScope is in com.arc_e_tect.book.sedr.mfeadapter.domain.model, and
  MfeAdapterException and its subclasses are in com.arc_e_tect.book.sedr.mfeadapter.domain.exception.
  PrefixStrippingRoutingStrategy takes the context path and PathMappingRoutingStrategy the path
  mappings, instead of MfeAdapterProperties. TokenRelay.relay takes OutboundHeaders instead of
  Spring's HttpHeaders; a relay that only calls set(name, value) compiles unchanged.
