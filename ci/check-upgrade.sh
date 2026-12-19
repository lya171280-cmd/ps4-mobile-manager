#!/usr/bin/env bash
set -euo pipefail
pkg=com.ps4mobile.manager
baseline="$RUNNER_TEMP/ps4-phase1"
mkdir -p app/build/upgrade-evidence
old="$baseline/app/build/outputs/apk/debug/app-debug.apk"
new=app/build/outputs/apk/debug/app-debug.apk
cert="$ANDROID_HOME/build-tools/35.0.0/apksigner"
for apk in "$old" "$new"; do
  "$cert" verify --print-certs "$apk"
done | tee app/build/upgrade-evidence/upgrade-signers.txt
mapfile -t signers < <(awk '/Signer #1 certificate SHA-256 digest:/ {print $NF}' app/build/upgrade-evidence/upgrade-signers.txt)
test "${#signers[@]}" -eq 2
test "${signers[0]}" = "${signers[1]}"
ci/verify-update-apks.sh "$old" "$new" "${signers[0]}" | tee app/build/upgrade-evidence/update-identity.txt
if ci/verify-update-apks.sh "$old" "$old" "${signers[0]}"; then
  echo 'Non-incrementing version unexpectedly accepted'; exit 1
fi
test_apk=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb install "$old"
adb install -r -t --force-queryable "$test_apk"
trap 'adb logcat -d -t 2000 > app/build/upgrade-evidence/emulator-logcat.txt' EXIT
schema=$(find "$baseline/app/schemas" -name 1.json -print -quit)
python3 - "$schema" "$RUNNER_TEMP/upgrade-v1.db" <<'PY'
import json, sqlite3, sys
schema=json.load(open(sys.argv[1]))['database']
with sqlite3.connect(sys.argv[2]) as db:
    for entity in schema['entities']:
        db.execute(entity['createSql'].replace('${TABLE_NAME}', entity['tableName']))
    for query in schema['setupQueries']:
        db.execute(query)
    db.execute('PRAGMA user_version=1')
PY
adb shell "run-as $pkg mkdir -p databases"
adb shell -T "run-as $pkg sh -c 'cat > databases/library.db'" < "$RUNNER_TEMP/upgrade-v1.db"
seed_class=com.ps4mobile.manager.library.UpgradeGrantSeedTest
adb shell am instrument -w -e class "$seed_class" "$pkg.test/androidx.test.runner.AndroidJUnitRunner" \
  | tee app/build/upgrade-evidence/saf-before-update.txt
grep -Eq 'OK \(1 test\)' app/build/upgrade-evidence/saf-before-update.txt
adb shell cmd locale set-app-locales "$pkg" --user 0 --locales ar
adb shell cmd locale get-app-locales "$pkg" --user 0 | tee app/build/upgrade-evidence/locale-before.txt
grep -Eq '\[ar\]' app/build/upgrade-evidence/locale-before.txt
adb install -r "$new"
adb shell cmd locale get-app-locales "$pkg" --user 0 | tee app/build/upgrade-evidence/locale-after.txt
grep -Eq '\[ar\]' app/build/upgrade-evidence/locale-after.txt
adb shell am start -W -n "$pkg/com.ps4mobile.manager.MainActivity" | tee app/build/upgrade-evidence/launch-after-update.txt
grep -Eq '^Status: ok' app/build/upgrade-evidence/launch-after-update.txt
apk_analyzer="$ANDROID_HOME/build-tools/35.0.0/aapt2"
"$apk_analyzer" dump xmltree "$test_apk" --file AndroidManifest.xml > app/build/upgrade-evidence/test-apk-manifest.txt
"$apk_analyzer" dump xmltree "$new" --file AndroidManifest.xml > app/build/upgrade-evidence/target-apk-manifest.txt
find app/build/intermediates -ipath '*androidtest*' -name AndroidManifest.xml -exec sh -c 'for f do echo "=== $f"; cat "$f"; done' sh {} + > app/build/upgrade-evidence/merged-test-manifests.txt
adb shell pm list instrumentation > app/build/upgrade-evidence/instrumentation-packages.txt
adb shell dumpsys package com.ps4mobile.manager.test > app/build/upgrade-evidence/test-package.txt
adb shell dumpsys activity providers > app/build/upgrade-evidence/providers.txt
# AGP removes its test target from the disposable emulator during cleanup.
bash ci/check-qa-coexistence.sh
bash ci/check-connectiontest-coexistence.sh
bash ci/check-goldhenqa-coexistence.sh
bash ci/check-goldheninputqa-coexistence.sh
bash ci/check-ftptransferqa-coexistence.sh
./gradlew --no-daemon :app:connectedDebugAndroidTest --stacktrace -Pandroid.testInstrumentationRunnerArguments.upgradeFixture=true -Pandroid.testInstrumentationRunnerArguments.notClass="$seed_class"
