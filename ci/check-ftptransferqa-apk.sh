#!/usr/bin/env bash
set -euo pipefail
out=app/build/upgrade-evidence
stage=app/build/ftp-transfer-qa-artifact
mkdir -p "$out" "$stage"
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
# Resolve the one universal APK from AGP metadata, including the expected variant and ID.
apk=$(python3 - <<'PY'
from pathlib import Path
import json
root = Path('app/build/outputs/apk/ftpTransferQa')
metadata = json.loads((root/'output-metadata.json').read_text())
assert metadata['applicationId'] == 'com.ps4mobile.manager.ftptransferqa'
assert metadata['variantName'] == 'ftpTransferQa'
[element] = metadata['elements']
assert not element['filters']
print(root / element['outputFile'])
PY
)
"$tools/aapt2" dump badging "$apk" > "$out/ftptransferqa-badging.txt"
grep -F "package: name='com.ps4mobile.manager.ftptransferqa'" "$out/ftptransferqa-badging.txt"
grep -Fx "application-label:'PS4 MOBILE MANAGER FTP TRANSFER QA'" "$out/ftptransferqa-badging.txt"
"$tools/aapt2" dump xmltree "$apk" --file AndroidManifest.xml > "$out/ftptransferqa-manifest.txt"
python3 - "$out" <<'PY'
from pathlib import Path
import re, sys
out = Path(sys.argv[1])
text = (out/'ftptransferqa-manifest.txt').read_text()
assert 'sharedUserId' not in text
assert 'GrantFixtureProvider' not in text and '.test.grantfixture' not in text
assert re.search(r'allowBackup[^\n]*=(?:false|\(type 0x12\)0x0)(?:\s|$)', text)
def authorities(xml):
    return set(re.findall(r'authorities[^\n]*?="([^"\n]+)"', xml))
current = authorities(text)
assert current and all(a.startswith('com.ps4mobile.manager.ftptransferqa.') for a in current), current
for other in ('app-qa.apk.manifest.txt', 'app-debug.apk.manifest.txt', 'connectiontest-manifest.txt', 'goldhenqa-manifest.txt', 'goldheninputqa-manifest.txt'):
    assert current.isdisjoint(authorities((out/other).read_text())), other
PY
"$tools/apksigner" verify --print-certs "$apk" | tee "$out/ftptransferqa-signing.txt"
cp "$apk" "$stage/app-ftp-transfer-qa.apk"
sha256sum "$stage/app-ftp-transfer-qa.apk" | tee "$out/ftptransferqa-sha256.txt"
