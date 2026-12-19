# PS4 MOBILE MANAGER

Native Android foundation for organizing legally owned PKG files. Phase 1 indexes SAF documents without copying or deleting originals. The transfer, installer and device screens report their actual availability.

## Build

Install JDK 17, Android SDK Platform 36, and Build Tools 35.0.0 in Android Studio. Set `ANDROID_HOME` or let Studio create `local.properties`. Run `./gradlew :app:assembleDebug` (Windows: `gradlew.bat :app:assembleDebug`). The APK, if built, is generated under `app/build/outputs/apk/debug/`; it is not tracked. Install with Android Studio or `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

Minimum **API 26 (Android 8)** limits the legacy support matrix and provides a baseline for future foreground transfers and notification channels. Compile/target **API 36 (Android 16)** uses modern platform behaviors rather than relying on legacy storage or background exemptions. Device coverage is not yet verified. Android 13+ uses system per-app locale persistence; earlier releases use AppCompat persistence.

See [architecture](ARCHITECTURE.md), [roadmap](DEVELOPMENT_ROADMAP.md), [status](FEATURE_STATUS.md), [tests](TESTING_REPORT.md), and [changelog](CHANGELOG.md).

CI runs `:app:assembleDebug`, `:app:testDebugUnitTest`, and `:app:lintDebug` separately. After all three pass, download `ps4-mobile-manager-debug` from the workflow run. A green workflow does not replace device testing.

Phase 2 Task 1 adds searchable PKG index pages and manual device profiles. Removing an entry never deletes its source. The explicit connection test sends one read-only request to the configured NextGen service on a trusted LAN; it does not attempt transfers, installation, or firmware checks.
