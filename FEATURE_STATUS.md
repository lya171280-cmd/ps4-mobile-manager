# Feature status

| Feature | Status |
|---|---|
| Six Compose destinations; English and Arabic resources | Debug launch, Dashboard display and navigation through all six destinations passed in user-observed Redmi Note 13 Pro 4G testing; visual RTL/LTR not independently verified |
| Persistent language selection | User selected Arabic and verified that it remained selected after restarting the app; English switching was not reported |
| Room PKG index and SAF picker | User verified the imported entry was visible after leaving and returning to the library and after fully closing and reopening the app; original PKG remained in place. Reboot and URI grant readability checks remain pending |
| USB/OTG, PC, NAS | No dedicated adapters; SAF visibility depends on installed provider; untested |
| NextGen | Research and interface only; PS4 connectivity, transfer, installation and console compatibility untested |
| URL downloading, background jobs, local HTTP, console discovery | Planned; no working controls exposed |
| Credential store, backup/recovery and performance | Deferred; no credentials collected |
| GitHub | Phase 1 foundation published; see Actions for stabilization build status |
| Debug build, JVM test, lint | Verified in GitHub Actions; user-observed device acceptance is documented separately in TESTING_REPORT.md |

## Phase 2 / Task 1

- Library paging/search/sort, index-only removal and SAF reauthorization: implemented; new device-level flows and v1 migration not yet verified on hardware.
- Manual device profiles and read-only HTTP system probe: implemented; no real console checked. Installation and firmware capability remain `NotChecked`.
- Automatic discovery, transfer, downloading and installation remain disabled or planned.

## Phase 2 / Task 2

- Upgrade and persisted-grant tests are configured for emulator CI. Results must be read from the actual connected-test report; neither emulator evidence nor a successful debug build verifies a real-device upgrade or system picker workflow.
- CI debug artifacts are not guaranteed to share the installed app's signing identity. Preserve the existing installation and data until signing continuity is verified.

Verified on the API 35 emulator: same-signer v1→v2 in-place upgrade, seeded PKG row and Arabic locale preservation, SQLite integrity, v2 profile persistence after reopening, and index-only removal against a fixture file. The connected suite is not green: the provider-backed grant case fails at fixture discovery, leaving SAF reauthorization unverified.

Task 3 replaces the failing standalone SAF fixture implementation without changing production document permissions. The connected run, not mock results, is the authority for whether recovery is verified. System picker and real-device upgrade testing remain separate.

**Task 3 result:** The API 35 emulator verified provider-backed persisted grants, document unavailability, Android-enforced revocation, recovery with a new URI, and index-only removal with original byte preservation. The full connected suite passed (4/4). System picker UI, third-party providers, physical-device upgrade, and real PS4 compatibility are not covered by this result.

## Task 07: isolated QA package

`com.ps4mobile.manager.qa` is a parallel-install debug build with its own sandbox and the same Room schema. Existing `com.ps4mobile.manager` is unchanged as an application ID. See Task 10 below for the user-observed physical results and installation exception. Do not use this APK to update an existing installation.

**Task 07 verification:** The QA APK was installed and cold-launched alongside the existing package on the API 35 emulator, under a separate UID with no read access to the existing database. Its database was initialized separately and the existing database hash was unchanged. All debug regression gates passed. Side-by-side installation was verified on the emulator only; see Task 10 for the physical installation exception.

## Task 08: permanent signing status

Production ID remains `com.ps4mobile.manager`. Production update distribution is **blocked**: the installed certificate and corresponding original private key have not been verified or recovered. Debug and temporary QA artifacts are test-only. See [signing policy](SIGNING_POLICY.md); no replacement identity was created and no production APK was published.

The API 35 emulator verified that a same-signer in-place update preserves an imported document record, its real persisted read grant and Arabic locale. That result does not change the production signing blocker or establish Redmi update compatibility.

## Task 10: physical Redmi QA results

