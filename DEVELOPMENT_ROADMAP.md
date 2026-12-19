# Roadmap

1. Validate the baseline in CI and on API 26, 33 and 36; verify rotation, edge-to-edge, locale persistence and SAF document grants. Review the generated Room schema into Git before introducing migrations.
2. Add library pagination, index removal (never delete the backing file), revoked-grant recovery, and read-only capability checks against an explicitly configured console. Verify OTG and NAS availability by document provider; add protocol adapters where providers are insufficient.
3. Add durable Room transfer records. For user-started network transfers use user-initiated data transfer jobs on API 34+ where appropriate, and a policy-compliant foreground data-sync path on older devices; use WorkManager for deferred reconciliation, not as an unlimited foreground transfer. Add real bytes, resumability, cancel and process-death recovery before enabling controls.
4. Add HTTPS URL downloads and a short-lived opt-in local HTTP server that serves only selected documents, binds to an intended interface and is reviewed for unauthenticated LAN exposure. Test HTTP range behavior and Android local-network restrictions before enabling console workflows.
5. Validate actual compatibility on owner-authorized PS4 hardware; only then enable supported install actions. Add Keystore-backed credentials, redacted diagnostics, opt-in metadata backups and performance benchmarks before release.

**Task 02 scope:** Complete the Phase 1 CI and device acceptance checks before beginning step 2. A downloadable debug artifact alone does not establish runtime acceptance.

Phase 2 Task 1 covers the library and manual read-only probe only. Verify upgrade and SAF recovery on hardware before advancing to transfer work.

Task 2 gates upgrade claims on actual connected instrumentation results and APK signing continuity. Keep existing user installs intact; exercise any incompatible debug artifacts only in disposable environments. Real-device picker and provider coverage remains a separate acceptance step before transfer work.

Task 3 retains the connected migration and index regression checks and targets the provider-backed SAF gate. Keep real-device picker behavior and signing-compatible real-device upgrades separate from emulator evidence. Transfer and installation remain out of scope.

The provider-backed SAF gate is green on the API 35 emulator. Real-device picker/provider coverage and confirmation of signing continuity for existing user installations are still separate. This milestone does not start transfer or installation work.
