#!/usr/bin/env bash
set -euo pipefail
apk="$1"
test -f "$apk"
tool="$(find "${ANDROID_HOME:?}/build-tools" -name apksigner -type f | sort -V | tail -1)"
test -x "$tool"
"$tool" verify --verbose "$apk"
manifest="$(apkanalyzer manifest print "$apk")"
grep -Eq 'android.permission.INTERNET' <<<"$manifest" || { echo "Update permission missing" >&2; exit 1; }
grep -Eq 'android:usesCleartextTraffic="false"' <<<"$manifest" || { echo "Cleartext must be disabled" >&2; exit 1; }
if grep -Eq 'android.permission.(ACCESS_NETWORK_STATE|CHANGE_NETWORK_STATE)' <<<"$manifest"; then
  echo "Unexpected network state permission" >&2; exit 1
fi
grep -Eq 'android:allowBackup="false"' <<<"$manifest" || { echo "Backup must be disabled" >&2; exit 1; }
echo "APK signature, HTTPS-only permission policy and allowBackup checks passed (not a full security audit)."
