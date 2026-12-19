#!/usr/bin/env bash
set -euo pipefail
out=app/build/upgrade-evidence
stage=app/build/goldhen-qa-artifact
mkdir -p "$out" "$stage"
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
# Resolve the one universal APK from AGP metadata, including the expected variant and ID.
apk=$(python3 - <<'PY'
from pathlib import Path
import json
root = Path('app/build/outputs/apk/goldhenQa')
metadata = json.loads((root/'output-metadata.json').read_text())
assert metadata['applicationId'] == 'com.ps4mobile.manager.goldhenqa'
assert metadata['variantName'] == 'goldhenQa'
[element] = metadata['elements']
assert not element['filters']
print(root / element['outputFile'])
PY
)
"$tools/aapt2" dump badging "$apk" > "$out/goldhenqa-badging.txt"
grep -F "package: name='com.ps4mobile.manager.goldhenqa'" "$out/goldhenqa-badging.txt"
grep -Fx "application-label:'PS4 MOBILE MANAGER GOLDHEN QA'" "$out/goldhenqa-badging.txt"
"$tools/aapt2" dump xmltree "$apk" --file AndroidManifest.xml > "$out/goldhenqa-manifest.txt"
python3 - "$out" <<'PY'
from pathlib import Path
import re, sys
out = Path(sys.argv[1])
text = (out/'goldhenqa-manifest.txt').read_text()
assert 'sharedUserId' not in text
assert 'GrantFixtureProvider' not in text and '.test.grantfixture' not in text
assert re.search(r'allowBackup[^\n]*=(?:false|\(type 0x12\)0x0)(?:\s|$)', text)
def authorities(xml):
    return set(re.findall(r'authorities[^\n]*?="([^"\n]+)"', xml))
current = authorities(text)
assert current and all(a.startswith('com.ps4mobile.manager.goldhenqa.') for a in current), current
for other in ('app-qa.apk.manifest.txt', 'app-debug.apk.manifest.txt', 'connectiontest-manifest.txt'):
    assert current.isdisjoint(authorities((out/other).read_text())), other
PY
"$tools/apksigner" verify --print-certs "$apk" | tee "$out/goldhenqa-signing.txt"
cp "$apk" "$stage/app-goldhen-qa.apk"
sha256sum "$stage/app-goldhen-qa.apk" | tee "$out/goldhenqa-sha256.txt"
