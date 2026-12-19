#!/usr/bin/env bash
set -euo pipefail
out=app/build/upgrade-evidence
stage=app/build/goldhen-input-qa-artifact
mkdir -p "$out" "$stage"
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
# Resolve the one universal APK from AGP metadata, including the expected variant and ID.
apk=$(python3 - <<'PY'
from pathlib import Path
import json
root = Path('app/build/outputs/apk/goldhenInputQa')
metadata = json.loads((root/'output-metadata.json').read_text())
assert metadata['applicationId'] == 'com.ps4mobile.manager.goldheninputqa'
assert metadata['variantName'] == 'goldhenInputQa'
[element] = metadata['elements']
assert not element['filters']
print(root / element['outputFile'])
PY
)
"$tools/aapt2" dump badging "$apk" > "$out/goldheninputqa-badging.txt"
grep -F "package: name='com.ps4mobile.manager.goldheninputqa'" "$out/goldheninputqa-badging.txt"
grep -Fx "application-label:'PS4 MOBILE MANAGER GOLDHEN INPUT QA'" "$out/goldheninputqa-badging.txt"
"$tools/aapt2" dump xmltree "$apk" --file AndroidManifest.xml > "$out/goldheninputqa-manifest.txt"
python3 - "$out" <<'PY'
from pathlib import Path
import re, sys
out = Path(sys.argv[1])
text = (out/'goldheninputqa-manifest.txt').read_text()
assert 'sharedUserId' not in text
assert 'GrantFixtureProvider' not in text and '.test.grantfixture' not in text
assert re.search(r'allowBackup[^\n]*=(?:false|\(type 0x12\)0x0)(?:\s|$)', text)
def authorities(xml):
    return set(re.findall(r'authorities[^\n]*?="([^"\n]+)"', xml))
current = authorities(text)
assert current and all(a.startswith('com.ps4mobile.manager.goldheninputqa.') for a in current), current
for other in ('app-qa.apk.manifest.txt', 'app-debug.apk.manifest.txt', 'connectiontest-manifest.txt', 'goldhenqa-manifest.txt'):
    assert current.isdisjoint(authorities((out/other).read_text())), other
PY
"$tools/apksigner" verify --print-certs "$apk" | tee "$out/goldheninputqa-signing.txt"
cp "$apk" "$stage/app-goldhen-input-qa.apk"
sha256sum "$stage/app-goldhen-input-qa.apk" | tee "$out/goldheninputqa-sha256.txt"
