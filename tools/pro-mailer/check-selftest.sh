#!/bin/bash
# Checks that the deployed key service signs with the private key matching the app's public key.
# Usage: tools/pro-mailer/check-selftest.sh <Web app URL>
set -e
URL="${1:?Usage: $0 <Web app URL>}"
cd "$(dirname "$0")/../.."
PUB=$(grep '^contextbridge.licensePublicKey=' gradle.properties | cut -d= -f2-)
KEY=$(curl -sL "$URL?selftest=1" | python3 -c 'import sys,json; print(json.load(sys.stdin).get("key",""))')
[ -n "$KEY" ] || { echo "No key returned (is PRIVATE_KEY set and the new version deployed?)"; exit 1; }
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
echo "$PUB" | base64 -d > "$TMP/pub.der"
SIG=${KEY#CB1.}; PAD=$(( (4 - ${#SIG} % 4) % 4 )); SIG="$SIG$(printf '%*s' $PAD '' | tr ' ' '=')"
echo "$SIG" | tr -- '-_' '+/' | base64 -d > "$TMP/sig"
if printf 'CB1|SELF0-TEST0' | openssl dgst -sha256 -verify "$TMP/pub.der" -keyform DER -signature "$TMP/sig" >/dev/null; then
  echo "OK: the key service signs with the key the app trusts."
else
  echo "MISMATCH: the key service's PRIVATE_KEY does not match the app's public key."; exit 1
fi
