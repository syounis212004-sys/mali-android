# Mali project memory

- 2026-12-01: 110 decisions captured in design spec; seven-stage roadmap. Foundation only; no Android source/APK yet.
- Native Kotlin/Compose, minSdk 29, Arabic/English, ILS/USD/JOD; SMS Arabic/English/Hebrew; offline-only.
- Canonical code will be tracked root Gradle project; ZIP is a reproducible distribution artifact, not a second editable codebase.
- Public repository: never commit real financial data or credentials. Signing secret configuration and real-device SMS permission tests are pending.
- Initial workflow/skill pins chosen for reproducibility; review before upgrading. Actual execution status is in GitHub Actions, not inferred from this file.

- Motion guidance: native wnb-compose-animation and Chris Banes Compose/Kotlin skills pinned alongside Google Android skills; local-only frontend/design sources installed in developer checkout, omitted from public ZIP.
