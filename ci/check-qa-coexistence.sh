#!/usr/bin/env bash
set -euo pipefail
prod=com.ps4mobile.manager
qa=com.ps4mobile.manager.qa
out=app/build/upgrade-evidence/qa-coexistence.txt
mkdir -p "$(dirname "$out")"
exec > >(tee "$out") 2>&1
# This script is for the disposable CI emulator only.
adb -e shell am force-stop "$prod"
adb -e shell run-as "$prod" test -f databases/library.db
old_db=$(adb -e exec-out run-as "$prod" cat databases/library.db | sha256sum)
adb -e shell pm path "$prod"
adb -e install app/build/outputs/apk/qa/app-qa.apk
adb -e shell pm path "$qa"
prod_uid=$(adb -e shell run-as "$prod" id -u)
qa_uid=$(adb -e shell run-as "$qa" id -u)
echo "Existing package UID: $prod_uid; QA UID: $qa_uid"
test "$prod_uid" != "$qa_uid"
adb -e shell run-as "$qa" test ! -f databases/library.db
adb -e shell am start -W -n "$qa/com.ps4mobile.manager.MainActivity"
for i in $(seq 1 20); do
  if adb -e shell run-as "$qa" test -f databases/library.db; then break; fi
  sleep 1
done
adb -e shell run-as "$qa" test -f databases/library.db
if adb -e shell run-as "$qa" test -r "/data/user/0/$prod/databases/library.db"; then
  echo 'QA unexpectedly has read access to the existing database'; exit 1
fi
new_db=$(adb -e exec-out run-as "$prod" cat databases/library.db | sha256sum)
test "$old_db" = "$new_db"
adb -e shell pm path "$prod"
echo 'QA launched with a separate UID and a new database; the pre-existing database hash is unchanged.'
