---
name: mali-offline-security
description: Use for permissions, privacy, local storage, keys, backup, APK update and threat modeling.
---
# mali-offline-security

Deny INTERNET and network state in merged manifests/APKs. No analytics, external API, cloud backup or real data in logs/tests. Allowlist sender before persistence; drop OTP/promotions; treat spoofed sender as untrusted. Locked inbox encrypted with separation of write and decrypt authorization; test key loss and restart. Keystore + SQLCipher; authenticated encrypted backup, bounded parsing and atomic restore. Reject wrong signature/downgrade APK. No secrets in repo; fail closed.
