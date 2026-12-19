#!/usr/bin/env bash
set -euo pipefail
apk=app/build/outputs/apk/qa/app-qa.apk
prod=app/build/outputs/apk/debug/app-debug.apk
out=app/build/upgrade-evidence
mkdir -p "$out"
tools="$ANDROID_HOME/build-tools/35.0.0"
"$tools/aapt2" dump badging "$apk" > "$out/qa-badging.txt"
grep -F "package: name='com.ps4mobile.manager.qa'" "$out/qa-badging.txt"
grep -Fx "application-label:'PS4 MOBILE MANAGER QA'" "$out/qa-badging.txt"
"$tools/aapt2" dump badging "$prod" | grep -F "package: name='com.ps4mobile.manager'"
for entry in "$apk" "$prod"; do
  "$tools/aapt2" dump xmltree "$entry" --file AndroidManifest.xml > "$out/$(basename "$entry").manifest.txt"
done
python3 - "$out" <<'PY'
from pathlib import Path
import re, sys
out = Path(sys.argv[1])
qa = (out/'app-qa.apk.manifest.txt').read_text()
prod = (out/'app-debug.apk.manifest.txt').read_text()
assert 'sharedUserId' not in qa and 'sharedUserId' not in prod
assert 'GrantFixtureProvider' not in qa and '.test.grantfixture' not in qa
assert re.search(r'allowBackup[^\n]*=(?:false|\(type 0x12\)0x0)(?:\s|$)', qa), 'QA must not enable backup'
def authorities(xml):
    return set(re.findall(r'authorities[^\n]*?="([^"\n]+)"', xml))
qa_auth = authorities(qa)
assert qa_auth.isdisjoint(authorities(prod)), 'QA and debug authorities collide'
assert all(a.startswith('com.ps4mobile.manager.qa.') for a in qa_auth), qa_auth
PY
"$tools/apksigner" verify --print-certs "$apk" | tee "$out/qa-signing.txt"
sha256sum "$apk" | tee "$out/qa-apk-sha256.txt"
