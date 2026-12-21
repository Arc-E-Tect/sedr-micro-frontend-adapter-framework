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
