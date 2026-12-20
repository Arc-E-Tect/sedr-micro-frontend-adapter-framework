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
