# مالي | MALI
Privacy-first offline personal finance for Android (Kotlin / Compose, Android 10+).
**Foundation V1 — planning and tooling only. No Android source or APK yet.**
- Read AGENTS.md; design and plan in docs/superpowers; CI details docs/CI.md.
- Install pinned development skills: python3 tools/skills/install.py
- Foundation checks: python3 tools/ci/check_foundation.py
- Generate source ZIP: python3 tools/ci/package.py (add --with-skills after verified installation)
- GitHub Actions Foundation installs all pinned skills and produces Mali-V1.zip with redistributable upstream skills; Android CI reserved for actual app source.
Public repo: never commit real messages, financial data, device backups or signing secrets. End-user app will have zero network permissions.