- **Passed, user-observed on Redmi Note 13 Pro 4G:** QA installation, cold launch, Dashboard, all six destinations, Arabic and RTL persistence, disposable PKG import and library persistence, filename search and name/size sorting, duplicate selection handling, index-only removal with the source intact, unavailable-file detection and reauthorization, and dummy device profile create/edit/restart persistence/delete.
- **Not verified on Redmi:** QA coexistence with the original app. The user accidentally deleted the original production app during the installation attempt. The earlier positive coexistence evidence is emulator-only. Recovery of the original app's data was not verified.
- **Still blocked or untested:** Production signing and update continuity remain blocked; QA is not proof of a production update path. No real PS4 connectivity, transfer, or installation was tested.

## Phase 3 / Task 1: read-only PS4 connection

Manual NextGen system probing now includes timed HTTP evidence, clearer connection errors, cancellation, explicit retry and redacted diagnostics. It is implemented and tested by CI only when confirmed in the test report; no real console validation has been received. Firmware, GoldHEN and installation compatibility remain `NotChecked`. Production update signing remains blocked; use only isolated QA for physical testing. No scan, payload, transfer, or installation feature was added.

**Task 11 verification:** 10 JVM tests and five upgrade/library emulator instrumentation tests passed. The probe tests used loopback HTTP fixtures and an injected no-route failure, not an actual PS4. Physical Redmi-to-PS4 results remain pending.

## Task 12: isolated Connection Test package

`com.ps4mobile.manager.connectiontest` is an independent debug build carrying the unchanged Task 11 LAN probe. It is neither production nor a QA update. Explicit manual test/retry are the only probe triggers; no transfer or installation operations were added. Automated isolation/build evidence is recorded in `TESTING_REPORT.md`. Real-console results remain pending; production signing continuity remains blocked.

**Task 12 verification:** All CI gates passed. On the API 35 emulator, Connection Test cold-launched alongside QA with a separate UID and database; Android denied the cross-app QA database read and its hash did not change. This is emulator isolation evidence only. Real PS4 connectivity has not been tested.

## Task 13: native GoldHEN foundation

GoldHEN service status now checks an unsolicited FTP greeting on a saved local IP, default port 2121, without NextGen or FTP login. It sends no FTP commands. Optional NextGen remains separate; existing profiles and production/QA IDs are unchanged. Firmware, GoldHEN version and remote package installation remain `NotChecked`. `com.ps4mobile.manager.goldhenqa` is test-only. Actual automation results are recorded in `TESTING_REPORT.md`; no real PS4 confirmation has been reported.

**Task 13 automation:** All build, JVM, lint and emulator gates passed, including seven native FTP fixture tests and side-by-side GoldHEN QA sandbox verification. These are not physical Redmi or PS4 results. Production signing remains blocked and remote installation is unverified and unimplemented.

## Task 14: independent GoldHEN address and port

Direct IP/hostname and FTP port inputs replace the GoldHEN profile requirement. The FTP test remains disabled until both inputs pass validation, and NextGen profile fields are separate. Existing package IDs/data are unchanged; `com.ps4mobile.manager.goldheninputqa` is a temporary, separate QA package, not an update. Real console detection and production signing continuity are not established.

**Task 14 verification:** CI passed the RTL Compose regression and FTP JVM suite, plus cold launch and isolation from the prior GoldHEN QA database on the emulator. Physical Redmi and PS4 behavior remains unverified for this build.

## Task 15: native FTP transfer

Transfer Center implements explicit SAF-to-FTP streaming, passive data connections, binary mode, server-advertised unique creation only, data-sync foreground progress/cancellation and local history. Transfers stay blocked unless the server advertises `STOU` and the selected directory reports create access; no real GoldHEN write has been verified. Pause, automatic retry, resume and remote hash verification are disabled. New APK is temporary `com.ps4mobile.manager.ftptransferqa`; existing package identities and signing blocker are unchanged. PKG installation is not implemented.

**Task 15 verification:** The FTP loopback tests and existing Android regression suite passed; the isolated transfer APK cold-launched and passed database isolation checks on API 35. Real Console unique creation/write access, multi-GB transfers and physical foreground-service behavior remain unverified. The 220 greeting is not write access evidence.
