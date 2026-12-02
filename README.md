# مالي | MALI
Local-first Android personal finance. Internet is used only for user-requested signed app updates beginning with 1.3.0. Kotlin/Compose, API 29+.
1.0.0 is the initial preview by user request, not the completed seven-phase stable release. See CHANGELOG.md and docs/testing/v1-scope.md.
Build: ./gradlew :app:assembleDebug. Tests: ./gradlew testDebugUnitTest test connectedDebugAndroidTest lintDebug. Download owner-signed APK from GitHub Releases or CI signed-release artifact. For online releases, run Mali Android CI on main with both signed_release and publish_online enabled. A public release source is required; keep bank data and signing credentials out of GitHub. Do not rely on preview for irreplaceable data. Debug keys may differ between runners.
Read AGENTS.md, docs/superpowers and skills/README.md. No real banking messages, credentials, backups, or personal financial data in this public repo.
