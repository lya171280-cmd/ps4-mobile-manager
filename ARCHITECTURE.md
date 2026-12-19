# Architecture

One Android module with package boundaries rather than empty Gradle modules. No broad storage, network, or background-service permissions are declared in Phase 1.

| Engine | Boundary / Phase 1 decision |
|---|---|
| UI & navigation | Compose, Navigation, system insets and width-limited content |
| PKG library | Room entity/DAO and observable metadata index |
| Storage | SAF read-only persisted URI grants; no filesystem path assumptions |
| PS4 device | `Ps4DeviceAdapter` and endpoint value object; no scanning |
| Compatibility | Explicit `NotChecked`, `Unavailable`, and `ServiceReported`; no inferred firmware compatibility |
| Transfer | Scheduler boundary and byte-based lifecycle states; no worker wired |
| Download | Future HTTP client adapter; bounded OkHttp client configured but not wired |
| Local HTTP server | Future read-only scoped stream adapter, off by default |
| Installation | Future explicit user-approved action adapter; no commands wired |
| Security | Read-only grants, Android backup disabled, no credentials collected; future Keystore-backed secret store |
| Diagnostics | Import failures log exception class only; future redacted diagnostic events |
| Backup & recovery | Future versioned metadata export and user reauthorization; SAF grants cannot be exported |
| Performance | Future streaming, pagination, throughput and memory instrumentation |

## Remote PKG Installer NextGen research (2026-12-19)

[Upstream](https://github.com/AldySan/ps4_remote_pkg_installer_nextgen) reported [v0.0.10](https://github.com/AldySan/ps4_remote_pkg_installer_nextgen/releases/tag/v0.0.10) as latest stable (published 2026-11-19 UTC). GitHub license metadata identifies GPL-3.0; no upstream implementation code is bundled. Review licensing before vendoring or distributing any upstream component.

The [API reference](https://github.com/AldySan/ps4_remote_pkg_installer_nextgen/blob/dev/docs/API.md) describes the legacy interface and v2 system, storage and job resources. The service expects an already-compatible console environment, an active payload providing fPKG support and `/data` according to upstream, and same-network reachability. Package data must be reachable from the console; a phone-readable URI alone is not a network source. Default port is 12800. There is no verified firmware matrix here. Phase 1's `NextGenPreparation` intentionally reports `NotChecked`; it does not open sockets or submit installs. A future adapter should pin and verify the release-specific contract, start with a read-only capability check, and treat reachability separately from installation support.

CI uses API 36 and Build Tools 35.0.0. Its build, JVM test, and lint steps gate APK publication; emulator/device checks are separate.

## Phase 2 / Task 1

Room remains the source of truth. The v1→v2 migration adds `devices` without modifying `packages`. Library pages use a deterministic search/sort query capped at 51 rows (50 displayed, one lookahead). URI is the primary key. Removal touches Room only. Reauthorization opens the replacement read-only after confirming a persisted grant, then transactionally replaces the index key; duplicate replacement keys are rejected. A read check verifies a descriptor at that moment, not future availability or PKG validity.

User-triggered probes issue `GET /api/v2/system`, against an explicitly saved profile, using the [v0.0.10 contract](https://github.com/AldySan/ps4_remote_pkg_installer_nextgen/blob/v0.0.10/docs/API.md#get-apiv2system). Port 12800 is the service default. No discovery, credentials, redirects, proxy, request body, or job operations. Cleartext HTTP is enabled for this documented LAN protocol; responses are unauthenticated, bounded to 8 KiB, and never establish firmware or install capability. Use only on a trusted LAN.
