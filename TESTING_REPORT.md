# Testing report

- Gradle wrapper downloaded and started Gradle 8.11.1. The initial attempt did not produce an APK; see the successful CI evidence below. No launch was verified during the initial workspace attempt.
- This workspace has no configured Android SDK. No emulator or real PS4 testing was performed.
- Upstream repository README, API headings, release metadata and license metadata were checked. No PS4 endpoint was contacted.

## Remaining device checks

1. Verify system Back behavior separately.
2. Verify visual RTL/LTR behavior separately and switch back to English and then system language.
3. Check duplicate selection, invalid suffixes, provider rejection, and whether the persisted URI grant still permits reading after a device reboot. A visible library entry alone does not establish continued file access.
4. Verify narrow and expanded window layouts, process recreation, and accessibility font scaling. Validate OTG/providers separately.
5. Verify unavailable console features do not start network traffic or report fake progress.

## Task 02: CI investigation

[Original failed run](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50467637406): the setup action executed `sdkmanager tools`, which logged `Warning: Failed to find package 'tools'` and exited 1 before Gradle ran. The license step completed; it was not the cause. The replacement workflow explicitly installs API 36 and Build Tools 35.0.0, and does not request the obsolete `tools` package.

The JVM regression test covers the NextGen adapter's `NotChecked` result only. It does not verify Android startup, navigation, locale behavior, persisted SAF grants, Room persistence, or original-file integrity. Those require a device or emulator; this workspace has no emulator or `/dev/kvm` available.

[First stabilization run](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50468309893): SDK setup and toolchain verification passed. Assembly stopped during Gradle configuration because the runner could not resolve the KSP `2.1.21-2.0.1` plugin marker. No APK was generated; tests and lint were skipped. The follow-up uses KSP `2.1.21-2.0.2` for Kotlin 2.1.21 and checks Maven Central first for plugin resolution.

## Verified build evidence

[Successful run 50468433626](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50468433626), code commit `51bef47a06ccf570cb948b8bc54480e55b07d2d5`: `assembleDebug`, `testDebugUnitTest`, and `lintDebug` all succeeded. The downloaded XML report records one JVM test, zero skipped, zero failures and zero errors. The downloaded [APK artifact](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50468433626/artifacts/17301639555) contains `app-debug.apk` (11,625,032 bytes, SHA-256 `fb33446b8de90ce2e6f322aad0aa688c1cd9c186375c4fb56c8b43171df2f023`). [Verification reports](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50468433626/artifacts/17302231356) contain the full lint and test output. No runtime/device acceptance is implied.


## Task 03: user-observed real-device acceptance

Device: **Redmi Note 13 Pro 4G**. The user manually tested an installed Debug APK and reported the observations below. This is user-provided device evidence, separate from CI; the Android version and exact APK build identifier were not reported.

1. The installed Debug APK launched successfully on the phone.
2. Dashboard opened and displayed correctly.
3. PKG Library opened and displayed an imported PKG file.
4. The imported entry remained visible after navigating away and returning.
5. The entry remained visible after fully closing and reopening the app.
6. Navigation between all six main sections worked.
7. Arabic could be selected and remained selected after restarting the app.
8. The original PKG remained in its original location after being added to the library.

This confirms the observed behavior on that device only. PS4 connectivity, PKG transfer, installation, and real-console compatibility were not tested. No Phase 2 work was performed.

## Phase 2 / Task 1 qualification

New JVM tests exercise endpoint validation, the exact bodyless system GET, redirect refusal and a bounded timeout with a mock HTTP server. Device acceptance from Phase 1 predates these changes. Verify migration using a populated v1 installation, duplicate imports, index removal with same source path and checksum, revoked/missing documents, picker cancellation, failed replacement leaving the old index, successful reauthorization, and Arabic layout on hardware. No real-console check has been performed.

[First Task 04 CI run](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50469758031) on `9a91780b5b2f14be4ac43ba0b45d9af83a0bdf2b`: debug assembly, JVM tests, and lint passed. The downloaded reports show five JVM tests passed and lint reported zero errors and 14 warnings. The v2 schema in that report was reviewed: the existing `packages` table is unchanged and the `devices` table matches the migration. The generated v2 schema is checked in.

Android instrumentation tests were added for duplicate keys, Room-only removal against a sentinel file, missing grants and transactional index replacement. They require an emulator or device and were not run here. The replacement transaction test does not simulate a real provider granting a new URI. Cross-build debug APK updates also require compatible signing keys; do not uninstall a populated v1 app as a migration test.

## Phase 2 / Task 2: instrumentation and upgrade verification

CI uses a disposable API 35 x86_64 Google APIs emulator. It builds the Phase 1 baseline and the current APK with a shared runner-local debug signer, seeds an exact v1-schema Room fixture, sets Arabic as the app locale, installs the new APK in place, and runs `connectedDebugAndroidTest`. The instrumentation fixture provider is shipped only in the test APK and exercises Android's real persisted URI grant API without manipulating personal files or using the system picker UI. Results are published in the workflow artifacts; this configuration is not a real-device test.

