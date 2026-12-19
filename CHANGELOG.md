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

## Phase 1 real-device verification milestone

- Recorded user-observed Debug APK launch, Dashboard display, and six-section navigation on Redmi Note 13 Pro 4G.
- Recorded PKG library entry persistence across navigation and app relaunch, preservation of the original PKG location, and Arabic selection persistence across restart.
- Documentation only. PS4 connectivity, transfer, installation, and console compatibility were not tested; Phase 2 was not started.

## Phase 2 / Task 1

- Added bounded PKG library pages, filename search, size sorting, index-only removal, read-access checks and explicit document reauthorization.
- Added Room-backed manual device profiles and an explicit read-only NextGen system probe. No discovery, transfer or installation.

## Phase 2 / Task 2

- Added emulator CI with a same-signer Phase 1-to-current in-place upgrade fixture and a Room migration/integrity check.
- Added test-APK-only Android grant, unavailable document, reauthorization and original-file preservation coverage.
- Documented debug signing discontinuity and safe testing using disposable data. No transfer or installation features added.

## Phase 2 / Task 3

- Captured compiled manifests, package/provider registration and emulator diagnostics for the Android SAF test.
- Removed the test provider's dependency on Kotlin runtime classes in its standalone process. The recovery test checks Android-enforced revocation, a newly persisted URI, transactional index replacement and unchanged original bytes.

- Verified the Task 3 CI run: five JVM tests and four connected emulator tests passed, including the previously failing Android SAF grant and recovery scenario.

## Phase 2 / Task 4

- Added a separate **PS4 MOBILE MANAGER QA** package and side-by-side emulator verification gate. Existing app identity and Room schema are unchanged.
- Added APK identity, certificate and checksum evidence, and a Redmi checklist using only disposable test data. No transfer or installation functionality added.

- Verified side-by-side emulator installation, QA cold launch, and database isolation; published the QA artifact after all Android CI gates passed.

## Task 08 — signing continuity and update gate

- Audited historical CI certificates and documented recovery, verification and release authorization. No production signing key or secrets were created or configured.
- Added a package/signer/version gate and emulator checks for an actual imported fixture, its OS-persisted URI permission, and launch after upgrade. CI Debug artifacts are labeled test-only.

- Verified the in-place debug update with a genuinely persisted URI grant on API 35. Five JVM and five emulator tests passed across the pre- and post-update stages. Production distribution remains blocked.
