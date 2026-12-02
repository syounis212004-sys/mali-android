"""Generate public updater metadata only from the signed APK."""
import hashlib
import json
import pathlib
import re
import subprocess
import sys

apk = pathlib.Path(sys.argv[1])
def manifest(field):
    return subprocess.check_output(["apkanalyzer", "manifest", field, str(apk)], text=True).strip()
package = manifest("application-id")
version = manifest("version-name")
code = int(manifest("version-code"))
size = apk.stat().st_size
assert package == "app.mali"
assert re.fullmatch(r"[0-9]{1,4}\.[0-9]{1,4}\.[0-9]{1,4}", version)
assert 0 < code <= 2147483647 and 0 < size <= 150 * 1024 * 1024
with apk.open("rb") as stream:
    digest = hashlib.file_digest(stream, "sha256").hexdigest()
metadata = dict(schema=1, package=package, versionName=version, versionCode=code, size=size, sha256=digest)
apk.with_name("Mali-update.json").write_text(json.dumps(metadata, separators=(",", ":")) + "\n")
print("Generated public release metadata for", package, version, code, size)
