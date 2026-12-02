---
name: mali-ci-release
description: Use for workflows, ZIP and release signing.
---
# mali-ci-release

Keep stable job names and parallel unit/lint/emulator/privacy/graph gates. Check code and artifacts from exact commit. No release on skipped/failed mandatory gate. Use pinned actions, minimal token permissions, no secrets on PRs. Release only manual main/environment approval and fixed protected keystore. Inspect actual signed APK permission and signature; publish online only via explicit owner-selected publish_online input after successful signed release; separate least-privilege publish job, no signing secrets, never overwrite a version. ZIP excludes .git, .gradle, build outputs, local properties, credentials, data and upstream local-only skill files.