### Signing safety

Two previously downloaded CI artifacts have different SHA-256 signing-certificate fingerprints: Phase 1 `08c3024b41b54667a68552071bb1ba828aab10376752108f573a98aa397157f0`; Task 04 `87cf85bec3a2b03264aab22da6f7dc2f32cb995588f784e65c417dafe55108b5`. The CI debug signer is not a distribution identity. Do not uninstall the existing app or install a candidate over real data until its certificate and version code are confirmed compatible with the installed build. Test on an emulator or a spare device with disposable data. An approved signing setup for in-place upgrades must reuse the original signing identity without committing its key. Same-signer emulator evidence does not prove a user's installed APK can be upgraded.

[Initial Task 05 run 50471046263](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50471046263): assembly, JVM tests, lint, candidate APK upload, and baseline APK assembly succeeded. The KVM preflight exited 1 before the emulator started, so **no instrumentation tests ran**. CI now compiles the instrumentation APK independently and attempts software emulation when `/dev/kvm` is missing; it still fails if the emulator or tests cannot run. The first Task 05 artifact signer (`03aacbfd117690f2bf9fd6c5066c03aef0c69186ae74a57f5a183143a299b344`) differs from both previously inspected APKs.

[Second Task 05 run 50471404348](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50471404348): app assembly, JVM tests, lint and baseline assembly passed. Instrumentation APK compilation failed because RoomDatabase exposes `close()` but does not implement `Closeable`; the older device tests used `.use` too. Replaced those calls with explicit `try/finally` closure. Emulator instrumentation did not run in this attempt. Its candidate certificate (`ca050ae8a3a0df9fe6ab2923a063d12a5ffb1f761c1d51dc6c8f6798ef4b2a43`) also differs from the prior candidates.

[Third Task 05 run 50471725962](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50471725962) booted the API 35 emulator in software mode and executed four connected tests: three passed, one failed, none skipped. The passing tests covered the v1→v2 migration, SQLite integrity, opening the migrated database again, new profile persistence, duplicate URI handling, index-only removal, and missing/conflicting index handling. The actual same-signer `adb install -r` succeeded and the OS reported `[ar]` before and after. The SAF test failed at fixture-provider setup before a document grant was issued. The follow-up separates the shell-only control path from the protected document path and captures shell stderr. The independently delivered APK used certificate `bb6f69da6837d65721c1f72a2f44670d4e5d80e2f54a9105963e177a4bd6b0a4`; it is not interchangeable with the previous artifacts.

[Fourth Task 05 run 50472457652](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50472457652) again passed build/JVM/lint and passed three of four connected tests. The SAF shell call still produced no readable fixture response. The latest fixture replaces the shell pipe with a synchronous `ContentResolver.call` restricted to the debug app's UID and adds explicit test/debug-only package visibility. The fourth-run candidate certificate (`6fdced14b34d5f0c7d28e3acee4bde40f86a41571d48497e611942e6b0ca3415`) differs from all earlier downloaded builds.

### Latest verified Task 05 results

[Run 50473067882](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50473067882), code commit `c5dc3c1c36c121e0e366e22166f8d364422dec37`: debug assembly and test APK assembly succeeded; five JVM tests passed; lint completed with zero errors and 16 warnings. On the API 35 emulator `connectedDebugAndroidTest` ran four tests: three passed, one failed, zero skipped. `GrantRecoveryTest` failed before obtaining a URI grant (`Unknown authority com.ps4mobile.manager.test.grantfixture`); provider-backed revocation, reauthorization and continued reading are not verified. The fixture-path issue remains open and leaves the workflow red.

The emulator successfully installed the same-signed upgrade in place, preserved the Arabic system app locale and migrated the populated v1 fixture database. No v1 device profiles existed; a v2 profile was saved and reopened after migration. The passing library tests verified deduplication and that removing the Room row did not alter the fixture file bytes.

[Debug APK](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50473067882/artifacts/17303653553) and [reports](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50473067882/artifacts/17303424835) are available. The candidate and baseline signer verified by `apksigner` for this run is `87aa3a68bb23c721c7796cf1669d992cd685091ddc1d5a665f9a32def041874c`. It does not match either earlier distributed APK; do not attempt an in-place upgrade from those artifacts or uninstall an existing user installation to bypass the signature mismatch. No real-device test or real-console test was run for this task.

## Phase 2 / Task 3: SAF fixture diagnosis

[Diagnostic run 50474322757](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50474322757) published merged and binary APK manifests, package-manager records, instrumentation registration and emulator logs. The exported provider and `com.ps4mobile.manager.test.grantfixture` authority were present and registered to `com.ps4mobile.manager.test`; `AndroidJUnitRunner` correctly targeted `com.ps4mobile.manager`. The target manifest contained the provider visibility query. The provider's standalone test-APK process crashed on startup with `NoClassDefFoundError: kotlin/jvm/internal/Intrinsics` in `GrantFixtureProvider.<clinit>`; this was not an authority typo or a missing manifest registration.

