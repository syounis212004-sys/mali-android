# Mali v1.0.0 build repair
> Use Superpowers systematic debugging, executing-plans, verification-before-completion and Ponytail review.
**Goal:** Restore all original build gates, including API 29, without widening permissions or changing signing/version.
**Spec:** docs/superpowers/specs/2026-12-01-mali-design.md (F02, F04, F13–18).
**Evidence:** run 46694815928: SDK and three Maven routes succeeded (HTTP 200); app compile fails because RoomDatabase is not exported from :core:database; API29 database instrumentation fails with NoSuchMethodError BigInteger.longValueExact().
## Tasks
- [x] Reproduce from completed CI logs: :app:compileDebugKotlin and existing encryptedLedgerPersistsAndDeduplicates.
- [x] Export existing room-runtime via api in core/database/build.gradle.kts; retain implementation for Room KTX and SQLCipher. No new dependency.
- [x] Replace the two unsupported BigInteger conversions in Ledger.kt with exact range check (bitLength <=63) and toLong(). Keep arbitrary precision summation; throw ArithmeticException on overflow.
- [x] Add same boundary tests in LedgerTest.kt and VaultLedgerTest.kt: MAX, MIN, cancellation, positive and negative overflow.
- [ ] Verify unit/lint/emulator API29 & 35/privacy/Graphify and mandatory final gate for exact new SHA.
- [ ] Download debug APK only if verified; do not claim release signing.
No test suppression, memory changes, platform floor changes, or unrelated feature work. Existing test and compiler failures provide RED evidence; new boundary tests require fresh CI.
