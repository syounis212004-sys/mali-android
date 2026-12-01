#!/usr/bin/env bash
set -euo pipefail
apk="$1"
test -f "$apk"
tool="$(find "${ANDROID_HOME:?}/build-tools" -name apksigner -type f | sort -V | tail -1)"
test -x "$tool"
"$tool" verify --verbose "$apk"
manifest="$(apkanalyzer manifest print "$apk")"
if grep -Eq 'android.permission.(INTERNET|ACCESS_NETWORK_STATE)' <<<"$manifest"; then
  echo "Forbidden network permission" >&2; exit 1
fi
grep -Eq 'android:allowBackup="false"' <<<"$manifest" || { echo "Backup must be disabled" >&2; exit 1; }
echo "APK signature, network permission and allowBackup checks passed (not a full security audit)."
