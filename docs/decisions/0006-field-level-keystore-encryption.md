# 0006. Use field-level AES-256-GCM encryption backed by Android Keystore for Room records

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

`docs/safety-and-privacy.md` rule #22 requires sensitive local records (session history, feedback outcomes, safety events, and future monitoring data) to be encrypted with Keystore-backed keys before persisting them. `docs/roadmap.md` tracks the choice between whole-database encryption (e.g. SQLCipher) and field-level authenticated encryption as an open decision blocking Phase 2.

Constraints:

- Minimum OS is Android 10 (API 29), where `AndroidKeyStore` supports hardware-backed AES-256-GCM keys and randomized encryption natively.
- The app has no network access (`INTERNET` is stripped) and minimizes third-party native dependencies.
- Room schemas must remain exportable and migratable using standard SQLite tooling and unit tests (`docs/testing.md`).

## Decision

Encrypt sensitive payloads in `:core:database` using field-level authenticated encryption (`AES/GCM/NoPadding`, 256-bit key stored in `AndroidKeyStore`, unique platform-generated 96-bit IV per write, 128-bit authentication tag) behind a `FieldCipher` interface.

- Bind every encrypted column to its row via Additional Authenticated Data (`table:rowId:field`) so ciphertext cannot be transplanted across rows or tables.
- Keep only structural and ordering columns (`id`, `startedAtEpochMs`, `recordedAtEpochMs`, foreign keys) unencrypted so chronological sorting, joins, cascading deletes, and retention pruning remain standard SQLite queries.
- Store sensitive session details, feedback outcomes, trigger relevance, and safety event reasons exclusively inside encrypted BLOB payloads.
- Keep `allowBackup="false"` and `fullBackupContent="false"` in `AndroidManifest.xml`.

## Consequences

- **Easier:** Zero third-party crypto or native `.so` dependencies; smaller APK; standard Room migrations and exported JSON schemas; deterministic JVM unit testing using an in-memory JCA AES-GCM key provider.
- **Harder:** Structural metadata (table names, row counts, and epoch timestamps) remains visible in raw SQLite files on rooted devices (mitigated by OS file-based encryption and disabled backups). Any future need to index or full-text search encrypted fields would require redesign.
- **Revisit:** Before Phase 3 stores rolling derived monitoring features (`FeatureWindow`, `PersonalBaseline`), verify whether timestamp granularity should also be bucketed or whether whole-database encryption is warranted.
