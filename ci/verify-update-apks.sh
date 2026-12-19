#!/usr/bin/env bash
# Public-metadata-only check. Does not sign, install, modify, or publish an APK.
set -euo pipefail
if (( $# != 3 )); then
  echo 'Usage: verify-update-apks.sh installed-baseline.apk candidate.apk trusted-signer-sha256' >&2
  exit 2
fi
old=$1 new=$2 trusted=${3,,}
[[ "$trusted" =~ ^[0-9a-f]{64}$ ]]
tools="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/35.0.0"
read_identity() {
  "$tools/aapt2" dump badging "$1" | sed -nE "s/^package: name='([^']+)' versionCode='([0-9]+)'.*/\1 \2/p"
}
read_signer() {
  local verified
  verified=$("$tools/apksigner" verify --print-certs "$1") || return 1
  awk '/^Signer #[0-9]+ certificate SHA-256 digest:/ {print tolower($NF); n++} END {if (n!=1) exit 1}' <<< "$verified"
}
read -r old_id old_version <<< "$(read_identity "$old")"
read -r new_id new_version <<< "$(read_identity "$new")"
[[ "$old_id" == com.ps4mobile.manager && "$new_id" == "$old_id" ]]
[[ "$old_version" =~ ^[0-9]+$ && "$new_version" =~ ^[0-9]+$ ]]
(( 10#$new_version > 10#$old_version ))
old_signer=$(read_signer "$old")
new_signer=$(read_signer "$new")
[[ "$old_signer" == "$trusted" && "$new_signer" == "$trusted" ]]
printf 'Package: %s\nversionCode: %s -> %s\nVerified signer SHA-256: %s\n' "$old_id" "$old_version" "$new_version" "$trusted"
