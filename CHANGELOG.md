# Changelog

## 0.1.0 — Phase 1 foundation

- Added native Kotlin/Compose navigation, dark theme and Arabic/English localization.
- Added read-only SAF indexing, Room persistence and locale settings.
- Added transfer and console boundaries, bounded OkHttp configuration, and upstream research.
- Added Gradle wrapper and debug CI configuration. No APK is tracked.

## Phase 1 stabilization

- Replaced the deprecated SDK setup with v4 and explicit API 36/build-tools 35.0.0 packages.
- Added separate build, JVM test and lint gates, failure diagnostics, and downloadable APK/report artifacts.
- Pinned the wrapper distribution checksum and added a JVM regression test for the unverified console capability state.
