#!/usr/bin/env bash
set -euo pipefail
# Disposable emulator only; never target a physical phone.
prod=com.ps4mobile.manager
qa=com.ps4mobile.manager.goldhenqa
ct=com.ps4mobile.manager.goldheninputqa
out=app/build/upgrade-evidence
exec > >(tee "$out/goldheninputqa-coexistence.txt") 2>&1
adb -e shell am force-stop "$qa"
adb -e shell run-as "$qa" test -s databases/library.db
qa_path=$(adb -e shell pm path "$qa")
old_hash=$(adb -e exec-out run-as "$qa" cat databases/library.db | sha256sum)
printf 'QA database before: %s\n' "$old_hash"
# A plain install must succeed without -r, -d, uninstall or data clearing.
adb -e install app/build/goldhen-input-qa-artifact/app-goldhen-input-qa.apk
adb -e shell pm path "$ct"
qa_uid=$(adb -e shell run-as "$qa" id -u)
ct_uid=$(adb -e shell run-as "$ct" id -u)
prod_uid=$(adb -e shell run-as "$prod" id -u)
prior_test_uid=$(adb -e shell run-as com.ps4mobile.manager.connectiontest id -u)
printf 'Original ID UID=%s; QA UID=%s; goldhen-input-qa UID=%s\n' "$prod_uid" "$qa_uid" "$ct_uid"
[[ "$ct_uid" != "$qa_uid" && "$ct_uid" != "$prod_uid" && "$ct_uid" != "$prior_test_uid" ]]
adb -e shell run-as "$ct" test ! -f databases/library.db
adb -e shell am start -W -n "$ct/com.ps4mobile.manager.MainActivity" | tee "$out/goldheninputqa-cold-launch.txt"
grep -Eq '^Status: ok' "$out/goldheninputqa-cold-launch.txt"
grep -Eq '^LaunchState: COLD' "$out/goldheninputqa-cold-launch.txt"
for i in $(seq 1 20); do
    if adb -e shell run-as "$ct" test -s databases/library.db; then break; fi
    sleep 1
done
adb -e shell run-as "$ct" test -s databases/library.db
if adb -e shell run-as "$ct" cat "/data/user/0/$qa/databases/library.db" > "$out/goldheninputqa-cross-read.txt" 2>&1; then
    echo 'GoldHEN Input QA unexpectedly read QA data'; exit 1
fi
grep -qi 'Permission denied' "$out/goldheninputqa-cross-read.txt"
new_hash=$(adb -e exec-out run-as "$qa" cat databases/library.db | sha256sum)
printf 'QA database after:  %s\n' "$new_hash"
[[ "$old_hash" == "$new_hash" ]]
[[ "$qa_path" == "$(adb -e shell pm path "$qa")" ]]
adb -e shell pm path "$prod"
echo 'Cold launch and separate database passed; access to the QA database was denied, and QA remained installed with its database unchanged.'
