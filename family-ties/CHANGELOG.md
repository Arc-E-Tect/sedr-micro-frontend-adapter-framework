## [0.1.3](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/family-ties-v0.1.2...family-ties-v0.1.3) (2026-12-22)

### 🐛 Bug Fixes

* **family-ties:** give the database a password of its own, not the keystore's ([#157](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/157)) ([54b260b](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/54b260bab767454d343c908e266424a14591202a)), references [#157](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/157)

## [0.1.2](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/family-ties-v0.1.1...family-ties-v0.1.2) (2026-12-22)

### 📝 Documentation

* make the secrets policy describe this repository ([#147](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/147)) ([c650306](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/c65030650c75a854d9c179b01f05779cf859aa0d)), closes [#146](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/146), references [#147](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/147)

## [0.1.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/family-ties-v0.1.0...family-ties-v0.1.1) (2026-12-22)

### 📝 Documentation

* make the documentation describe this repository ([#145](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/145)) ([d703bcf](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/d703bcf0c5a9406be2d62e6ba8e91ea9e0589fb3)), closes [#35](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/35), references [#145](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/145)

# [0.1.0](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/family-ties-v0.0.1...family-ties-v0.1.0) (2026-12-22)

### 🐛 Bug Fixes

* **examples:** build the same stack every time, fail a broken build, and give every example its own names ([#143](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/143)) ([de1564f](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/de1564ff36d8bc682c00f4c2939147bb67146203)), closes [#33](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/33), references [#143](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/143)
* expose only health, remove the H2 console, and let Flyway own Family Ties' schema ([#144](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/144)) ([97a8d16](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/97a8d166c651b4e676474c8cb937de6baf33187a)), closes [#34](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/34), references [#144](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/144)

### BREAKING CHANGE

* a Family Ties database whose tables an earlier version
  created through Hibernate needs a one-time Flyway baseline
  (SPRING_FLYWAY_BASELINE_ON_MIGRATE=true, SPRING_FLYWAY_BASELINE_VERSION=1).
  The reference app and the examples no longer expose /actuator/info and
  /actuator/metrics on the application port.

## [0.0.1](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/compare/family-ties-v0.0.0...family-ties-v0.0.1) (2026-12-21)

### ✅ Tests

* **examples:** gate the examples on mutation, test every plug point's auto-configuration ([#132](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/132)) ([4a0c123](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/4a0c1230565634747bdc1aefef2aed31bf3610f1)), references [#132](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/132)
* **family-ties:** gate the unit and component tests on mutation, at 90% ([#131](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/131)) ([8505701](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/8505701e8c30c97899275776d2e71cb3949a3b64)), references [#131](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/131)

### 👷 CI/CD

* release every project on its own, with its own semantic version ([#117](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/117)) ([4917d39](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/commit/4917d39630e9daed8ca0ebf4f11570cc630b511c)), closes [#25](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/25), references [#117](https://github.com/Arc-E-Tect/sedr-micro-frontend-adapter-framework/issues/117)

# Changelog

All notable changes to the Family Ties project will be documented in this file.

This project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).
