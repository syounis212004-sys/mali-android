---
name: mali-offline-security
description: Use for permissions, privacy, local storage, keys, backup, APK update and threat modeling.
---
# mali-offline-security

1.3.0 user-approved exception: allow INTERNET for the fixed HTTPS release updater only. Deny network state and cleartext. No finance/SMS upload, analytics, credentials, cloud backup or real data in logs/tests. Verify public release size, hash, package, version and signing certificate; use OS installation confirmation. Allowlist sender before persistence; drop OTP/promotions; treat spoofed sender as untrusted. Locked inbox encrypted with separation of write and decrypt authorization; test key loss and restart. Keystore + SQLCipher; authenticated encrypted backup, bounded parsing and atomic restore. Reject wrong signature/downgrade APK. No secrets in repo; fail closed.