The fixture now uses Java without a Kotlin runtime dependency in its standalone process. Its file endpoints remain protected by the framework, and control calls are restricted to the app UID. The test uses actual persistable grants, verifies that a revoked URI cannot be opened, and reauthorizes to a different URI before updating Room and verifying the unchanged source bytes. It does not automate the system document-picker UI.

### Task 3 verified result

[Green run 50475007032](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50475007032) on code `78352cd7e8191326bfb924606dd84e5ad1587bb5` passed `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `assembleDebugAndroidTest`, and `connectedDebugAndroidTest`. Downloaded XML reports show **5 JVM tests and 4 API 35 emulator tests passed, zero failures, zero errors, zero skipped**. Lint reported zero errors and 16 warnings. All nine tests executed, including provider-backed SAF recovery, v1→v2 Room migration and integrity, device-profile persistence, duplicate URI handling, conflicting replacement protection and source preservation. The provider-backed case exercised real Android grants and a protected document, not the system picker UI.

`apksigner` verified the matching baseline and candidate certificate SHA-256 `0275bbf750be32bead5b07f788fda3a16360b124ce14c15b27932ab25750635e`. The in-place emulator upgrade retained `[ar]`. This signer differs from previous CI artifact signers; do not replace or uninstall a user's current installation for this test. No real-device or console tests were performed in Task 3.

[APK artifact](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50475007032/artifacts/17304757658) (APK SHA-256 `ce79dbaf54f1d95ee97792b99a805084fd13e599ac2fe7fb8a7a3f470ddd9024`) · [Test reports and emulator diagnostics](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50475007032/artifacts/17305070805).

## Task 07: parallel-install Redmi QA build

QA is `com.ps4mobile.manager.qa`, launcher label **PS4 MOBILE MANAGER QA**. The existing app ID remains `com.ps4mobile.manager`. The QA build reuses the production Room schema and app code; Android's separate package sandbox provides a separate `library.db`, locale/settings and URI-grant identity. Backup remains disabled. QA uses the existing CI default debug signing configuration; no signing secrets, keystores, or private keys are included in the project or artifacts. Do not interpret CI signing as continuity with a prior APK. The CI script verifies APK identity, certificate and SHA-256, then verifies side-by-side installation and database isolation on the disposable emulator before publishing the QA APK.

### Redmi Note 13 Pro 4G — manual QA only

1. Download the `ps4-mobile-manager-redmi-qa` artifact and extract `app-qa.apk`. If Android asks to update or replace the existing app, or an earlier QA app, cancel and report it. Do not uninstall either app or clear app data. Confirm the original icon is still present and that **PS4 MOBILE MANAGER QA** is a separate icon.
2. Launch **QA** only. Confirm Dashboard opens and the library starts empty on a first install. Visit all six destinations; check that navigation and scrolling stay responsive, with no crash or freeze.
3. In Settings select Arabic. Fully close and reopen **QA**; confirm the Arabic selection and RTL layout. Optionally switch back to English and check LTR again.
4. Make independent, disposable `.pkg` test files in a separate phone folder. The library indexes metadata, so small synthetic files with a `.pkg` extension suffice. Import only these files through the picker; vary names and sizes, and keep a copy of each fixture. Reopen QA and confirm entries persist. Test filename searches, both sort modes and duplicate selection. If validating the page boundary, import at least 51 disposable entries individually, clear the search and verify Next/Previous; otherwise report pagination as not tested.
5. Use **Remove from library** on one disposable indexed entry only. Verify the row disappears but the fixture is still present with the same size and contents. Do not select or remove a personal entry in either app.
6. Use another disposable fixture for SAF recovery. Confirm **Check access again** reports readable. Move or temporarily hide only the test fixture so its provider no longer resolves the indexed URI. Recheck access; verify the unavailable row stays visible. Re-select the fixture using **Select document again** and verify read access and persistence after restart. Some providers keep a URI valid after moving a file; if it never becomes inaccessible, record recovery as not reproduced on that provider. Never revoke all app data or manipulate personal files.
7. Create a QA-only device profile such as `QA fixture` with `192.0.2.10:12800`. Restart and confirm persistence, edit it, restart to verify the edit, and remove it. Do not press the connection test or connect to, reconfigure, or modify your PS4.
8. Reopen QA and confirm final library/profile state. Optionally open the original app read-only to confirm its existing entries are still present; do not edit them. Report any crashes, freezes, failed steps, and checks not performed.

Physical Redmi results had not been collected at this milestone; see Task 10 for the later user report.

[Initial Task 07 workflow](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50479442947) passed debug assembly, JVM tests, lint and QA assembly. APK verification initially rejected the SDK tool's `allowBackup=false` text representation because the assertion expected a numeric format; the packaged manifest actually had backup disabled. The parser now accepts the exact textual or typed false value. No emulator test or QA upload ran in that attempt.

[Second QA workflow](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50479826513) verified the packaged QA identity, fingerprint and checksum and passed all five JVM and four connected tests. Coexistence was then blocked by AGP removing its target package during test cleanup on the disposable emulator (`run-as: unknown package`). The coexistence check now runs before connected-test cleanup. No QA artifact was released from the second workflow.

### Verified QA release candidate

[Green workflow 50480486583](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50480486583) tested code `a98a1c2d320c7d2c11c73d2076420c3706530bbf`. `assembleDebug`, `assembleQa`, `testDebugUnitTest` (5 passed), `lintDebug` (0 errors, 16 warnings), `assembleDebugAndroidTest` and `connectedDebugAndroidTest` (4 passed, 0 failed, 0 skipped) succeeded. The connected tests target the existing debug package; the QA artifact itself was separately installed and cold-launched alongside it on the API 35 emulator. Both packages remained installed, with different UIDs (10209 and 10211); QA created a new database, could not read the existing database, and did not change its SHA-256.

- Package: `com.ps4mobile.manager.qa`; label: **PS4 MOBILE MANAGER QA**.
- Signing certificate SHA-256: `0f834583c2db0c1cb9ca4c5fb8dd9d593bf814ec5b52a122478661974dc4343d`.
- APK SHA-256: `0e331de0087c0b3feae5ff6c3307f2dd614b92ec66fb7c869fb635ee3fe0d850`, independently checked after download.
- [QA APK artifact](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50480486583/artifacts/17307136411) · [Evidence and test reports](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50480486583/artifacts/17307400691).

This does not establish an upgrade path for an existing APK and does not constitute physical Redmi or PS4 validation. Install only the QA artifact and only as a new package, with disposable fixtures.

## Task 08: signing audit and update validation

No GitHub production releases or signing workflow were identified. The checked-in Gradle configuration has no custom production signer; `debug` uses AGP's default runner-local certificate and `qa` inherits it. The actual installed Redmi certificate was not inspected. Public certificate SHA-256 evidence from previous APK artifacts:

| Evidence | Package | Signer SHA-256 |
|---|---|---|
| Phase 1 debug (run 50468433626) | `com.ps4mobile.manager` | `08c3024b41b54667a68552071bb1ba828aab10376752108f573a98aa397157f0` |
| Task 04 debug (run 50470097819) | `com.ps4mobile.manager` | `87cf85bec3a2b03264aab22da6f7dc2f32cb995588f784e65c417dafe55108b5` |
| Task 05 debug (run 50473067882) | `com.ps4mobile.manager` | `87aa3a68bb23c721c7796cf1669d992cd685091ddc1d5a665f9a32def041874c` |
| Task 06 debug (run 50475007032) | `com.ps4mobile.manager` | `0275bbf750be32bead5b07f788fda3a16360b124ce14c15b27932ab25750635e` |
| Task 07 QA (run 50480486583) | `com.ps4mobile.manager.qa` | `0f834583c2db0c1cb9ca4c5fb8dd9d593bf814ec5b52a122478661974dc4343d` |

The emulator workflow checks package, certificate and increasing version codes before installing. It imports a protected fixture and acquires a real persisted read grant in the Phase 1 app before applying the update, then checks that the migrated row, locale, grant, source bytes and app launch survive. The separately selected pre-upgrade instrumentation runs against v1; the remaining suite runs after upgrade. This is a fixture provider, not a physical system-picker test. The run reports establish which checks executed; no production signing or publication occurs. See [signing policy](SIGNING_POLICY.md) for the blocked production release gate and original-key recovery options.

### Verified Task 08 results

[Green GitHub Actions run 50481644539](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50481644539) tested `41ad5ff4d367c98ca04a86e70043351a2a26ddf2`. Both APKs had ID `com.ps4mobile.manager`, code `1 → 3`, and the same verified **CI-only** signer SHA-256 `71c4ce753fce8f9a1cb9dae3d812fd5fcfae8d264947c8372212358b135df4d8`. The gate rejected a non-increasing version. API 35 successfully installed the candidate in place, launched it, and preserved `[ar]`, the imported Room record and readable persisted URI grant; the fixture bytes matched. The v1→v2 schema and integrity checks and QA isolation also passed.

Debug, QA and instrumentation APK assembly passed; five JVM tests, one separately executed pre-update instrumentation test and four post-update connected tests passed, with zero failures or skips. Lint: zero errors, 16 warnings. [Download verification reports](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50481644539/artifacts/17307831103). No production update or user-device operation was performed. No production signing identity has been verified.

## Task 10: user-observed physical Redmi QA results

The user reported the following manual QA results on a **Redmi Note 13 Pro 4G** running the isolated QA app (`com.ps4mobile.manager.qa`). These are user observations on a physical phone, separate from the previously recorded emulator and CI evidence.

| # | Physical Redmi check | User-reported result |
|---|---|---|
| 1 | QA app installed and launched successfully | Passed |
| 2 | Cold launch | Passed |
| 3 | Dashboard | Passed |
| 4 | All six navigation destinations open | Passed |
| 5 | Arabic selection and RTL layout persist after restart | Passed |
| 6 | Disposable PKG import | Passed |
| 7 | Library entries persist after app restart | Passed |
| 8 | Filename search and sorting by name and size | Passed |
| 9 | Duplicate URI/file selection handling | Passed |
| 10 | Removing a library entry leaves the original file intact | Passed |
| 11 | Unavailable-file detection and reauthorization: the app showed the file as unavailable, and access returned after reselecting it | Passed |
| 12 | Dummy PS4 profile creation, editing, persistence after restart, and deletion | Passed |

**Installation exception:** The user reported accidentally deleting the original production app (`com.ps4mobile.manager`) while attempting to install QA. Physical side-by-side installation and preservation of the original installation are **not verified and are not marked passed**. QA installation success does not imply that the original app or its data was recovered. Side-by-side installation passed only in the previously documented emulator run. Production signing and update continuity remain blocked: the original signing identity was not verified or recovered, and the QA package is not a production update path.

No real PS4 connection, transfer, or PKG installation was tested. No new CI run or physical test was performed by the assistant for this documentation update.

## Task 11: read-only LAN connection foundation

Reviewed NextGen [v0.0.10 API reference](https://github.com/AldySan/ps4_remote_pkg_installer_nextgen/blob/v0.0.10/docs/API.md#get-apiv2system), [pinned port/title ID source](https://github.com/AldySan/ps4_remote_pkg_installer_nextgen/blob/v0.0.10/src/version.h), [upstream requirements](https://github.com/AldySan/ps4_remote_pkg_installer_nextgen/tree/v0.0.10#requirements), and [GoldHEN service list](https://github.com/GoldHEN/GoldHEN). NextGen is a separately running service; GoldHEN's documented FTP, BinLoader and Klog services are not its system API and are not contacted. The app sends one bodyless `GET /api/v2/system` on explicit request only, default port `12800`. This endpoint does not report the PS4 firmware or GoldHEN version. Firmware, GoldHEN and installation all remain `NotChecked`; reported 10.01 is user context, not API evidence.

The default client permits local/private addresses only, with no proxy or redirects and no automatic retry. Connect/read/overall limits are 3/4/7 seconds; cancel aborts the call, and retry requires a tap. Time is measured to HTTP response headers and is only shown if HTTP responds. Diagnostics include only outcome category, numeric status and duration; no endpoint, private addresses, credentials, response body or exception string. Cleartext HTTP does not authenticate the responder. Use a trusted LAN only.

### Physical Redmi-to-PS4 procedure (pending user report)

1. Use only the isolated `com.ps4mobile.manager.qa` build. If Android asks to replace any installed app, including an existing QA build, cancel and report it. Do not uninstall, clear data or attempt a Debug production update. If the existing QA certificate differs, use a separate test device or a clean emulator; do not force the update.
2. If a separately configured NextGen service is **already running** on the owned console, use its displayed LAN address and port. Do not start/modify services, install anything, execute payloads or change PS4 settings for this test. If the service is not already running, record it as unavailable/not tested.
3. Connect the Redmi to the same trusted non-guest LAN. Use the known LAN IP, preferably numeric IPv4; mobile internet is not required. Do not enable port forwarding. In **PS4 Devices**, create a manual profile using the displayed address and documented port (default 12800).
4. Tap **Test read-only connection**. Record the displayed category, HTTP status, response time, and optional reported NextGen version, but do not share the private IP. Only a matching system response counts as service reported. A timeout, refusal, nonmatching HTTP response or a saved profile does not confirm compatibility. Optionally tap Retry once; if checking cancellation, use a pending request and tap Cancel without sending any other commands.
5. Report the outcome. No PKG, install, download, upload, delete, launch, or write request should be sent. If firmware/GoldHEN remain `NotChecked`, that is expected. Emulator/JVM tests do not substitute for this physical report.

[Initial Task 11 run](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50484229700) stopped at compile because the pinned OkHttp `Dns` type is not a SAM constructor. The follow-up uses an explicit interface implementation; no checks from that initial run are reported as passed.

[Second Task 11 run](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50484511854) assembled debug successfully, then passed 8/10 JVM tests; refusal classification and cancel/retry failed. The follow-up checks nested socket causes, disables connection reuse for manual attempts and uses an explicit IPv4/delayed-response cancellation fixture. The failed run did not publish a QA APK.

### Verified Task 11 automation

[Green workflow 50484863398](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50484863398) tested `822830d6db50d9987de194474f4d8f8059df8e54`. Debug/QA/instrumentation builds passed, 10 JVM tests passed, and 5 emulator instrumentation tests passed (one pre-update, four after); zero tests failed or were skipped in these stages. Lint reported 0 errors and 16 warnings. JVM coverage included malformed/oversized HTTP content, invalid IP, closed loopback port, injected no-route failure, timeouts, cancel/retry, positive documented response and blocked redirect. The console itself was not contacted by CI or by the assistant.

[QA APK](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50484863398/artifacts/17308707731) · [Reports](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50484863398/artifacts/17308249955). APK SHA-256 `1fc0d18f55ce2e86348a84d7890a7974820f27ee3a13986b58836bc4fa092060`; QA debug certificate SHA-256 `3962846b0c701a326a1e8b803ad649c5299f2015e41f23219b8921161406407c`, different from the previously supplied Task 09 QA signer. Do not replace or remove the installed QA app for this test. There is no verified production update path.

## Task 12: isolated PS4 Connection Test APK

The dedicated `connectionTest` build installs as `com.ps4mobile.manager.connectiontest` and shows the label **PS4 MOBILE MANAGER CONNECTION TEST**. Its code and Room schema match the Task 11 read-only implementation. The `debug`/production ID `com.ps4mobile.manager` and existing QA ID `com.ps4mobile.manager.qa` are unchanged. No custom signing key is configured: this variant uses the existing ephemeral CI debug signer and is not an update for either installed package. Its manifest grants no extra permissions, app backup remains off, and its provider authorities must be package-scoped and disjoint from the other variants.

The CI gate builds all three variants and retains the JVM and connected instrumentation suites. The staged Connection Test APK is published only after APK manifest/signature checks and a cold launch alongside the QA emulator app. The emulator checks distinct UIDs, creation of a new database, an actual denied QA database read, unchanged QA APK path and unchanged SHA-256 of the pre-existing QA database. The automated probe cases use synthetic responses, not a console. Code inspection confirms the only call to the probe is in the explicit test/retry handler, not launch or profile load.

### Physical test (not yet performed)

1. Extract and open only `app-connection-test.apk` from the `ps4-mobile-manager-connection-test` artifact. **Cancel if Android asks to update or replace any installed app.** Do not uninstall, update or clear data from QA. Confirm both **PS4 MOBILE MANAGER QA** and **PS4 MOBILE MANAGER CONNECTION TEST** are listed; open only Connection Test. An empty library/profile list is expected on first launch.
2. If NextGen is already running on your owned console, put the Redmi on the same trusted local LAN, open **PS4 Devices**, and save the known local console IP and service port (default `12800`). If NextGen is not already running, mark the check unavailable/not tested. No launch, payload, or console configuration changes are needed or authorized by this checklist.
3. Tap **Test read-only connection**. Report the status, HTTP code, response time and optional NextGen version, without posting the private IP. A matching system response proves only that the configured service reports NextGen. Firmware, GoldHEN and installation remain `NotChecked`. No PKG or other write request is sent.

Production signing and update continuity remain blocked; a parallel QA/test package is not a production update path.

### Verified Task 12 automation

[Green run 50487021171](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50487021171), tested commit `054c1b8a50eddcebdb27a7139f520fd1011ed928`: `assembleDebug`, `assembleQa`, `assembleConnectionTest`, `testDebugUnitTest`, `lintDebug`, `assembleDebugAndroidTest`, and `connectedDebugAndroidTest` all passed. XML confirms 10 JVM tests and 4 post-upgrade connected tests passed, zero failed or skipped; the separately executed pre-upgrade emulator test also passed. Lint reported zero errors and 16 warnings.

API 35 emulator: the installed QA UID was 10211 and the Connection Test UID was 10212. Connection Test cold-launched, created its own database, and received `Permission denied` when it tried to read the QA database. QA remained installed at the same APK path and its database SHA-256 before and after was identical. No physical Redmi or real PS4 test was performed.

[Connection Test APK](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50487021171/artifacts/17310255115) · [Reports](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50487021171/artifacts/17310280176). Package `com.ps4mobile.manager.connectiontest`. Debug certificate SHA-256 `31af56a04bd2b3947bc67b33a6783436c8411b4c3468130bf2a946fe9a420c5a`; APK SHA-256 `8a459cb7e0c8390db9eee5a36a87a5f96ce42766356c780450b59e0b7c986a2c` matched after download.

## Task 13: native GoldHEN FTP greeting probe

[GoldHEN's official repository](https://github.com/GoldHEN/GoldHEN) documents its FTP service on TCP `2121`, separate from BinLoader `9090` and Klog `3232`. The native adapter is independent of NextGen, whose HTTP port `12800` remains available only in its separately labeled existing integration. The FTP port is an independent field defaulting to 2121; it does not alter saved NextGen ports or Room records. Native checks require a saved local numeric IP and reject NextGen, BinLoader and Klog ports.

The adapter reads the unsolicited FTP greeting on an explicit tap, following [RFC 959](https://www.rfc-editor.org/rfc/rfc959) single-line and multiline replies. A valid ready `220` detects an FTP-speaking endpoint, **not** an authenticated GoldHEN instance. The app sends zero application bytes: no `USER`, `PASS`, `QUIT`, file or write commands. The socket has a 2.5 s connect limit, 3 s read limit, 6 s overall limit, a 4 KiB greeting cap and cancellation that closes the socket. Diagnostics retain state, TCP reachability, reply code and timing only; no raw banner or private IP. GoldHEN version, firmware and remote package installation capability are `NotChecked`. No automatic network request is started on launch or profile selection.

The new test-only package is `com.ps4mobile.manager.goldhenqa`, launcher label **PS4 MOBILE MANAGER GOLDHEN QA**. The other package IDs, data, and signing configuration are unchanged. CI builds the four variants, checks the GoldHEN QA package, namespaces, signer and checksum, and gates artifact upload on cold launch and QA database isolation in a disposable emulator. JVM probe tests use loopback FTP fixtures, never a PS4.

### Physical test (pending)

1. Install only the artifact `ps4-mobile-manager-goldhen-qa` as a new app. If Android asks to replace an app, **cancel**; do not uninstall or clear any app. Check that **PS4 MOBILE MANAGER GOLDHEN QA** appears separately.
2. Use the same trusted LAN as the owned PS4. If GoldHEN FTP is already listening, save the console's local numeric IP under PS4 Devices, select that profile in **GoldHEN service status**, leave FTP port `2121` unless it is known to differ, and tap **Test FTP greeting**. Do not change console settings, use credentials, or launch or install anything. If FTP is not already enabled, report not tested or unavailable.
3. Report detected/unavailable/unknown, TCP status, numeric reply and response time if shown. Do not share your private IP. An FTP result does not verify remote installation or firmware compatibility. Production update signing remains blocked.

### Verified Task 13 automation

[Green run 50489067492](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50489067492), tested commit `22e4a913ef5b90137fc4ff6fc176c50f3f9a7fac`: Debug, QA, Connection Test, GoldHEN QA and instrumentation builds passed. All 17 JVM tests passed, including seven native FTP tests for valid/multiline greetings, malformed/negative greetings, refusal, invalid/blocked endpoints, injected no route, timeout, and cancellation. Loopback fixtures observed EOF without any client bytes in greeting, timeout and cancellation cases. Five emulator instrumentation tests passed (one pre-upgrade, four connected after upgrade), with no failures or skips. Lint: zero errors, 17 warnings. No real PS4 was contacted.

GoldHEN QA cold-launched on the API 35 emulator with a separate UID and database alongside the other variants. Android denied access to the earlier QA database and its SHA-256 remained unchanged. [GoldHEN QA APK](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50489067492/artifacts/17310039500) · [Verification reports](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50489067492/artifacts/17310790937). APK SHA-256 `58d6fcccdbb6d1519704bb08ace87a4132a538eed1459394b5870160d6bd3e92`, matched after download; Android debug certificate SHA-256 `77cf8156eff608bb22c7ac30462b08e885334095f3b672c34b498203110fee59`.

## Task 14: independent GoldHEN FTP inputs

GoldHEN now accepts a direct local IP or hostname, with a separate FTP port field directly below it (default `2121`). No profile is required. Syntactically invalid, empty, public literal addresses and reserved service ports are rejected; hostnames are resolved off the UI thread after an explicit tap and only local results may be connected to. FTP diagnostic output still contains no address, banner, credentials, or write commands. Firmware, GoldHEN version, and installation remain `NotChecked`. The old profile storage and NextGen controls are unchanged and do not seed or modify GoldHEN input.

Added JVM input/address-resolution coverage and a Compose instrumentation test under RTL. The UI test starts without profiles, checks the empty/invalid disabled states and default port, changes the NextGen host and port, then confirms the GoldHEN button submits only the manually entered hostname and FTP port to its test callback. The actual socket greeting, refusal, timeout, zero client bytes, and cancellation use separate JVM fixtures. No physical console or remote installation behavior is implied.

The isolated `com.ps4mobile.manager.goldheninputqa` build exists because prior CI debug signers are not stable. It is not an update to the existing `com.ps4mobile.manager.goldhenqa`; install as **PS4 MOBILE MANAGER GOLDHEN INPUT QA** only. Cancel any replacement prompt. Do not uninstall or clear existing app data. To test physically, use the two fields under GoldHEN service status; only test an already-running FTP server on a trusted LAN, and do not change console settings. Real Redmi and PS4 testing remains pending.

### Verified Task 14 automation

[Green run 50492709128](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50492709128), code `42c56adc7f0545a689ef13a0884d6e15cf7b4a1e`: all five app variants and the instrumentation APK built; 20 JVM tests and 6 emulator tests passed (one pre-upgrade and five connected), with zero failures and zero skips. Lint passed with zero errors and 19 warnings. The connected RTL UI test verified the `2121` default, disabled state for empty/invalid input, and unchanged GoldHEN submission after editing NextGen fields. JVM tests verified successful greeting, refusal, timeout, hostname resolution to a local address, public-only DNS rejection and no FTP client bytes.

GoldHEN Input QA cold-launched on the API 35 emulator with a distinct UID and database. Android denied access to the existing GoldHEN QA database and its checksum did not change. [APK artifact](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50492709128/artifacts/17311293901) · [Reports](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50492709128/artifacts/17311657785). APK SHA-256 `af194200bee4477ee226b19e3e5ef3a0c71b97459d29f7173a8807119bbfb9cd`, matched after download; debug certificate SHA-256 `76d756810e1a2cc43df9fe45bf859f97090059c063623eb092f4e6a565a1771a`. No physical Redmi or PS4 tests ran.

## Task 15: native FTP upload engine and limits

The user reported a real PS4 FTP greeting on `2121`: reply `220`, time 3 ms. This is user-observed reachability, **not** write, resume, path, or install evidence. The [official GoldHEN repository](https://github.com/GoldHEN/GoldHEN) documents FTP on 2121; its public README/tree does not establish the exact commands, passive behavior, writable folders, size limit or resume behavior for the user's binary. “Rest Mode Support” in the README is not FTP `REST`. The client follows [RFC 959](https://www.rfc-editor.org/rfc/rfc959), [RFC 2428](https://www.rfc-editor.org/rfc/rfc2428) and [RFC 3659](https://www.rfc-editor.org/rfc/rfc3659), but those documents do not prove GoldHEN implements the relevant commands. No default remote path is assumed.

The read-only preflight uses `FEAT`, `PWD`, `MLST` and `MLSD` on the explicitly selected LAN endpoint, optionally authenticating with user-supplied credentials only. It requires a destination to advertise file creation and revalidates before the write. The only write command is `STOU` without a supplied name, gated on explicit server advertisement; an unsupported server is deliberately blocked rather than falling back to `STOR`, which can overwrite. The passive data socket uses the control peer address, ignoring PASV-supplied IPs. Upload streams SAF through a bounded buffer with Long byte counts, a data-sync foreground notification, recent throughput, progress, ETA, cancellation and private local history. No write other than unique upload, no install, and no credentials or endpoint persisted in history. FTP is cleartext: trusted LAN only. No automatic background restart.

Unverified/disabled: upload resume and pause (REST advertisement alone is insufficient), checksum verification, and any real PS4 directory or file-size limit. Optional `SIZE` applies only to a safely parsed server-assigned name, and a match is not proof of content integrity. After cancellation or interruption a partial unique remote file may remain; no delete/rename is attempted and a new explicitly confirmed upload uses a new unique file. The fixture tests verify bounded streaming and binary content under controlled conditions, not physical PS4 write capabilities.

### Physical QA procedure (not performed)

1. Install only the isolated `com.ps4mobile.manager.ftptransferqa` app, **PS4 MOBILE MANAGER FTP TRANSFER QA**. If Android requests replacement, cancel; do not uninstall or clear any app.
2. Use a trusted LAN and the already configured FTP service. Pick a small separate disposable user-owned PKG through Android's file picker. Enter the known numeric PS4 LAN IP and actual FTP port. Do not share IP or passwords. If authentication is requested, use known authorized credentials only or stop.
3. Tap **Read remote directories** first; this does not upload a file. Report whether directory/create facts and safe unique creation are available. Stop if the required capabilities or destination cannot be verified. Do not infer access from a greeting or choose an unverified path.
4. **Do not tap Start until explicitly approving the exact displayed destination and the disposable source file.** After approval, select only that destination, allow notifications, inspect the confirmation and start once. Report status and speed, whether remote size was checked, and whether any failure/cancellation occurred. Do not install or try to launch the uploaded file. Do not automatically retry or clean up a partial remote file.

### Task 15 verified CI

[Green workflow 50494271866](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50494271866), code `3935607e8bfec5a2e144501d43ac13dac022e55e`: all six app variants and the instrumentation APK assembled; 27 JVM tests (7 FTP upload tests) and 6 emulator instrumentation tests (1 before and 5 after the update) passed, with no reported failures or skips. Lint passed with zero errors and 22 warnings. FTP fixtures verified a binary payload by digest, 6 MB of bounded streaming to a slower peer, 64-bit progress arithmetic, interruption, cancellation, source failure, refusal, size mismatch, auth gating, and no overwrite/resume commands. No multi-GB end-to-end transfer or physical foreground-service lifecycle test was executed. The SAF and Android instrumentation checks ran independently of the FTP socket fixtures; the foreground service was not exercised end-to-end by them.

FTP Transfer QA cold-launched beside previous builds on API 35 with a separate UID and Room database. Cross-app QA database access was denied and the prior database checksum was unchanged. [APK](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50494271866/artifacts/17312418551) · [Verification reports](https://github.com/lya171280-cmd/ps4-mobile-manager/actions/runs/50494271866/artifacts/17312701934). APK SHA-256 `ae3d4c1abe4bcbe4c4b5c718e1dd8e1bc87de67812051b5d05f6848962a515cb` matched the download; debug certificate SHA-256 `0c695b510cf3cfbe59e0a4fa33607e3319a81427f8626f57522db069fd14d563`. No real PS4 upload or installation was attempted.
